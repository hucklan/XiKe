package org.example.media_matrix.mapper;


import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.*;
import org.example.media_matrix.entity.DocumentChunk;

import java.util.List;

@Mapper
public interface DocumentChunkMapper extends BaseMapper<DocumentChunk>{

    @Insert("INSERT INTO tb_document_chunk (doc_id, file_name, file_size_mb, page_num, chunk_content, user_id) " +
            "VALUES (#{docId}, #{fileName}, #{fileSizeMb}, #{pageNum}, #{chunkContent}, #{userId})")
    int insert(DocumentChunk chunk);

    @Select("SELECT * FROM tb_document_chunk " +
            "WHERE MATCH(chunk_content) AGAINST(#{keyword} IN BOOLEAN MODE) LIMIT 3")
    List<DocumentChunk> searchChunks(@Param("keyword") String keyword);

    @Select("SELECT * FROM tb_document_chunk WHERE user_id = #{userId}")
    List<DocumentChunk> selectByUserId(@Param("userId") Long userId);

    @Delete("DELETE FROM tb_document_chunk WHERE doc_id = #{docId} AND (user_id = #{userId} OR user_id IS NULL)")
    int deleteByDocIdAndUserId(@Param("docId") String docId, @Param("userId") Long userId);

}