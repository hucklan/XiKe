package org.example.media_matrix.mapper;

import org.apache.ibatis.annotations.Param;
import org.example.media_matrix.entity.TokenUsageLog;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface TokenUsageLogMapper {

    @Insert("INSERT INTO tb_token_usage_log (user_id, prompt_tokens, completion_tokens, total_tokens, accumulated_tokens, response_time_ms) " +
            "VALUES (#{userId}, #{promptTokens}, #{completionTokens}, #{totalTokens}, #{accumulatedTokens}, #{responseTimeMs})")
    int insert(TokenUsageLog log);

    @Select("SELECT COALESCE(SUM(total_tokens), 0) FROM tb_token_usage_log WHERE user_id = #{userId}")
    Integer selectSumTotalTokensByUserId(@Param("userId") Long userId);
}