package org.example.media_matrix.service;

import lombok.extern.slf4j.Slf4j;
import org.apache.tika.Tika;
import org.example.media_matrix.entity.*;
import org.example.media_matrix.mapper.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import java.io.InputStream;
import java.util.*;
import java.util.stream.Collectors;

@Service
@Slf4j
public class DocumentService {

    @Autowired
    private DocumentChunkMapper documentChunkMapper;

    // 单例复用 Tika 实例，提高解析效率
    private final Tika tika = new Tika();

    // 允许上传的文件扩展名白名单
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(
            "pdf", "doc", "docx", "txt", "md", "xls", "xlsx", "ppt", "pptx", "html", "htm", "csv", "rtf"
    );

    /**
     * 读取上传的 PDF/Word/TXT 文件，自动提取文本并切片入库（事务保护，中途失败全部回滚）
     */
    @Transactional(rollbackFor = Exception.class)
    public String processAndChunkDocument(MultipartFile file) throws Exception {
        String fileName = file.getOriginalFilename();

        // 文件类型白名单校验
        if (fileName != null && fileName.contains(".")) {
            String ext = fileName.substring(fileName.lastIndexOf('.') + 1).toLowerCase();
            if (!ALLOWED_EXTENSIONS.contains(ext)) {
                throw new IllegalArgumentException(
                        "不支持的文件类型 ." + ext + "，允许的类型: " + String.join(", ", ALLOWED_EXTENSIONS));
            }
        }

        String docId = UUID.randomUUID().toString();
        double fileSizeMb = file.getSize() / (1024.0 * 1024.0);

        // 1. 使用 Apache Tika 自动识别格式并提取纯文本内容
        String extractedText;
        try (InputStream inputStream = file.getInputStream()) {
            extractedText = tika.parseToString(inputStream);
        } catch (Exception e) {
            log.error("Tika 解析文件失败: {}", fileName, e);
            throw new IllegalArgumentException(
                    "文件解析失败（" + e.getClass().getSimpleName() + ": " +
                    (e.getMessage() != null ? e.getMessage().substring(0, Math.min(100, e.getMessage().length())) : "未知错误") +
                    "）。请确认文件未被密码保护或损坏。");
        }

        if (extractedText == null || extractedText.trim().isEmpty()) {
            throw new IllegalArgumentException("无法从上传文件中提取到有效文本，请确认文件是否为扫描件图片或密码保护文件。");
        }

        // 2. 清理多余空行与格式化符号
        extractedText = cleanText(extractedText);

        // 3. 按照规则切片（例如每 400 字一段）
        List<String> chunks = splitTextIntoChunks(extractedText, 400);

        // 4. 批量切片入库
        int pageCounter = 1;
        for (String chunkText : chunks) {
            DocumentChunk chunk = new DocumentChunk();
            chunk.setDocId(docId);
            chunk.setFileName(fileName);
            chunk.setFileSizeMb(fileSizeMb);
            chunk.setPageNum(pageCounter++);
            chunk.setChunkContent(chunkText);

            documentChunkMapper.insert(chunk);
        }

        return docId;
    }

    /**
     * 文本清洗：去除冗余换行与制表符，保留连续语意
     */
    private String cleanText(String rawText) {
        return rawText.replaceAll("\r\n", "\n")
                .replaceAll("\n{3,}", "\n\n") // 压缩连续多个空行
                .trim();
    }

    /**
     * 固定步长 Chunking 切片算法
     */
    private List<String> splitTextIntoChunks(String text, int chunkSize) {
        List<String> chunks = new ArrayList<>();
        int length = text.length();
        for (int i = 0; i < length; i += chunkSize) {
            chunks.add(text.substring(i, Math.min(length, i + chunkSize)));
        }
        return chunks;
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteDocument(String docId) {
        documentChunkMapper.deleteByDocId(docId);
    }

    /**
     * 获取去重后的已上传文档列表 (包含 docId, fileName, 总页数/切片数)
     */
    public List<Map<String, Object>> getDocumentList() {
        List<DocumentChunk> chunks = documentChunkMapper.selectList(null);
        // 按 docId 分组统计
        Map<String, List<DocumentChunk>> grouped = chunks.stream()
                .collect(Collectors.groupingBy(DocumentChunk::getDocId));

        List<Map<String, Object>> result = new ArrayList<>();
        grouped.forEach((docId, list) -> {
            if (!list.isEmpty()) {
                Map<String, Object> map = new HashMap<>();
                map.put("docId", docId);
                map.put("fileName", list.get(0).getFileName());
                map.put("fileSizeMb", list.get(0).getFileSizeMb());
                map.put("chunkCount", list.size());
                result.add(map);
            }
        });
        return result;
    }
}