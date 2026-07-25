package org.example.media_matrix.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.example.media_matrix.common.Result;
import org.example.media_matrix.mapper.UserSubscriptionMapper;
import org.example.media_matrix.entity.UserSubscription;
import org.example.media_matrix.service.DocumentService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/document")
public class DocumentController {

    @Autowired private DocumentService documentService;
    @Autowired private UserSubscriptionMapper userSubscriptionMapper;

    @PostMapping("/upload")
    public Result<String> upload(@RequestParam("file") MultipartFile file,
                                  HttpServletRequest request) throws Exception {
        // 登录用户检查配额
        Long userId = (Long) request.getAttribute("userId");
        if (userId != null) {
            UserSubscription sub = userSubscriptionMapper.selectActiveByUserId(userId);
            if (sub == null || sub.getRemainingQuota() <= 0) {
                return Result.error(402, "提取次数已用完，请购买套餐");
            }
        }

        String docId = documentService.processAndChunkDocument(file);
        return Result.success(docId);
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