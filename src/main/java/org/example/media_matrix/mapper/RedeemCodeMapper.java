package org.example.media_matrix.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.*;
import org.example.media_matrix.entity.RedeemCode;
import java.util.List;

@Mapper
public interface RedeemCodeMapper extends BaseMapper<RedeemCode> {

    @Select("SELECT * FROM tb_redeem_code WHERE code = #{code}")
    RedeemCode selectByCode(@Param("code") String code);

    @Update("UPDATE tb_redeem_code SET status = 1, used_by = #{userId}, used_at = NOW() WHERE id = #{id}")
    int markUsed(@Param("id") Long id, @Param("userId") Long userId);

    @Update("UPDATE tb_redeem_code SET status = 2 WHERE id = #{id} AND status = 0")
    int markVoid(@Param("id") Long id);

    @Select("SELECT * FROM tb_redeem_code ORDER BY id DESC LIMIT #{limit} OFFSET #{offset}")
    List<RedeemCode> selectPage(@Param("offset") int offset, @Param("limit") int limit);

    @Select("SELECT COUNT(*) FROM tb_redeem_code")
    long selectCount();

    @Insert("<script>" +
            "INSERT INTO tb_redeem_code (code, plan_id, batch_id) VALUES " +
            "<foreach collection='list' item='c' separator=','>" +
            "(#{c.code}, #{c.planId}, #{c.batchId})" +
            "</foreach>" +
            "</script>")
    int batchInsert(@Param("list") List<RedeemCode> codes);
}
