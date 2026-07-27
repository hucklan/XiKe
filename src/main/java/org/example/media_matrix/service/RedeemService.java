package org.example.media_matrix.service;

import lombok.extern.slf4j.Slf4j;
import org.example.media_matrix.entity.*;
import org.example.media_matrix.mapper.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.TimeUnit;

@Service
@Slf4j
public class RedeemService {

    @Autowired private RedeemCodeMapper redeemCodeMapper;
    @Autowired private SubscriptionPlanMapper planMapper;
    @Autowired private UserSubscriptionMapper userSubscriptionMapper;
    @Autowired(required = false) private StringRedisTemplate redis;

    // 排除易混淆字符：0、O、1、I、L
    private static final String CHARS = "23456789ABCDEFGHJKMNPQRSTUVWXYZ";
    private static final SecureRandom RNG = new SecureRandom();
    private static final int REDEEM_COOLDOWN_SEC = 60;
    private static final int MAX_FAIL_PER_IP = 5;
    private static final int FAIL_LOCK_MIN = 10;

    /** 生成一个兑换码 */
    private String generateCode() {
        StringBuilder sb = new StringBuilder("XK");
        for (int block = 0; block < 3; block++) {
            sb.append('-');
            for (int i = 0; i < 4; i++) {
                sb.append(CHARS.charAt(RNG.nextInt(CHARS.length())));
            }
        }
        return sb.toString();
    }

    /** 批量生成兑换码（返回生成的码列表） */
    public List<String> generateBatch(int planId, int count) {
        String batchId = UUID.randomUUID().toString();
        List<RedeemCode> codes = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < count; i++) {
            String code;
            do { code = generateCode(); } while (!seen.add(code));
            RedeemCode rc = new RedeemCode();
            rc.setCode(code);
            rc.setPlanId(planId);
            rc.setBatchId(batchId);
            codes.add(rc);
        }
        redeemCodeMapper.batchInsert(codes);
        log.info("批量生成 {} 个兑换码，批次 {}", count, batchId);
        List<String> result = new ArrayList<>();
        for (RedeemCode rc : codes) result.add(rc.getCode());
        return result;
    }

    /** 用户兑换 */
    @Transactional(rollbackFor = Exception.class)
    public SubscriptionPlan redeem(Long userId, String code, String ip) {
        // 1. 验证兑换码
        RedeemCode rc = redeemCodeMapper.selectByCode(code.toUpperCase().trim());
        if (rc == null) throw new IllegalArgumentException("兑换码不存在");
        if (rc.getStatus() != 0) {
            String msg = rc.getStatus() == 1 ? "兑换码已被使用" : "兑换码已作废";
            throw new IllegalArgumentException(msg);
        }

        // 2. 查对应套餐
        SubscriptionPlan plan = planMapper.selectById(rc.getPlanId());
        if (plan == null) throw new IllegalArgumentException("套餐不存在");

        // 3. 查用户当前有效订阅
        UserSubscription activeSub = userSubscriptionMapper.selectActiveByUserId(userId);

        if (activeSub != null) {
            // 叠加：配额累加 + 日期延长
            userSubscriptionMapper.addQuotaAndExtend(
                activeSub.getId(),
                plan.getExtractionQuota(),
                plan.getValidityDays()
            );
        } else {
            // 首次订阅
            long expireMillis = System.currentTimeMillis() + plan.getValidityDays() * 86400000L;
            UserSubscription sub = new UserSubscription();
            sub.setUserId(userId);
            sub.setPlanId(plan.getId());
            sub.setRemainingQuota(plan.getExtractionQuota());
            sub.setExpiresAt(new Date(expireMillis));
            userSubscriptionMapper.insert(sub);
        }

        // 4. 标记码已使用
        redeemCodeMapper.markUsed(rc.getId(), userId);

        log.info("用户 {} 成功兑换 {} → 套餐 {}", userId, code, plan.getName());
        return plan;
    }

    /** 预校验兑换码（不消耗，仅查询对应套餐信息） */
    public SubscriptionPlan preview(String code) {
        RedeemCode rc = redeemCodeMapper.selectByCode(code.toUpperCase().trim());
        if (rc == null || rc.getStatus() != 0) return null;
        return planMapper.selectById(rc.getPlanId());
    }

    /** 防刷检查（返回错误消息，null = 通过） */
    public String checkRateLimit(Long userId, String ip) {
        if (redis == null) return null;
        // 60s 冷却
        String cdKey = "redeem_cd:" + userId;
        if (Boolean.TRUE.equals(redis.hasKey(cdKey))) {
            Long ttl = redis.getExpire(cdKey, TimeUnit.SECONDS);
            return "请 " + (ttl != null ? ttl : 60) + " 秒后再试";
        }
        // IP 频控
        String failKey = "redeem_fail:" + ip;
        String failCount = redis.opsForValue().get(failKey);
        if (failCount != null && Integer.parseInt(failCount) >= MAX_FAIL_PER_IP) {
            return "兑换失败次数过多，请 " + FAIL_LOCK_MIN + " 分钟后再试";
        }
        return null;
    }

    /** 记录防刷状态 */
    public void recordRateLimit(Long userId, String ip) {
        if (redis == null) return;
        redis.opsForValue().set("redeem_cd:" + userId, "1", REDEEM_COOLDOWN_SEC, TimeUnit.SECONDS);
    }

    /** 记录兑换失败（防暴力破解） */
    public void recordFail(String ip) {
        if (redis == null) return;
        String failKey = "redeem_fail:" + ip;
        Long count = redis.opsForValue().increment(failKey);
        if (count != null && count == 1) {
            redis.expire(failKey, FAIL_LOCK_MIN, TimeUnit.MINUTES);
        }
    }
}
