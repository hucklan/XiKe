package org.example.media_matrix.controller;

import org.example.media_matrix.common.Result;
import org.example.media_matrix.entity.SubscriptionPlan;
import org.example.media_matrix.mapper.SubscriptionPlanMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/subscription")
public class SubscriptionController {

    @Autowired private SubscriptionPlanMapper planMapper;

    @GetMapping("/plans")
    public Result<List<SubscriptionPlan>> getPlans() {
        List<SubscriptionPlan> plans = planMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<SubscriptionPlan>()
                        .orderByAsc("sort_order"));
        return Result.success(plans);
    }

    @PostMapping("/purchase")
    public Result<Map<String, Object>> purchase(@RequestBody Map<String, Object> body,
                                                @RequestAttribute(value = "userId", required = false) Long userId) {
        return Result.error(503, "支付功能即将上线，敬请期待");
    }
}
