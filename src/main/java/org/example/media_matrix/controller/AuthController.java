package org.example.media_matrix.controller;

import org.example.media_matrix.common.Result;
import org.example.media_matrix.config.JwtUtil;
import org.example.media_matrix.entity.User;
import org.example.media_matrix.entity.UserSubscription;
import org.example.media_matrix.mapper.UserMapper;
import org.example.media_matrix.mapper.UserSubscriptionMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.security.MessageDigest;
import java.util.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    @Autowired private UserMapper userMapper;
    @Autowired private UserSubscriptionMapper userSubscriptionMapper;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private VerificationController verificationController;

    @PostMapping("/register")
    public Result<Map<String, Object>> register(@RequestBody Map<String, String> body) {
        String username = body.get("username");
        String password = body.get("password");
        String email = body.get("email");
        if (username == null || username.isBlank() || password == null || password.isBlank()) {
            return Result.error(400, "用户名和密码不能为空");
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
