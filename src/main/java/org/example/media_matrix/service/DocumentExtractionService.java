package org.example.media_matrix.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.extern.slf4j.Slf4j;
import okhttp3.*;
import org.example.media_matrix.entity.DocumentChunk;
import org.example.media_matrix.entity.TokenUsageLog;
import org.example.media_matrix.mapper.DocumentChunkMapper;
import org.example.media_matrix.mapper.TokenUsageLogMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

@Service
@Slf4j

public class DocumentExtractionService {
    @org.springframework.beans.factory.annotation.Value("${llm.api-key}")
    private String apiKey;

    @org.springframework.beans.factory.annotation.Value("${llm.base-url}")
    private String baseUrl;

    @org.springframework.beans.factory.annotation.Value("${llm.model}")
    private String model;

    // ===== 多模型兜底链：GLM → ERNIE → Qwen =====
    @org.springframework.beans.factory.annotation.Value("${llm.fallback-ernie-api-key:}")
    private String ernieApiKey;

    @org.springframework.beans.factory.annotation.Value("${llm.fallback-ernie-base-url:}")
    private String ernieBaseUrl;

    @org.springframework.beans.factory.annotation.Value("${llm.fallback-ernie-model:}")
    private String ernieModel;

    @org.springframework.beans.factory.annotation.Value("${llm.fallback-qwen-api-key:}")
    private String qwenApiKey;

    @org.springframework.beans.factory.annotation.Value("${llm.fallback-qwen-base-url:}")
    private String qwenBaseUrl;

    @org.springframework.beans.factory.annotation.Value("${llm.fallback-qwen-model:}")
    private String qwenModel;

    @Autowired
    private DocumentChunkMapper documentChunkMapper;

    @Autowired
    private TokenUsageLogMapper tokenUsageLogMapper;

    @Autowired
    private ObjectMapper objectMapper;

