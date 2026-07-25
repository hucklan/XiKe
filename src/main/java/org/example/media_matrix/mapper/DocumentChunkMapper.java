package org.example.media_matrix.mapper;


import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.*;
import org.example.media_matrix.entity.DocumentChunk;

import java.util.List;

@Mapper
public interface DocumentChunkMapper extends BaseMapper<DocumentChunk>{

    @Insert("INSERT INTO tb_document_chunk (doc_id, file_name, file_size_mb, page_num, chunk_content) " +
            "VALUES (#{docId}, #{fileName}, #{fileSizeMb}, #{pageNum}, #{chunkContent})")
    int insert(DocumentChunk chunk);

    // 基于关键词/全文检索最匹配的前 3 条切片
    @Select("SELECT * FROM tb_document_chunk " +
            "WHERE MATCH(chunk_content) AGAINST(#{keyword} IN BOOLEAN MODE) " +
            "LIMIT 3")
    List<DocumentChunk> searchChunks(@Param("keyword") String keyword);

    // 统计已上传文件总体积 (MB)
    @Select("SELECT IFNULL(SUM(file_size_mb), 0) FROM tb_document_chunk")
    Double selectTotalFileSizeMb();

    @Delete("DELETE FROM tb_document_chunk WHERE doc_id = #{docId}")
    int deleteByDocId(@Param("docId") String docId);

}