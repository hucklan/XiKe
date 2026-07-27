package org.example.media_matrix.mapper;

import org.apache.ibatis.annotations.*;
import org.example.media_matrix.entity.UserSubscription;

@Mapper
public interface UserSubscriptionMapper {

    /** 查询用户当前有效订阅（未过期，且有剩余配额） */
    @Select("SELECT * FROM tb_user_subscription WHERE user_id = #{userId} " +
            "AND remaining_quota > 0 AND expires_at > NOW() " +
            "ORDER BY id DESC LIMIT 1")
    UserSubscription selectActiveByUserId(@Param("userId") Long userId);

    @Insert("INSERT INTO tb_user_subscription (user_id, plan_id, remaining_quota, expires_at, created_at) " +
            "VALUES (#{userId}, #{planId}, #{remainingQuota}, #{expiresAt}, NOW())")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(UserSubscription sub);

    /** 扣减配额（原子操作，防止超扣） */
    @Update("UPDATE tb_user_subscription SET remaining_quota = remaining_quota - 1 " +
            "WHERE id = #{id} AND remaining_quota > 0")
    int decrementQuota(@Param("id") Long id);

    /** 叠加配额 + 延长有效期（兑换码激活） */
    @Update("UPDATE tb_user_subscription SET remaining_quota = remaining_quota + #{quota}, " +
            "expires_at = DATE_ADD(expires_at, INTERVAL #{days} DAY) " +
            "WHERE id = #{id}")
    int addQuotaAndExtend(@Param("id") Long id, @Param("quota") int quota, @Param("days") int days);
}
