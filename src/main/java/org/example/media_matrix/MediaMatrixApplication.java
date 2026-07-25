package org.example.media_matrix;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableAspectJAutoProxy // 开启 AOP 代理（使 RateLimitAspect 防刷量生效）
@EnableScheduling       // 开启定时任务（RateLimitAspect 每分钟重置计数器）
@MapperScan("org.example.media_matrix.mapper") // 扫描你的 Mapper 接口路径（根据实际包名调整）
public class MediaMatrixApplication {
    public static void main(String[] args) {
        SpringApplication.run(MediaMatrixApplication.class, args);
    }
}