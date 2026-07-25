package org.example.media_matrix.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class JacksonConfig {

    @Bean
    public ObjectMapper objectMapper() {
        // 创建并返回 ObjectMapper 实例，Spring 会自动将其注入到容器中
        return new ObjectMapper();
    }
}