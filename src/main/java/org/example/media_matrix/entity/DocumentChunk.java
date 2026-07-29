package org.example.media_matrix.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName; // 👈 引入注解
import lombok.Data;

import java.util.Date;

@Data
@TableName("tb_document_chunk") // 👈 告诉 MyBatis-Plus 映射真实的表名 tb_document_chunk
public class DocumentChunk {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String docId;

    private String fileName;

    private Double fileSizeMb;

    private Integer pageNum;

    private String chunkContent;

    private Date createTime;
    private Long userId;
}