package org.example.media_matrix.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.example.media_matrix.common.Result;
import org.example.media_matrix.config.CaptchaUtil;
import org.example.media_matrix.service.MailService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

@RestController
@RequestMapping("/api/auth")
public class VerificationController {

    @Autowired private CaptchaUtil captchaUtil;
    @Autowired private MailService mailService;
    @Autowired private StringRedisTemplate redis;

    // ========== 图形验证码 ==========

    @GetMapping("/captcha")
    public Result<CaptchaUtil.CaptchaResult> getCaptcha() {
        return Result.success(captchaUtil.generate());
    }

    @PostMapping("/verify-captcha")
    public Result<Boolean> verifyCaptcha(@RequestBody Map<String, String> body) {
        boolean ok = captchaUtil.validate(body.get("ticketId"), body.get("answer"));
        return ok ? Result.success(true) : Result.error(400, "验证码错误或已过期");
    }

    // ========== 邮箱验证码 ==========

    private static final int CODE_TTL = 10;           // 验证码有效期（分钟）
    private static final int COOLDOWN = 60;           // 发送冷却（秒）
    private static final int MAX_DAILY = 5;           // 每日上限
    private static final int VERIFIED_TTL = 30;       // 已验证标记有效期（分钟）

    // Redis Key 前缀
    private static final String K_CODE = "email_code:";
    private static final String K_CD = "email_cd:";
    private static final String K_DAILY = "email_daily:";
    private static final String K_IP_DAILY = "ip_daily:";
    private static final String K_VERIFIED = "email_verified:";

    @PostMapping("/send-code")
    public Result<String> sendCode(@RequestBody Map<String, String> body, HttpServletRequest request) {
        String email = body.get("email");
        String ticketId = body.get("captchaTicket");
        String answer = body.get("captchaAnswer");

        if (email == null || email.isBlank()) return Result.error(400, "邮箱不能为空");
        if (!email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) return Result.error(400, "邮箱格式不正确");

        // 图形验证码
        if (ticketId == null || !captchaUtil.validate(ticketId, answer))
            return Result.error(400, "图形验证码错误或已过期");

        // 60 秒冷却
        String cdKey = K_CD + email;
        if (Boolean.TRUE.equals(redis.hasKey(cdKey))) {
            Long ttl = redis.getExpire(cdKey, TimeUnit.SECONDS);
            return Result.error(429, "请 " + (ttl != null ? ttl : COOLDOWN) + " 秒后再试");
        }

        // 每日上限
        String dailyKey = K_DAILY + email;
        Long daily = redis.opsForValue().increment(dailyKey);
        if (daily != null && daily == 1) redis.expire(dailyKey, secondsToMidnight(), TimeUnit.SECONDS);
        if (daily != null && daily > MAX_DAILY) return Result.error(429, "该邮箱今日发送次数已达上限");

        String ip = getClientIp(request);
        String ipKey = K_IP_DAILY + ip;
        Long ipDaily = redis.opsForValue().increment(ipKey);
        if (ipDaily != null && ipDaily == 1) redis.expire(ipKey, secondsToMidnight(), TimeUnit.SECONDS);
        if (ipDaily != null && ipDaily > MAX_DAILY) return Result.error(429, "该 IP 今日发送次数已达上限");

        // 发送
        String code = randomCode(6);
        mailService.sendVerificationCode(email, code);

        // 存储验证码 + 冷却
        redis.opsForValue().set(K_CODE + email, code, CODE_TTL, TimeUnit.MINUTES);
        redis.opsForValue().set(cdKey, "1", COOLDOWN, TimeUnit.SECONDS);

        return Result.success("验证码已发送，请查收邮件");
    }

    @PostMapping("/verify-code")
    public Result<Map<String, Object>> verifyCode(@RequestBody Map<String, String> body) {
        String email = body.get("email");
        String code = body.get("code");

        String stored = redis.opsForValue().get(K_CODE + email);
        if (stored == null) return Result.error(400, "验证码已过期，请重新获取");
        if (!stored.equals(code.trim())) return Result.error(400, "验证码错误");

        redis.delete(K_CODE + email);
        redis.opsForValue().set(K_VERIFIED + email, "1", VERIFIED_TTL, TimeUnit.MINUTES);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("verified", true);
        data.put("email", email);
        return Result.success(data);
    }

    // 供 AuthController 调用：检查邮箱是否已验证
    public boolean isEmailVerified(String email) {
        return Boolean.TRUE.equals(redis.hasKey(K_VERIFIED + email));
    }

    private String randomCode(int len) {
        String chars = "0123456789";
        var sb = new StringBuilder();
        var rnd = ThreadLocalRandom.current();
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

    private long secondsToMidnight() {
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_YEAR, 1);
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        return (cal.getTimeInMillis() - System.currentTimeMillis()) / 1000;
    }
}
