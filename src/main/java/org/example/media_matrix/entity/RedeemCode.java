package org.example.media_matrix.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.util.Date;

@Data
@TableName("tb_redeem_code")
public class RedeemCode {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String code;
    private Integer planId;
    private String batchId;
    private Integer status; // 0=未使用 1=已使用 2=已作废
    private Long usedBy;
    private Date usedAt;
    private Date createdAt;
}
