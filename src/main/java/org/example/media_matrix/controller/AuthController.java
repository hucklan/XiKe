package org.example.media_matrix.controller;

import org.example.media_matrix.common.Result;
import org.example.media_matrix.config.CaptchaUtil;
import org.example.media_matrix.config.JwtUtil;
import org.example.media_matrix.entity.User;
import org.example.media_matrix.entity.UserSubscription;
import org.example.media_matrix.mapper.UserMapper;
import org.example.media_matrix.mapper.UserSubscriptionMapper;
import org.example.media_matrix.service.MailService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.bind.annotation.*;

import jakarta.servlet.http.HttpServletRequest;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    @Autowired private UserMapper userMapper;
    @Autowired private UserSubscriptionMapper userSubscriptionMapper;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private VerificationController verificationController;
    @Autowired private CaptchaUtil captchaUtil;
    @Autowired private MailService mailService;
    @Autowired private StringRedisTemplate redis;

    @PostMapping("/register")
    public Result<Map<String, Object>> register(@RequestBody Map<String, String> body) {
        String username = body.get("username");
        String password = body.get("password");
        String email = body.get("email");
        if (username == null || username.isBlank() || password == null || password.isBlank()) {
            return Result.error(400, "用户名和密码不能为空");
        }
        if (!password.matches("^(?=.*[a-zA-Z])(?=.*\\d).{8,}$")) {
            return Result.error(400, "密码至少8位，必须同时包含字母和数字");
        }
        if (email == null || email.isBlank() || !email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
            return Result.error(400, "请输入有效的邮箱地址");
        }
        if (userMapper.selectByUsername(username) != null) {
            return Result.error(409, "用户名已存在");
        }
        if (userMapper.selectByEmail(email) != null) {
            return Result.error(409, "该邮箱已被注册");
        }

        // Redis 检查邮箱是否已验证
        if (!verificationController.isEmailVerified(email)) {
            return Result.error(400, "请先完成邮箱验证");
        }

        User user = new User();
        user.setUsername(username);
        user.setEmail(email);
        user.setPasswordHash(sha256(password));
        user.setCreatedAt(new Date());
        userMapper.insert(user);

        String token = jwtUtil.generateToken(user.getId(), user.getUsername());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("token", token);
        data.put("userId", user.getId());
        data.put("username", user.getUsername());
        data.put("quota", 0);
        return Result.success(data);
    }

    @PostMapping("/login")
    public Result<Map<String, Object>> login(@RequestBody Map<String, String> body) {
        String username = body.get("username");
        String password = body.get("password");
        User user = userMapper.selectByUsername(username);
        if (user == null || !sha256(password).equals(user.getPasswordHash())) {
            return Result.error(401, "用户名或密码错误");
        }

        String token = jwtUtil.generateToken(user.getId(), user.getUsername());
        UserSubscription sub = userSubscriptionMapper.selectActiveByUserId(user.getId());
        int quota = (sub != null) ? sub.getRemainingQuota() : 0;

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("token", token);
        data.put("userId", user.getId());
        data.put("username", user.getUsername());
        data.put("quota", quota);
        data.put("isAdmin", user.getIsAdmin() != null && user.getIsAdmin() == 1);
        if (sub != null) {
            data.put("planName", "plan-" + sub.getPlanId());
            data.put("expiresAt", sub.getExpiresAt());
        }
        return Result.success(data);
    }

    @GetMapping("/me")
    public Result<Map<String, Object>> me(@RequestAttribute(value = "userId", required = false) Long userId) {
        if (userId == null) return Result.error(401, "请先登录");

        User user = userMapper.selectById(userId);
        if (user == null) return Result.error(404, "用户不存在");

        UserSubscription sub = userSubscriptionMapper.selectActiveByUserId(userId);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("userId", user.getId());
        data.put("username", user.getUsername());
        data.put("quota", sub != null ? sub.getRemainingQuota() : 0);
        data.put("expiresAt", sub != null ? sub.getExpiresAt() : null);
        data.put("planId", sub != null ? sub.getPlanId() : null);
        data.put("isAdmin", user.getIsAdmin() != null && user.getIsAdmin() == 1);
        return Result.success(data);
    }

    // ==================== 密码重置 ====================

    @PostMapping("/reset-password/request")
    public Result<String> requestPasswordReset(@RequestBody Map<String, String> body, HttpServletRequest request) {
        String email = body.get("email");
        String ticketId = body.get("captchaTicket");
        String answer = body.get("captchaAnswer");

        if (email == null || email.isBlank()) return Result.error(400, "请输入邮箱");
        if (!email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) return Result.error(400, "邮箱格式不正确");

        User user = userMapper.selectByEmail(email);
        if (user == null) return Result.error(400, "该邮箱未注册");

        if (ticketId == null || !captchaUtil.validate(ticketId, answer))
            return Result.error(400, "图形验证码错误或已过期");

        // 60s 冷却
        String cdKey = "pwd_reset_cd:" + email;
        if (Boolean.TRUE.equals(redis.hasKey(cdKey))) {
            Long ttl = redis.getExpire(cdKey, TimeUnit.SECONDS);
            return Result.error(429, "请 " + (ttl != null ? ttl : 60) + " 秒后再试");
        }

        // 每日上限
        String dailyKey = "pwd_reset_daily:" + email;
        Long daily = redis.opsForValue().increment(dailyKey);
        if (daily != null && daily == 1) redis.expire(dailyKey, secondsToMidnight(), TimeUnit.SECONDS);
        if (daily != null && daily > 5) return Result.error(429, "该邮箱今日重置次数已达上限");

        String code = randomCode(6);
        mailService.sendVerificationCode(email, code);
        redis.opsForValue().set("pwd_reset_code:" + email, code, 10, TimeUnit.MINUTES);
        redis.opsForValue().set(cdKey, "1", 60, TimeUnit.SECONDS);

        return Result.success("验证码已发送，请查收邮件");
    }

    @PostMapping("/reset-password")
    public Result<String> resetPassword(@RequestBody Map<String, String> body) {
        String email = body.get("email");
        String code = body.get("code");
        String newPassword = body.get("newPassword");

        if (email == null || email.isBlank()) return Result.error(400, "邮箱不能为空");
        if (code == null || code.isBlank()) return Result.error(400, "验证码不能为空");
        if (newPassword == null || newPassword.isBlank()) return Result.error(400, "新密码不能为空");
        if (!newPassword.matches("^(?=.*[a-zA-Z])(?=.*\\d).{8,}$"))
            return Result.error(400, "密码至少8位，必须同时包含字母和数字");

        String stored = redis.opsForValue().get("pwd_reset_code:" + email);
        if (stored == null) return Result.error(400, "验证码已过期，请重新获取");
        if (!stored.equals(code.trim())) return Result.error(400, "验证码错误");

        userMapper.updatePasswordByEmail(email, sha256(newPassword));
        redis.delete("pwd_reset_code:" + email);
        return Result.success("密码已重置，请使用新密码登录");
    }

    private static String randomCode(int len) {
        String chars = "0123456789";
        var sb = new StringBuilder();
        var rnd = ThreadLocalRandom.current();
        for (int i = 0; i < len; i++) sb.append(chars.charAt(rnd.nextInt(chars.length())));
        return sb.toString();
    }

    private long secondsToMidnight() {
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_YEAR, 1);
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        return (cal.getTimeInMillis() - System.currentTimeMillis()) / 1000;
    }

    private static String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(input.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) { throw new RuntimeException(e); }
    }
}
