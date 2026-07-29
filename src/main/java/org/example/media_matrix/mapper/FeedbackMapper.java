package org.example.media_matrix.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.example.media_matrix.entity.Feedback;

import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import java.util.List;

@Mapper
public interface FeedbackMapper extends BaseMapper<Feedback> {

    @Select("SELECT * FROM tb_feedback ORDER BY created_at DESC LIMIT #{limit} OFFSET #{offset}")
    List<Feedback> selectPage(@Param("offset") int offset, @Param("limit") int limit);

    @Select("SELECT COUNT(*) FROM tb_feedback")
    long selectCount();
}
