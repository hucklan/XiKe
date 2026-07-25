package org.example.media_matrix.aspect;

import jakarta.servlet.http.HttpServletRequest;
import org.example.media_matrix.common.Result;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Aspect
@Component
public class RateLimitAspect {

    // 简单内存计数限流（生产环境可换为 Redis + Lua）
    private final Map<String, AtomicInteger> requestCounts = new ConcurrentHashMap<>();
    private static final int MAX_REQUESTS_PER_MINUTE = 20;

    /**
     * 每分钟自动重置所有计数器，防止永久封锁
     */
    @Scheduled(fixedRate = 60_000)
    public void resetCounters() {
        requestCounts.clear();
    }

    @Around("execution(* org.example.media_matrix.controller..*.*(..))")
    public Object doAround(ProceedingJoinPoint pjp) throws Throwable {
        String clientIp = getClientIp();

        requestCounts.putIfAbsent(clientIp, new AtomicInteger(0));
        int currentCount = requestCounts.get(clientIp).incrementAndGet();

        // 限流拦截：每分钟请求数超过 20 次拦截并向前端返回 429
        if (currentCount > MAX_REQUESTS_PER_MINUTE) {
            return Result.error(429, "🚨 触发网关安全防御：检测到高频刷量请求，已自动拦截并通知管理员！");
        }

        return pjp.proceed();
    }

    /**
     * 从 HttpServletRequest 获取真实客户端 IP
     */
    private String getClientIp() {
        try {
            ServletRequestAttributes attrs =
                    (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attrs == null) {
                return "127.0.0.1";
            }
            HttpServletRequest request = attrs.getRequest();
            // 优先从代理头获取真实 IP
            String ip = request.getHeader("X-Forwarded-For");
            if (ip == null || ip.isBlank() || "unknown".equalsIgnoreCase(ip)) {
                ip = request.getHeader("X-Real-IP");
            }
            if (ip == null || ip.isBlank() || "unknown".equalsIgnoreCase(ip)) {
                ip = request.getRemoteAddr();
            }
            // X-Forwarded-For 可能包含多个 IP，取第一个
            if (ip != null && ip.contains(",")) {
                ip = ip.split(",")[0].trim();
            }
            return ip != null && !ip.isBlank() ? ip : "127.0.0.1";
        } catch (Exception e) {
            return "127.0.0.1";
        }
    }
}