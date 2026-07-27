package org.example.media_matrix.controller;

import com.alibaba.excel.EasyExcel;
import jakarta.servlet.http.HttpServletRequest;
import org.example.media_matrix.common.Result;
import org.example.media_matrix.dto.BatchExtractDTO;
import org.example.media_matrix.dto.ExportDTO;
import org.example.media_matrix.entity.DocumentChunk;
import org.example.media_matrix.entity.UserSubscription;
import org.example.media_matrix.mapper.DocumentChunkMapper;
import org.example.media_matrix.mapper.UserSubscriptionMapper;
import org.example.media_matrix.service.DocumentExtractionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.bind.annotation.*;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URLEncoder;
import java.util.*;
import java.util.concurrent.TimeUnit;

@RestController
@RequestMapping("/api/extract")
public class DocumentExtractionController {

    @Autowired private DocumentExtractionService extractionService;
    @Autowired private UserSubscriptionMapper userSubscriptionMapper;
    @Autowired private DocumentChunkMapper documentChunkMapper;
    @Autowired(required = false) private StringRedisTemplate redis;

    private static final String GUEST_EXTRACT_KEY = "guest_extracted:";
    private static final int MAX_EXTRACT_CHARS = 30_000;

    /**
     * 批量结构化数据提取接口（支持多文档：传入 docIds 数组）
     */
    @PostMapping("/batch")
    public Result<List<Map<String, Object>>> batchExtract(@RequestBody BatchExtractDTO dto,
                                                           HttpServletRequest request) {
        Long userId = (Long) request.getAttribute("userId");

        // 提取前预检查：计算所有选中文档的总字数
        long totalChars = 0;
        for (String docId : dto.getDocIds()) {
            QueryWrapper<DocumentChunk> qw = new QueryWrapper<>();
            qw.eq("doc_id", docId);
            List<DocumentChunk> chunks = documentChunkMapper.selectList(qw);
            totalChars += chunks.stream()
                    .mapToInt(c -> c.getChunkContent() != null ? c.getChunkContent().length() : 0)
                    .sum();
        }
        if (totalChars > MAX_EXTRACT_CHARS) {
            return Result.error(400, String.format(
                "选中文档总字数（%d）超过上限（%d 字，约 6 万 token）。请减少文档或分次提取。",
                totalChars, MAX_EXTRACT_CHARS));
        }

        // 登录用户：检查并扣减配额
        if (userId != null) {
            UserSubscription sub = userSubscriptionMapper.selectActiveByUserId(userId);
            if (sub == null || sub.getRemainingQuota() <= 0) {
                return Result.error(402, "提取次数已用完，请购买套餐");
            }
            userSubscriptionMapper.decrementQuota(sub.getId());
        } else {
            // 游客后端拦截：Redis 记录 IP，24 小时 TTL（防清除 localStorage/cookie 绕过）
            String ip = getClientIp(request);
            String redisKey = GUEST_EXTRACT_KEY + ip;
            if (redis != null) {
                Boolean exists = redis.hasKey(redisKey);
                if (Boolean.TRUE.equals(exists)) {
                    return Result.error(403, "免费体验已用完（1 次），请注册登录继续使用");
                }
            }
        }

        List<Map<String, Object>> resultList = extractionService.extractDataByDocIds(dto.getDocIds(), dto.getTargetFields());

        // 游客提取成功后标记（只有成功才记录）
        if (userId == null && redis != null) {
            String ip = getClientIp(request);
            redis.opsForValue().set(GUEST_EXTRACT_KEY + ip, "1", 24, TimeUnit.HOURS);
        }

        return Result.success(resultList);
    }

    private String getClientIp(HttpServletRequest request) {
        String ip = request.getHeader("X-Forwarded-For");
        if (ip == null || ip.isBlank() || "unknown".equalsIgnoreCase(ip))
            ip = request.getHeader("X-Real-IP");
        if (ip == null || ip.isBlank() || "unknown".equalsIgnoreCase(ip))
            ip = request.getRemoteAddr();
        return ip != null && !ip.isBlank() ? ip.split(",")[0].trim() : "127.0.0.1";
    }

    /**
     * 动态导出为 Excel 接口
     */
    @PostMapping("/export")
    public void exportToExcel(@RequestBody ExportDTO dto, HttpServletResponse response) {
        try {
            response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            response.setCharacterEncoding("UTF-8");
            String fileName = URLEncoder.encode("结构化文档提炼表_" + System.currentTimeMillis(), "UTF-8");
            response.setHeader("Content-disposition", "attachment;filename*=utf-8''" + fileName + ".xlsx");

            List<Map<String, Object>> dataList = dto.getDataList();
            List<String> fields = dto.getFields();

            List<List<String>> headList = new ArrayList<>();
            for (String field : fields) {
                headList.add(Collections.singletonList(field));
            }

            List<List<Object>> rows = new ArrayList<>();
            for (Map<String, Object> map : dataList) {
                List<Object> row = new ArrayList<>();
                for (String field : fields) {
                    row.add(map.getOrDefault(field, ""));
                }
                rows.add(row);
            }

            // EasyExcel.doWrite() 内部会关闭 OutputStream
            EasyExcel.write(response.getOutputStream())
                    .head(headList)
                    .sheet("提取结果")
                    .doWrite(rows);
        } catch (Exception e) {
            if (!response.isCommitted()) {
                response.setStatus(500);
                response.setContentType("application/json;charset=UTF-8");
                try {
                    response.getWriter().write("{\"code\":500,\"message\":\"Excel 导出失败: " +
                            (e.getMessage() != null ? e.getMessage().replace("\"", "'") : "未知错误") + "\"}");
                } catch (IOException ignored) {}
            }
        }
    }
}