package org.example.media_matrix.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.example.media_matrix.common.Result;
import org.example.media_matrix.entity.Feedback;
import org.example.media_matrix.entity.RedeemCode;
import org.example.media_matrix.entity.SubscriptionPlan;
import org.example.media_matrix.mapper.FeedbackMapper;
import org.example.media_matrix.mapper.RedeemCodeMapper;
import org.example.media_matrix.mapper.UserMapper;
import org.example.media_matrix.service.RedeemService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.*;

@RestController
public class RedeemController {

    @Autowired private RedeemService redeemService;
    @Autowired private RedeemCodeMapper redeemCodeMapper;
    @Autowired private FeedbackMapper feedbackMapper;
    @Autowired private UserMapper userMapper;

    // ==================== 用户端 ====================

    /** 用户兑换 */
    @PostMapping("/api/subscription/redeem")
    public Result<Map<String, Object>> redeem(@RequestBody Map<String, String> body,
                                              @RequestAttribute(value = "userId", required = false) Long userId,
                                              HttpServletRequest request) {
        if (userId == null) return Result.error(401, "请先登录");

        String code = body.get("code");
        if (code == null || code.isBlank()) return Result.error(400, "请输入兑换码");

        String ip = getClientIp(request);

        // 防刷
        String limitMsg = redeemService.checkRateLimit(userId, ip);
        if (limitMsg != null) return Result.error(429, limitMsg);

        try {
            SubscriptionPlan plan = redeemService.redeem(userId, code, ip);
            redeemService.recordRateLimit(userId, ip);

            Map<String, Object> data = new LinkedHashMap<>();
            data.put("planName", plan.getName());
            data.put("quota", plan.getExtractionQuota());
            data.put("validityDays", plan.getValidityDays());
            data.put("message", plan.getName() + " 已激活！" + plan.getExtractionQuota() + " 次提取 + " + plan.getValidityDays() + " 天" + " 已添加到你的账户");
            return Result.success(data);
        } catch (IllegalArgumentException e) {
            redeemService.recordFail(ip);
            return Result.error(400, e.getMessage());
        }
    }

    /** 预校验兑换码（返回套餐信息，不消耗） */
    @PostMapping("/api/subscription/redeem-preview")
    public Result<SubscriptionPlan> preview(@RequestBody Map<String, String> body) {
        String code = body.get("code");
        if (code == null || code.isBlank()) return Result.error(400, "请输入兑换码");
        SubscriptionPlan plan = redeemService.preview(code);
        if (plan == null) return Result.error(404, "兑换码无效或已使用");
        return Result.success(plan);
    }

    // ==================== 管理员端 ====================

    private boolean isAdmin(Long userId) {
        if (userId == null) return false;
        var user = userMapper.selectById(userId);
        return user != null && user.getIsAdmin() != null && user.getIsAdmin() == 1;
    }

    @GetMapping("/api/admin/codes")
    public Result<Map<String, Object>> listCodes(@RequestParam(defaultValue = "1") int page,
                                                  @RequestParam(defaultValue = "20") int size,
                                                  @RequestAttribute(value = "userId") Long userId) {
        if (!isAdmin(userId)) return Result.error(403, "无权限");
        int offset = (page - 1) * size;
        List<RedeemCode> list = redeemCodeMapper.selectPage(offset, size);
        long total = redeemCodeMapper.selectCount();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("list", list);
        data.put("total", total);
        data.put("page", page);
        data.put("size", size);
        return Result.success(data);
    }

    @PostMapping("/api/admin/codes/generate")
    public Result<Map<String, Object>> generate(@RequestBody Map<String, Object> body,
                                                 @RequestAttribute(value = "userId") Long userId) {
        if (!isAdmin(userId)) return Result.error(403, "无权限");
        int planId = Integer.parseInt(body.get("planId").toString());
        int count = Integer.parseInt(body.get("count").toString());
        if (count < 1 || count > 1000) return Result.error(400, "数量需在 1~1000 之间");

        List<String> codes = redeemService.generateBatch(planId, count);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("count", codes.size());
        data.put("codes", codes);
        return Result.success(data);
    }

    @PutMapping("/api/admin/codes/{id}/void")
    public Result<?> voidCode(@PathVariable Long id,
                               @RequestAttribute(value = "userId") Long userId) {
        if (!isAdmin(userId)) return Result.error(403, "无权限");
        int rows = redeemCodeMapper.markVoid(id);
        return rows > 0 ? Result.success("已作废") : Result.error(400, "操作失败（可能已使用）");
    }

    @GetMapping("/api/admin/codes/export")
    public void exportCodes(@RequestAttribute(value = "userId") Long userId,
                             HttpServletResponse response) throws IOException {
        if (!isAdmin(userId)) { response.sendError(403); return; }
        response.setContentType("text/csv;charset=UTF-8");
        response.setHeader("Content-Disposition", "attachment;filename=redeem_codes.csv");

        PrintWriter w = new PrintWriter(new OutputStreamWriter(response.getOutputStream(), StandardCharsets.UTF_8));
        w.write('﻿'); // BOM for Excel
        w.println("兑换码,套餐ID,批次号,状态,使用者ID,使用时间,生成时间");

        int offset = 0, batch = 1000;
        List<RedeemCode> list;
        do {
            list = redeemCodeMapper.selectPage(offset, batch);
            for (RedeemCode rc : list) {
                w.printf("%s,%d,%s,%d,%s,%s,%s%n",
                    rc.getCode(), rc.getPlanId(),
                    rc.getBatchId() != null ? rc.getBatchId() : "",
                    rc.getStatus(),
                    rc.getUsedBy() != null ? rc.getUsedBy().toString() : "",
                    rc.getUsedAt() != null ? rc.getUsedAt().toString() : "",
                    rc.getCreatedAt() != null ? rc.getCreatedAt().toString() : "");
            }
            offset += batch;
        } while (!list.isEmpty());
        w.flush();
    }

    // ==================== 管理员：反馈 + 统计 ====================

    @GetMapping("/api/admin/feedback")
    public Result<Map<String, Object>> listFeedback(@RequestParam(defaultValue = "1") int page,
                                                     @RequestParam(defaultValue = "20") int size,
                                                     @RequestAttribute(value = "userId") Long userId) {
        if (!isAdmin(userId)) return Result.error(403, "无权限");
        int offset = (page - 1) * size;
        List<Feedback> list = feedbackMapper.selectPage(offset, size);
        long total = feedbackMapper.selectCount();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("list", list);
        data.put("total", total);
        return Result.success(data);
    }

    @GetMapping("/api/admin/stats")
    public Result<Map<String, Object>> getStats(@RequestAttribute(value = "userId") Long userId) {
        if (!isAdmin(userId)) return Result.error(403, "无权限");
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("userCount", userMapper.selectCount(null));
        data.put("codeCount", redeemCodeMapper.selectCount());
        data.put("feedbackCount", feedbackMapper.selectCount());
        // 查询有有效订阅的用户数（remaining_quota > 0 AND expires_at > NOW()）
        data.put("activeSubs", userMapper.selectActiveSubscriptionCount());
        return Result.success(data);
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