    // 维持原有配置良好的 HTTP 客户端超时与并发池
    private final OkHttpClient httpClient = new OkHttpClient.Builder()
            .connectTimeout(60, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .build();

    /** 单次 LLM 调用允许的最大输入字符数，超出则拒绝（保护 API 成本） */
    private static final int MAX_INPUT_CHARS = 30_000;

    /** 文档级并行提取线程池（限制同时最多 3 个 LLM 调用） */
    private final ExecutorService docExtractionExecutor = Executors.newFixedThreadPool(3);

    // ==================== 全局文档聚合提取 ====================

    /**
     * 根据 docId 进行全局聚合提取：合并所有切片文本 → 单次 LLM 调用 → 返回按主体对象分组的列表。
     * 通常一份简历/合同返回 1 行，含多个主体对象的文档返回 N 行。
     */
    public List<Map<String, Object>> extractDataByDocId(String docId, List<String> targetFields) {
        // 1. 查出该文档所有切片，按 page_num 排序
        QueryWrapper<DocumentChunk> queryWrapper = new QueryWrapper<>();
        queryWrapper.eq("doc_id", docId).orderByAsc("page_num");
        List<DocumentChunk> chunks = documentChunkMapper.selectList(queryWrapper);

        if (chunks.isEmpty()) {
            log.warn("docId={} 未找到任何切片", docId);
            return Collections.emptyList();
        }

        String fileName = chunks.get(0).getFileName();

        // 2. 合并所有切片为一份完整文档文本
        String fullText = mergeChunksToFullText(chunks);
        if (fullText.isBlank()) {
            log.warn("docId={} 所有切片内容为空", docId);
            return Collections.emptyList();
        }

        // 3. 调用 LLM 进行全局结构化提取
        String jsonContent = callLlmForGlobalExtraction(targetFields, fullText, fileName);

        // 4. 解析 {"results": [...]} 并附加元数据
        return parseGlobalResults(jsonContent, fileName, docId);
    }

    // ==================== 内部方法 ====================

    /**
     * 将所有切片按顺序拼接为完整文本（切片间空行分隔），超长则拒绝。
     */
    private String mergeChunksToFullText(List<DocumentChunk> chunks) {
        StringBuilder sb = new StringBuilder();
        for (DocumentChunk chunk : chunks) {
            if (chunk.getChunkContent() != null && !chunk.getChunkContent().isBlank()) {
                sb.append(chunk.getChunkContent()).append("\n\n");
            }
        }
        String fullText = sb.toString().trim();
        if (fullText.length() > MAX_INPUT_CHARS) {
            throw new IllegalArgumentException(
                String.format("文档文本过长（%d 字），当前单次提取上限为 %d 字。请减少文档或分次提取。",
                    fullText.length(), MAX_INPUT_CHARS));
        }
        return fullText;
    }

    /**
     * 构造全局提取 Prompt 并调用 LLM，返回原始 JSON 字符串。
     * 策略：GLM-4.7-Flash（免费）→ 百度 ERNIE-Speed（免费）→ 阿里 Qwen-Turbo（¥0.02/次）
     */
    private String callLlmForGlobalExtraction(List<String> targetFields, String fullText, String fileName) {
        // 主力模型：GLM-4.7-Flash，失败重试一次
        try {
            return callLlm(targetFields, fullText, fileName, model, baseUrl, apiKey);
        } catch (Exception e) {
            log.warn("主力模型 {} 调用失败: {}，重试一次", model, e.getMessage());
            try {
                return callLlm(targetFields, fullText, fileName, model, baseUrl, apiKey);
            } catch (Exception e2) {
                log.warn("主力模型 {} 重试仍失败，尝试兜底模型链", model);
                // 遍历兜底模型链
                for (FallbackModel fb : buildFallbackChain()) {
                    try {
                        log.info("尝试兜底模型: {}", fb.model);
                        return callLlm(targetFields, fullText, fileName, fb.model, fb.baseUrl, fb.apiKey);
                    } catch (Exception ef) {
                        log.warn("兜底模型 {} 调用失败: {}", fb.model, ef.getMessage());
                    }
                }
                throw new RuntimeException("所有模型均不可用，请稍后重试。主力=" + model + " 错误: " + e2.getMessage());
            }
        }
    }

    /** 构建可用兜底模型列表 */
    private List<FallbackModel> buildFallbackChain() {
        List<FallbackModel> chain = new ArrayList<>();
        if (ernieApiKey != null && !ernieApiKey.isBlank() && ernieBaseUrl != null && !ernieBaseUrl.isBlank())
            chain.add(new FallbackModel(ernieModel, ernieBaseUrl, ernieApiKey));
        if (qwenApiKey != null && !qwenApiKey.isBlank() && qwenBaseUrl != null && !qwenBaseUrl.isBlank())
            chain.add(new FallbackModel(qwenModel, qwenBaseUrl, qwenApiKey));
        return chain;
    }

    private static class FallbackModel {
        final String model, baseUrl, apiKey;
        FallbackModel(String m, String b, String k) { this.model = m; this.baseUrl = b; this.apiKey = k; }
    }

    /** 实际调用指定 LLM API，失败或 JSON 解析异常均抛出 */
    private String callLlm(List<String> targetFields, String fullText, String fileName,
                           String modelName, String llmBaseUrl, String llmApiKey) throws IOException {
        // 全局提取 System Prompt
        String systemPrompt = String.format(
                "你是一个专业的数据结构化提取引擎。请阅读以下完整文档，识别文档中所有独立的主体对象" +
                "（如人员、公司、合同方、产品等），对每个主体对象分别提取以下字段：%s。\n\n" +
                "重要规则：\n" +
                "1. 必须且只能返回合法 JSON 对象，格式为 {\"results\": [{\"字段名\": \"内容\", ...}, ...]}\n" +
                "2. 如果文档中只包含一个主体对象，results 数组中只有一个元素\n" +
                "3. 如果某字段未找到，值填 null\n" +
                "4. 跨段落、跨页面的同一主体对象应合并为一条记录，不要重复\n" +
                "5. 严禁返回任何 Markdown 代码块标记或解释性文字",
                String.join("、", targetFields));

        String userPrompt = "【文档名称】: " + fileName + "\n【文档全文】:\n" + fullText;

        // 构造请求
        ObjectNode requestJson = objectMapper.createObjectNode();
        requestJson.put("model", modelName);
        requestJson.putObject("response_format").put("type", "json_object");
        requestJson.put("max_tokens", 4096); // GLM-4 需要指定，防止输出被截断

        var messages = requestJson.putArray("messages");
        messages.addObject().put("role", "system").put("content", systemPrompt);
        messages.addObject().put("role", "user").put("content", userPrompt);

        String llmUrl = llmBaseUrl.contains("bigmodel.cn")
                ? llmBaseUrl + "/chat/completions"       // GLM API 不用 /v1 前缀
                : llmBaseUrl + "/v1/chat/completions";   // OpenAI 兼容 API

        Request request = new Request.Builder()
                .url(llmUrl)
                .post(RequestBody.create(requestJson.toString(), MediaType.get("application/json; charset=utf-8")))
                .header("Authorization", "Bearer " + llmApiKey)
                .build();

        long startTime = System.currentTimeMillis();
        int promptTokens = 0;
        int completionTokens = 0;
        String jsonContent = "{}";

        try (Response response = httpClient.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                String errBody = response.body() != null ? response.body().string() : "";
                log.error("LLM API 返回非 200: code={}, body={}", response.code(), errBody);
                throw new RuntimeException("调用大模型 API 失败, HTTP 状态码: " + response.code());
            }

            String respBody = response.body().string();
            JsonNode rootNode = objectMapper.readTree(respBody);

            jsonContent = rootNode.path("choices").get(0).path("message").path("content").asText();

            JsonNode usageNode = rootNode.path("usage");
            promptTokens = usageNode.path("prompt_tokens").asInt(0);
            completionTokens = usageNode.path("completion_tokens").asInt(0);

        } catch (IOException e) {
            log.error("调用大模型抽取数据时异常", e);
            throw new RuntimeException("数据抽取失败: " + e.getMessage());
        }

        // Token 审计日志落库
        long responseTimeMs = System.currentTimeMillis() - startTime;
        int currentTotalTokens = promptTokens + completionTokens;
        logTokenUsage(promptTokens, completionTokens, currentTotalTokens, responseTimeMs);

        return jsonContent;
    }

