package org.example.media_matrix.aspect;

import jakarta.servlet.http.HttpServletRequest;
import org.example.media_matrix.common.Result;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.concurrent.TimeUnit;

@Aspect
@Component
public class RateLimitAspect {

    @Autowired
    private StringRedisTemplate redis;

    private static final int MAX_REQUESTS_PER_MINUTE = 20;
    private static final String KEY_PREFIX = "rate_limit:";

    @Around("execution(* org.example.media_matrix.controller..*.*(..))")
    public Object doAround(ProceedingJoinPoint pjp) throws Throwable {
        String ip = getClientIp();
        String key = KEY_PREFIX + ip;

        Long count = redis.opsForValue().increment(key);
        // 首次设置 TTL（INCR 只执行一次 expire）
        if (count != null && count == 1) {
            redis.expire(key, 60, TimeUnit.SECONDS);
        }

        if (count != null && count > MAX_REQUESTS_PER_MINUTE) {
            return Result.error(429, "🚨 触发网关安全防御：检测到高频刷量请求，已自动拦截！");
        }

        return pjp.proceed();
    }

    private String getClientIp() {
        try {
            var attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attrs == null) return "127.0.0.1";
            HttpServletRequest request = attrs.getRequest();
            String ip = request.getHeader("X-Forwarded-For");
            if (ip == null || ip.isBlank() || "unknown".equalsIgnoreCase(ip))
                ip = request.getHeader("X-Real-IP");
            if (ip == null || ip.isBlank() || "unknown".equalsIgnoreCase(ip))
                ip = request.getRemoteAddr();
            if (ip != null && ip.contains(",")) ip = ip.split(",")[0].trim();
            return ip != null && !ip.isBlank() ? ip : "127.0.0.1";
        } catch (Exception e) {
            return "127.0.0.1";
        }
    }
}
