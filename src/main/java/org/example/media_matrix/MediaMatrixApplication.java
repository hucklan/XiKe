package org.example.media_matrix;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.EnableAspectJAutoProxy;

@SpringBootApplication
@EnableAspectJAutoProxy // AOP 限流
@MapperScan("org.example.media_matrix.mapper")
public class MediaMatrixApplication {
    public static void main(String[] args) {
        SpringApplication.run(MediaMatrixApplication.class, args);
    }
}