    /**
     * 解析 LLM 返回的 {"results": [...]} JSON，为每条记录附加元数据。
     */
    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> parseGlobalResults(String jsonContent, String fileName, String docId) {
        List<Map<String, Object>> resultList = new ArrayList<>();
        try {
            JsonNode root = objectMapper.readTree(jsonContent);
            JsonNode resultsNode = root.path("results");

            if (resultsNode.isArray()) {
                for (JsonNode item : resultsNode) {
                    Map<String, Object> map = objectMapper.convertValue(item, Map.class);
                    map.put("_fileName", fileName);
                    map.put("_docId", docId);
                    resultList.add(map);
                }
                log.info("全局提取完成: docId={}, 识别到 {} 个主体对象", docId, resultList.size());
            } else {
                // 兼容 LLM 返回单对象而非数组的情况
                log.warn("LLM 未返回 results 数组，尝试作为单对象解析: {}", jsonContent);
                Map<String, Object> map = objectMapper.readValue(jsonContent, Map.class);
                map.put("_fileName", fileName);
                map.put("_docId", docId);
                resultList.add(map);
            }
        } catch (Exception e) {
            log.error("解析大模型全局提取 JSON 失败: {}", jsonContent, e);
            Map<String, Object> errMap = new LinkedHashMap<>();
            errMap.put("_fileName", fileName);
            errMap.put("_docId", docId);
            errMap.put("_error", "JSON 解析失败: " + e.getMessage());
            resultList.add(errMap);
        }
        return resultList;
    }

    /**
     * 多文档批量提取：对每个 docId 并行调用单文档全局提取，汇总所有结果。
     * 单文档失败不影响其他文档，失败文档返回占位错误行。
     */
    public List<Map<String, Object>> extractDataByDocIds(List<String> docIds, List<String> targetFields) {
        if (docIds == null || docIds.isEmpty()) {
            return Collections.emptyList();
        }

        List<CompletableFuture<List<Map<String, Object>>>> futures = docIds.stream()
                .map(docId -> CompletableFuture.supplyAsync(() -> {
                    try {
                        return extractDataByDocId(docId, targetFields);
                    } catch (Exception e) {
                        log.error("文档 {} 提取失败: {}", docId, e.getMessage());
                        // 返回占位错误行
                        Map<String, Object> errRow = new LinkedHashMap<>();
                        errRow.put("_docId", docId);
                        errRow.put("_fileName", "提取失败");
                        errRow.put("_error", e.getMessage());
                        return Collections.singletonList(errRow);
                    }
                }, docExtractionExecutor))
                .toList();

        // 等待全部完成，按原始顺序汇总
        List<Map<String, Object>> allResults = new ArrayList<>();
        for (int i = 0; i < futures.size(); i++) {
            try {
                List<Map<String, Object>> docResults = futures.get(i).get();
                if (docResults != null) {
                    allResults.addAll(docResults);
                }
            } catch (Exception e) {
                log.error("等待文档 {} 提取结果时异常", docIds.get(i), e);
            }
        }

        log.info("多文档批量提取完成: {} 个文档 → {} 条结果", docIds.size(), allResults.size());
        return allResults;
    }

    /**
     * Token 用量落库（复用原有审计逻辑）。
     */
    private void logTokenUsage(int promptTokens, int completionTokens, int totalTokens, long responseTimeMs) {
        Long userId = 1L; // 生产环境从 SecurityContext 获取
        Integer historyTotal = tokenUsageLogMapper.selectSumTotalTokensByUserId(userId);
        int accumulatedTokens = (historyTotal == null ? 0 : historyTotal) + totalTokens;

        TokenUsageLog usageLog = new TokenUsageLog();
        usageLog.setUserId(userId);
        usageLog.setModelName(model);
        usageLog.setPromptTokens(promptTokens);
        usageLog.setCompletionTokens(completionTokens);
        usageLog.setTotalTokens(totalTokens);
        usageLog.setAccumulatedTokens(accumulatedTokens);
        usageLog.setResponseTimeMs(responseTimeMs);
        usageLog.setCreateTime(new Date());
        tokenUsageLogMapper.insert(usageLog);
    }
}