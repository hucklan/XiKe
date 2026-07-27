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
        byte[] rawBytes = file.getBytes();
        String extractedText;
        try {
            extractedText = tika.parseToString(new java.io.ByteArrayInputStream(rawBytes));
        } catch (Exception e) {
            // Tika 对极小文本文件可能识别失败，回退到 UTF-8 纯文本读取
            log.warn("Tika 解析文件失败，尝试纯文本回退: {} ({})", fileName, e.getClass().getSimpleName());
            extractedText = new String(rawBytes, java.nio.charset.StandardCharsets.UTF_8);
        }

        if (extractedText == null || extractedText.trim().isEmpty()) {
            // Tika 返回空文本时也回退到纯文本
            log.warn("Tika 返回空文本，回退到纯文本: {}", fileName);
            extractedText = new String(rawBytes, java.nio.charset.StandardCharsets.UTF_8);
            if (extractedText.trim().isEmpty()) {
                throw new IllegalArgumentException("无法从上传文件中提取到有效文本，请确认文件是否为扫描件图片或密码保护文件。");
            }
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
     * 语义感知切片算法：优先按段落边界切分，超长段落再按固定步长切分。
     * 避免 TXT/纯文本文档在段落中间被截断。
     */
    private List<String> splitTextIntoChunks(String text, int maxChunkSize) {
        List<String> chunks = new ArrayList<>();
        // 1. 先按段落（连续两个换行）切分
        String[] paragraphs = text.split("\n\n+");
        StringBuilder current = new StringBuilder();

        for (String p : paragraphs) {
            String trimmed = p.trim();
            if (trimmed.isEmpty()) continue;

            // 如果当前累加器加上新段落后不超过上限，则合并
            if (current.length() > 0 && current.length() + trimmed.length() + 2 <= maxChunkSize) {
                current.append("\n\n").append(trimmed);
            } else {
                // 当前累加器有内容，先保存
                if (current.length() > 0) {
                    chunks.add(current.toString());
                }
                current = new StringBuilder(trimmed);
            }

            // 如果单个段落超过上限，按固定步长切分
            while (current.length() > maxChunkSize) {
                int splitPos = findSmartSplitPos(current.toString(), maxChunkSize);
                chunks.add(current.substring(0, splitPos));
                current = new StringBuilder(current.substring(splitPos).trim());
            }
        }

        // 保存最后一段
        if (current.length() > 0) {
            chunks.add(current.toString());
        }

        // 兜底：如果完全没有段落概念（极短或无换行文本），回退到固定步长
        if (chunks.isEmpty() && text.length() > 0) {
            for (int i = 0; i < text.length(); i += maxChunkSize) {
                chunks.add(text.substring(i, Math.min(text.length(), i + maxChunkSize)));
            }
        }

        return chunks;
    }

    /**
     * 在目标位置附近寻找最佳的切分点（句号、换行、空格边界，避免截断词语）
     */
    private int findSmartSplitPos(String text, int target) {
        if (text.length() <= target) return text.length();
        // 向前搜索自然断点
        for (int i = target - 1; i > target * 0.7; i--) {
            char c = text.charAt(i);
            if (c == '。' || c == '\n' || c == '；' || c == '？' || c == '！' || c == '.') {
                return i + 1;
            }
        }
        // 次选空格
        for (int i = target - 1; i > target * 0.5; i--) {
            if (text.charAt(i) == ' ' || text.charAt(i) == '\t') {
                return i + 1;
            }
        }
        return target; // 找不到自然断点，直接按长度切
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
                int totalChars = list.stream()
                        .mapToInt(c -> c.getChunkContent() != null ? c.getChunkContent().length() : 0)
                        .sum();
                Map<String, Object> map = new HashMap<>();
                map.put("docId", docId);
                map.put("fileName", list.get(0).getFileName());
                map.put("fileSizeMb", list.get(0).getFileSizeMb());
                map.put("chunkCount", list.size());
                map.put("totalChars", totalChars);
                result.add(map);
            }
        });
        return result;
    }
}