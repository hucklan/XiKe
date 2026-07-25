package org.example.media_matrix.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.util.Date;

@Data
@TableName("tb_token_usage_log")
public class TokenUsageLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    // 💡 补齐这个 missing 字段（MyBatis 会自动把 user_id 下划线映射为 userId 驼峰）
    private Long userId;

    private String modelName;

    private Integer promptTokens;

    private Integer completionTokens;

    private Integer totalTokens;

    // 💡 顺便检查是否补齐了 SQL 中的另外两个字段：
    private Integer accumulatedTokens;

    private Long responseTimeMs;

    private Date createTime;
}