package org.example.media_matrix.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.*;
import org.example.media_matrix.entity.EmailVerification;

@Mapper
public interface EmailVerificationMapper extends BaseMapper<EmailVerification> {

    /** 查询某邮箱今天发送次数 */
    @Select("SELECT COALESCE(MAX(send_count_today), 0) FROM tb_email_verification " +
            "WHERE email = #{email} AND DATE(created_at) = CURDATE()")
    int selectTodaySendCount(@Param("email") String email);

    /** 查询某 IP 今天总发送次数 */
    @Select("SELECT COUNT(*) FROM tb_email_verification " +
            "WHERE ip_address = #{ip} AND DATE(created_at) = CURDATE()")
    int selectTodayCountByIp(@Param("ip") String ip);

    /** 查询最近一条未过期、未使用的验证码 */
    @Select("SELECT * FROM tb_email_verification WHERE email = #{email} " +
            "AND used = FALSE AND expires_at > NOW() ORDER BY id DESC LIMIT 1")
    EmailVerification selectLatestValid(@Param("email") String email);

    /** 查询最近一条已验证的记录（用于注册时确认邮箱已验证） */
    @Select("SELECT * FROM tb_email_verification WHERE email = #{email} " +
            "AND used = TRUE AND expires_at > DATE_SUB(NOW(), INTERVAL 30 MINUTE) " +
            "ORDER BY id DESC LIMIT 1")
    EmailVerification selectLatestVerified(@Param("email") String email);
}
