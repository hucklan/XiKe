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
     * 读取上传的文件，自动提取文本并切片入库。userId=null 为游客上传。
     */
    @Transactional(rollbackFor = Exception.class)
    public String processAndChunkDocument(MultipartFile file, Long userId) throws Exception {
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

        byte[] rawBytes = file.getBytes();

        // 1. 提取文本：Tika 自动识别 → 失败则 PDFBox 强制解析 → 再失败才 UTF-8 兜底
        String extractedText = null;
        try {
            extractedText = tika.parseToString(new java.io.ByteArrayInputStream(rawBytes));
        } catch (Exception e) {
            log.warn("Tika 解析失败: {} ({})", fileName, e.getClass().getSimpleName());
        }

        // Tika 失败或返回空时，对 PDF 文件尝试 PDFBox 强解
        boolean isPdf = fileName != null && fileName.toLowerCase().endsWith(".pdf");
        if ((extractedText == null || extractedText.trim().isEmpty()) && isPdf) {
            try {
                var parser = new org.apache.tika.parser.pdf.PDFParser();
                var handler = new org.apache.tika.sax.BodyContentHandler(-1);
                var metadata = new org.apache.tika.metadata.Metadata();
                var context = new org.apache.tika.parser.ParseContext();
                parser.parse(new java.io.ByteArrayInputStream(rawBytes), handler, metadata, context);
                extractedText = handler.toString();
                log.info("PDFBox 强解成功: {} ({} 字符)", fileName, extractedText.length());
            } catch (Exception e2) {
                log.warn("PDFBox 也失败: {} ({})", fileName, e2.getClass().getSimpleName());
            }
        }

        // 最终兜底：纯文本 UTF-8
        if (extractedText == null || extractedText.trim().isEmpty()) {
            extractedText = new String(rawBytes, java.nio.charset.StandardCharsets.UTF_8);
        }

        // 2. 过滤 PDF 结构垃圾（Chrome Headless 生成的 PDF 尤其容易出此问题）
        extractedText = filterPdfGarbage(extractedText);

        if (extractedText.trim().isEmpty()) {
            throw new IllegalArgumentException("无法从文件中提取到有效文本。文件可能是扫描件图片，或 PDF 使用了不兼容的压缩格式。");
        }

        // 3. 清理多余空行与格式化符号
        extractedText = cleanText(extractedText);

        // 4. 按照规则切片（例如每 400 字一段）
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
            chunk.setUserId(userId);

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
     * 过滤 Tika 从 PDF 中错误提取的结构垃圾（对象定义、字体编码、二进制流等），
     * 只保留包含可读文本的行。
     */
    private String filterPdfGarbage(String text) {
        if (text == null || text.isEmpty()) return text;

        // 统计中文+英文可读字符的占比
        long readable = text.codePoints()
                .filter(c -> (c >= 0x4E00 && c <= 0x9FFF)  // CJK 汉字
                          || (c >= 'a' && c <= 'z')
                          || (c >= 'A' && c <= 'Z')
                          || (c >= '0' && c <= '9')).count();

        // 如果可读字符占比 >5%，说明 Tika 解析正常，不需要过滤
        if (text.length() > 0 && (double) readable / text.length() > 0.05) {
            return text;
        }

        log.info("检测到 PDF 结构垃圾（可读字符仅 {}/{}），执行过滤", readable, text.length());

        StringBuilder result = new StringBuilder();
        for (String line : text.split("\n")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) continue;

            // 跳过 PDF 结构行
            if (trimmed.startsWith("%PDF")) continue;
            if (trimmed.matches(".*\\d+ \\d+ obj.*")) continue;   // "1 0 obj"
            if (trimmed.equals("endobj")) continue;
            if (trimmed.equals("stream")) continue;
            if (trimmed.equals("endstream")) continue;
            if (trimmed.startsWith("/Type") || trimmed.startsWith("/Filter")
                || trimmed.startsWith("/Subtype") || trimmed.startsWith("/Font")
                || trimmed.startsWith("/Encoding") || trimmed.startsWith("/CID")
                || trimmed.startsWith("/BaseFont") || trimmed.startsWith("/FontName")
                || trimmed.startsWith("/ToUnicode") || trimmed.startsWith("/Descendant")
                || trimmed.startsWith("/DW ") || trimmed.startsWith("/W ")
                || trimmed.startsWith("/CapHeight") || trimmed.startsWith("/ItalicAngle")
                || trimmed.startsWith("/StemV") || trimmed.startsWith("/Flags")
                || trimmed.startsWith("/XHeight") || trimmed.startsWith("/Ascent")
                || trimmed.startsWith("/Descent") || trimmed.startsWith("/Leading")
                || trimmed.startsWith("/MaxWidth") || trimmed.startsWith("/AvgWidth")
                || trimmed.startsWith("/FontBBox") || trimmed.startsWith("/FontMatrix")
                || trimmed.startsWith("/FontFile") || trimmed.startsWith("/CharSet")
                || trimmed.startsWith("/CIDToGID") || trimmed.startsWith("/CIDSystemInfo")
                || trimmed.startsWith("/Resources") || trimmed.startsWith("/Contents")
                || trimmed.startsWith("/StructParents") || trimmed.startsWith("/Parent")
                || trimmed.startsWith("/MediaBox") || trimmed.startsWith("/CropBox")
                || trimmed.startsWith("/Rotate") || trimmed.startsWith("/Annots")
                || trimmed.startsWith("/ProcSet") || trimmed.startsWith("/ExtGState")
                || trimmed.startsWith("/XObject") || trimmed.startsWith("/ColorSpace")
                || trimmed.startsWith("/Pattern") || trimmed.startsWith("/Shading")
                || trimmed.equals("xref") || trimmed.equals("startxref")
                || trimmed.equals("trailer") || trimmed.startsWith("%%EOF"))
                continue;

            // 跳过十六进制字符串 <FEFF...>
            if (trimmed.startsWith("<") && trimmed.endsWith(">") && trimmed.length() > 20) continue;

            // 跳过纯数字行（ID 序列等）
            if (trimmed.matches("^[0-9\\s]+$")) continue;

            // 跳过特征明显的二进制垃圾：含大量不可打印字符
            long nonPrintable = trimmed.codePoints()
                    .filter(c -> c < 32 && c != '\t' && c != '\n' && c != '\r').count();
            if (trimmed.length() > 0 && (double) nonPrintable / trimmed.length() > 0.3) continue;

            // 跳过字体编码表（重复 g0/g0/g0 模式的行）
            if (trimmed.matches("^(/g\\d+\\s*)+$") || trimmed.matches("^(/g\\d+\\s*)+.*")) continue;

            // 跳过 PDF 对象引用（纯数字 R 模式）
            if (trimmed.matches("^\\d+ \\d+ R$")) continue;

            result.append(trimmed).append('\n');
        }

        String filtered = result.toString().trim();
        // 如果过滤后文本量不到原来的 30%，说明确实清除了大量垃圾
        if (filtered.length() < text.length() * 0.9) {
            double cleaned = (1.0 - (double) filtered.length() / text.length()) * 100;
            log.info("PDF 过滤: {} → {} 字符（清理 {}%）", text.length(), filtered.length(), Math.round(cleaned));
        }
        return filtered;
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
    public void deleteDocument(String docId, Long userId) {
        documentChunkMapper.deleteByDocIdAndUserId(docId, userId);
    }

    /**
     * 获取用户的文档列表（登录用户只看自己的，游客看游客的）
     */
    public List<Map<String, Object>> getDocumentList(Long userId) {
        List<DocumentChunk> chunks;
        if (userId != null) {
            chunks = documentChunkMapper.selectByUserId(userId);
        } else {
            var qw = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<DocumentChunk>();
            qw.isNull("user_id");
            chunks = documentChunkMapper.selectList(qw);
        }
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