package com.jobflow.ai.provider;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.jobflow.ai.config.AiProperties;
import com.jobflow.common.error.BusinessException;
import com.jobflow.common.error.ErrorCode;
import org.springframework.stereotype.Component;

/**
 * OpenAI 兼容 Chat Completions 客户端。
 *
 * <p>endpoint 可填写基础地址（如 https://api.example.com/v1）或完整的 /chat/completions 地址。</p>
 */
@Component
public class OpenAiCompatibleProvider implements AiProvider {

    private static final int MAX_ATTEMPTS = 2;

    private final ObjectMapper objectMapper;
    private final AiProperties properties;
    private final HttpClient httpClient;

    public OpenAiCompatibleProvider(ObjectMapper objectMapper, AiProperties properties) {
        this.objectMapper = objectMapper;
        this.properties = properties;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(properties.getConnectTimeoutSeconds()))
                .build();
    }

    @Override
    public String complete(AiConfigSnapshot config, AiPrompt prompt) {
        String url = chatCompletionsUrl(config.endpoint());
        String body = requestBody(config.model(), prompt);

        RuntimeException lastError = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                return send(url, config.apiKey(), body);
            }
            catch (RetryableProviderException ex) {
                lastError = ex;
                if (attempt < MAX_ATTEMPTS) {
                    sleepQuietly();
                }
            }
        }
        throw lastError == null
                ? new BusinessException(ErrorCode.AI_PROVIDER_ERROR)
                : lastError;
    }

    private String send(String url, String apiKey, String body) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(properties.getRequestTimeoutSeconds()))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + apiKey)
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();
        try {
            HttpResponse<String> response = httpClient.send(request,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            int status = response.statusCode();
            if (status >= 200 && status < 300) {
                return extractContent(response.body());
            }
            if (status == 401 || status == 403) {
                throw new BusinessException(ErrorCode.AI_PROVIDER_ERROR, "AI 鉴权失败");
            }
            if (status == 402) {
                throw new BusinessException(ErrorCode.AI_PROVIDER_ERROR, "AI 账户余额不足");
            }
            if (status == 400 || status == 422) {
                throw new BusinessException(ErrorCode.AI_PROVIDER_ERROR, "AI 请求参数不正确");
            }
            if (status == 429) {
                throw new BusinessException(ErrorCode.AI_PROVIDER_ERROR, "AI 请求过于频繁");
            }
            if (status >= 500) {
                throw new RetryableProviderException(ErrorCode.AI_PROVIDER_ERROR,
                        "AI 服务暂时不可用（HTTP " + status + "）");
            }
            throw new BusinessException(ErrorCode.AI_PROVIDER_ERROR,
                    "AI 服务返回错误（HTTP " + status + "）");
        }
        catch (HttpTimeoutException ex) {
            throw new RetryableProviderException(ErrorCode.AI_PROVIDER_TIMEOUT, "AI 调用超时");
        }
        catch (IOException ex) {
            throw new RetryableProviderException(ErrorCode.AI_PROVIDER_ERROR, "无法连接 AI 服务");
        }
        catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new BusinessException(ErrorCode.AI_PROVIDER_TIMEOUT, "AI 调用被中断");
        }
    }

    private String extractContent(String responseBody) {
        try {
            JsonNode root = objectMapper.readTree(responseBody);
            JsonNode content = root.path("choices").path(0).path("message").path("content");
            if (!content.isTextual() || content.asText().isBlank()) {
                throw new BusinessException(ErrorCode.AI_PROVIDER_ERROR, "AI 返回内容为空");
            }
            return content.asText().trim();
        }
        catch (IOException ex) {
            throw new BusinessException(ErrorCode.AI_PROVIDER_ERROR, "AI 响应格式不正确");
        }
    }

    private String requestBody(String model, AiPrompt prompt) {
        ObjectNode root = objectMapper.createObjectNode();
        root.put("model", model);
        root.put("stream", false);
        ArrayNode messages = root.putArray("messages");
        messages.addObject().put("role", "system").put("content", prompt.systemPrompt());
        messages.addObject().put("role", "user").put("content", prompt.userPrompt());
        try {
            return objectMapper.writeValueAsString(root);
        }
        catch (IOException ex) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "无法构造 AI 请求");
        }
    }

    private String chatCompletionsUrl(String endpoint) {
        String base = endpoint == null ? "" : endpoint.trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        if (base.endsWith("/chat/completions")) {
            return base;
        }
        return base + "/chat/completions";
    }

    private void sleepQuietly() {
        try {
            Thread.sleep(300);
        }
        catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    private static class RetryableProviderException extends BusinessException {

        RetryableProviderException(ErrorCode errorCode, String message) {
            super(errorCode, message);
        }
    }
}
