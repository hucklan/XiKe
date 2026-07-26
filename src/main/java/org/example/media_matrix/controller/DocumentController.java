package org.example.media_matrix.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.example.media_matrix.common.Result;
import org.example.media_matrix.mapper.UserSubscriptionMapper;
import org.example.media_matrix.entity.UserSubscription;
import org.example.media_matrix.service.DocumentService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.*;

@RestController
@RequestMapping("/api/document")
public class DocumentController {

    @Autowired private DocumentService documentService;
    @Autowired private UserSubscriptionMapper userSubscriptionMapper;

    // 游客 IP 上传计数（简单内存实现，重启清零）
    private final Map<String, Boolean> guestUploaded = new java.util.concurrent.ConcurrentHashMap<>();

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
            // 游客后端拦截：每 IP 最多上传 1 次
            String ip = getClientIp(request);
            if (guestUploaded.putIfAbsent(ip, true) != null) {
                return Result.error(403, "游客仅限上传 1 个文档，请注册登录后继续");
            }
        }

        String docId = documentService.processAndChunkDocument(file);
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

    // 💡 新增：获取文档列表
    @GetMapping("/list")
    public Result<List<Map<String, Object>>> getList() {
        return Result.success(documentService.getDocumentList());
    }

    // 💡 新增：根据 docId 删除文档
    @DeleteMapping("/{docId}")
    public Result<Boolean> delete(@PathVariable("docId") String docId) {
        documentService.deleteDocument(docId);
        return Result.success(true);
    }
}