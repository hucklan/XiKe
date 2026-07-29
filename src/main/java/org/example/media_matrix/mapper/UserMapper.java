package org.example.media_matrix.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.*;
import org.example.media_matrix.entity.User;

@Mapper
public interface UserMapper extends BaseMapper<User> {

    @Select("SELECT * FROM tb_user WHERE username = #{username}")
    User selectByUsername(@Param("username") String username);

    @Select("SELECT * FROM tb_user WHERE email = #{email}")
    User selectByEmail(@Param("email") String email);

    @Update("UPDATE tb_user SET password_hash = #{hash} WHERE email = #{email}")
    int updatePasswordByEmail(@Param("email") String email, @Param("hash") String hash);

    @Select("SELECT COUNT(*) FROM tb_user_subscription WHERE remaining_quota > 0 AND expires_at > NOW()")
    int selectActiveSubscriptionCount();
}
