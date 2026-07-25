package org.example.media_matrix.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.example.media_matrix.common.Result;
import org.example.media_matrix.config.CaptchaUtil;
import org.example.media_matrix.entity.EmailVerification;
import org.example.media_matrix.mapper.EmailVerificationMapper;
import org.example.media_matrix.service.MailService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

@RestController
@RequestMapping("/api/auth")
public class VerificationController {

    @Autowired private CaptchaUtil captchaUtil;
    @Autowired private MailService mailService;
    @Autowired private EmailVerificationMapper evMapper;

    private static final int CODE_TTL_MINUTES = 10;
    private static final int COOLDOWN_SECONDS = 60;
    private static final int MAX_DAILY_SENDS = 5;

    /**
     * 发送邮箱验证码（需先通过图形验证码）
     */
    @PostMapping("/send-code")
    public Result<String> sendCode(@RequestBody Map<String, String> body,
                                   HttpServletRequest request) {
        String email = body.get("email");
        String ticketId = body.get("captchaTicket");
        String answer = body.get("captchaAnswer");

        if (email == null || email.isBlank()) return Result.error(400, "邮箱不能为空");
        if (!email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) return Result.error(400, "邮箱格式不正确");

        // 1. 验证图形验证码
        if (ticketId == null || !captchaUtil.validate(ticketId, answer)) {
            return Result.error(400, "图形验证码错误或已过期");
        }

        // 2. 60 秒冷却
        EmailVerification lastValid = evMapper.selectLatestValid(email);
        if (lastValid != null && lastValid.getLastSendAt() != null) {
            long elapsed = System.currentTimeMillis() - lastValid.getLastSendAt().getTime();
            if (elapsed < COOLDOWN_SECONDS * 1000L) {
                return Result.error(429, "请 " + (COOLDOWN_SECONDS - elapsed / 1000) + " 秒后再试");
            }
        }

        // 3. 每日发送上限（每邮箱 + 每IP）
        int emailCount = evMapper.selectTodaySendCount(email);
        if (emailCount >= MAX_DAILY_SENDS) return Result.error(429, "该邮箱今日发送次数已达上限");
        String ip = getClientIp(request);
        int ipCount = evMapper.selectTodayCountByIp(ip);
        if (ipCount >= MAX_DAILY_SENDS) return Result.error(429, "该IP今日发送次数已达上限");

        // 4. 生成验证码并发送
        String code = randomCode(6);
        mailService.sendVerificationCode(email, code);

        // 5. 记录到数据库
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.MINUTE, CODE_TTL_MINUTES);
        EmailVerification ev = new EmailVerification();
        ev.setEmail(email);
        ev.setCode(code);
        ev.setExpiresAt(cal.getTime());
        ev.setUsed(false);
        ev.setSendCountToday(emailCount + 1);
        ev.setLastSendAt(new Date());
        ev.setIpAddress(ip);
        ev.setCreatedAt(new Date());
        evMapper.insert(ev);

        return Result.success("验证码已发送，请查收邮件");
    }

    /**
     * 验证邮箱验证码
     */
    @PostMapping("/verify-code")
    public Result<Map<String, Object>> verifyCode(@RequestBody Map<String, String> body) {
        String email = body.get("email");
        String code = body.get("code");

        EmailVerification ev = evMapper.selectLatestValid(email);
        if (ev == null) return Result.error(400, "未找到验证码记录，请先获取验证码");
        if (ev.getExpiresAt().before(new Date())) return Result.error(400, "验证码已过期，请重新获取");
        if (!ev.getCode().equals(code.trim())) return Result.error(400, "验证码错误");

        // 标记为已使用
        ev.setUsed(true);
        evMapper.updateById(ev);

        // 返回验证 token（用于注册时提交）
        String verifyToken = UUID.randomUUID().toString().replace("-", "");
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("verified", true);
        data.put("verifyToken", verifyToken);
        data.put("email", email);
        return Result.success(data);
    }

    private String randomCode(int len) {
        String chars = "0123456789";
        StringBuilder sb = new StringBuilder();
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        for (int i = 0; i < len; i++) sb.append(chars.charAt(rnd.nextInt(chars.length())));
        return sb.toString();
    }

    private String getClientIp(HttpServletRequest request) {
        String ip = request.getHeader("X-Forwarded-For");
        if (ip == null || ip.isBlank() || "unknown".equalsIgnoreCase(ip))
            ip = request.getHeader("X-Real-IP");
        if (ip == null || ip.isBlank() || "unknown".equalsIgnoreCase(ip))
            ip = request.getRemoteAddr();
        return ip != null && !ip.isBlank() ? ip.split(",")[0].trim() : "127.0.0.1";
    }
}
