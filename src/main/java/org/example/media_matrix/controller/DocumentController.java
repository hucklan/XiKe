package org.example.media_matrix.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.example.media_matrix.common.Result;
import org.example.media_matrix.mapper.UserSubscriptionMapper;
import org.example.media_matrix.entity.UserSubscription;
import org.example.media_matrix.service.DocumentService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.*;
import java.util.concurrent.TimeUnit;

@RestController
@RequestMapping("/api/document")
public class DocumentController {

    @Autowired private DocumentService documentService;
    @Autowired private UserSubscriptionMapper userSubscriptionMapper;
    @Autowired(required = false) private StringRedisTemplate redis;

    private static final String GUEST_UPLOAD_KEY = "guest_uploaded:";

    @PostMapping("/upload")
    public Result<String> upload(@RequestParam("file") MultipartFile file,
                                  HttpServletRequest request) throws Exception {
        Long userId = (Long) request.getAttribute("userId");
        if (userId != null) {
            UserSubscription sub = userSubscriptionMapper.selectActiveByUserId(userId);
            if (sub == null || sub.getRemainingQuota() <= 0) {
                return Result.error(402, "提取次数已用完，请购买套餐");
            }
        } else {
            // 游客后端拦截：Redis 记录 IP，24 小时 TTL（跨重启持久化，防清除 cookie/localStorage 绕过）
            String ip = getClientIp(request);
            String redisKey = GUEST_UPLOAD_KEY + ip;
            if (redis != null) {
                Boolean exists = redis.hasKey(redisKey);
                if (Boolean.TRUE.equals(exists)) {
                    return Result.error(403, "游客仅限上传 1 个文档，请注册登录后继续");
                }
            }
            // 标记游客已上传（写入 Redis + 兜底内存）
            if (redis != null) {
                redis.opsForValue().set(redisKey, "1", 24, TimeUnit.HOURS);
            }
        }

        String docId = documentService.processAndChunkDocument(file, userId);
        return Result.success(docId);
    }

    private String getClientIp(HttpServletRequest request) {
        String ip = request.getHeader("X-Forwarded-For");
        if (ip == null || ip.isBlank() || "unknown".equalsIgnoreCase(ip))
            ip = request.getHeader("X-Real-IP");
        if (ip == null || ip.isBlank() || "unknown".equalsIgnoreCase(ip))
            ip = request.getRemoteAddr();
        return ip != null && !ip.isBlank() ? ip.split(",")[0].trim() : "127.0.0.1";
    }

    @GetMapping("/list")
    public Result<List<Map<String, Object>>> getList(HttpServletRequest request) {
        Long userId = (Long) request.getAttribute("userId");
        return Result.success(documentService.getDocumentList(userId));
    }

    @DeleteMapping("/{docId}")
    public Result<Boolean> delete(@PathVariable("docId") String docId,
                                   HttpServletRequest request) {
        Long userId = (Long) request.getAttribute("userId");
        documentService.deleteDocument(docId, userId);
        return Result.success(true);
    }
}
