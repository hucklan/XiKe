package org.example.media_matrix.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.util.Date;

@Data
@TableName("tb_email_verification")
public class EmailVerification {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String email;
    private String code;
    private Date expiresAt;
    private Boolean used;
    private Integer sendCountToday;
    private Date lastSendAt;
    private String ipAddress;
    private Date createdAt;
}
