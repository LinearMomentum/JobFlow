package com.jobflow.ai.application;

import java.time.Clock;
import java.time.Instant;

import com.jobflow.ai.domain.AiConfig;
import com.jobflow.ai.infrastructure.AiConfigJpaRepository;
import com.jobflow.ai.provider.AiConfigSnapshot;
import com.jobflow.ai.provider.AiPrompt;
import com.jobflow.ai.provider.AiProvider;
import com.jobflow.ai.security.ApiKeyCipher;
import com.jobflow.common.error.BusinessException;
import com.jobflow.common.error.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AiConfigService {

    private final AiConfigJpaRepository configRepository;
    private final ApiKeyCipher apiKeyCipher;
    private final AiProvider aiProvider;
    private final Clock clock;

    public AiConfigService(AiConfigJpaRepository configRepository, ApiKeyCipher apiKeyCipher,
            AiProvider aiProvider, Clock clock) {
        this.configRepository = configRepository;
        this.apiKeyCipher = apiKeyCipher;
        this.aiProvider = aiProvider;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public AiConfigResponseData getConfig() {
        AiConfig config = configRepository.findByConfigKey(AiConfig.DEFAULT_KEY).orElse(null);
        return toData(config);
    }

    @Transactional(readOnly = true)
    public boolean isConfigured() {
        return configRepository.findByConfigKey(AiConfig.DEFAULT_KEY)
                .map(AiConfig::isConfigured)
                .orElse(false);
    }

    @Transactional(readOnly = true)
    public AiConfigSnapshot requireSnapshot() {
        AiConfig config = configRepository.findByConfigKey(AiConfig.DEFAULT_KEY)
                .orElseThrow(() -> new BusinessException(ErrorCode.AI_NOT_CONFIGURED));
        if (!config.isConfigured()) {
            throw new BusinessException(ErrorCode.AI_NOT_CONFIGURED);
        }
        return new AiConfigSnapshot(config.getEndpoint(),
                apiKeyCipher.decrypt(config.getApiKeyEncrypted()), config.getModel());
    }

    @Transactional
    public AiConfigResponseData update(AiConfigUpdateCommand command) {
        boolean clearApiKey = Boolean.TRUE.equals(command.clearApiKey());
        boolean hasNewKey = command.apiKey() != null && !command.apiKey().isBlank();
        if (clearApiKey && hasNewKey) {
            throw new BusinessException(ErrorCode.AI_CONFIG_INVALID,
                    "apiKey 与 clearApiKey 不能同时提交");
        }

        AiConfig config = configRepository.findByConfigKey(AiConfig.DEFAULT_KEY)
                .orElseGet(AiConfig::createDefault);

        if (command.endpoint() != null) {
            config.setEndpoint(trimToNull(command.endpoint()));
        }
        if (command.model() != null) {
            config.setModel(trimToNull(command.model()));
        }
        if (hasNewKey) {
            config.setApiKeyEncrypted(apiKeyCipher.encrypt(command.apiKey().trim()));
        }
        if (clearApiKey) {
            config.setApiKeyEncrypted(null);
        }
        config.setEnabled(Boolean.TRUE.equals(command.enabled()));

        if (config.isEnabled()
                && (config.getEndpoint() == null || config.getModel() == null
                        || !config.hasApiKey())) {
            throw new BusinessException(ErrorCode.AI_CONFIG_INVALID,
                    "启用 AI 时必须填写 endpoint、model 和 API Key");
        }

        config.setLastTestStatus(AiConfig.TEST_NOT_TESTED);
        config.setLastTestedAt(null);
        return toData(configRepository.save(config));
    }

    @Transactional
    public ConnectionTestData testConnection() {
        AiConfig config = configRepository.findByConfigKey(AiConfig.DEFAULT_KEY)
                .orElseThrow(() -> new BusinessException(ErrorCode.AI_NOT_CONFIGURED));
        if (!config.isConfigured()) {
            throw new BusinessException(ErrorCode.AI_NOT_CONFIGURED);
        }

        AiConfigSnapshot snapshot = new AiConfigSnapshot(config.getEndpoint(),
                apiKeyCipher.decrypt(config.getApiKeyEncrypted()), config.getModel());
        Instant testedAt = Instant.now(clock);
        boolean connected;
        String errorCode = null;
        String message = "连接成功";
        try {
            String result = aiProvider.complete(snapshot,
                    new AiPrompt("You are a connection test.", "Reply with OK."));
            connected = result != null && !result.isBlank();
            if (!connected) {
                message = "AI 返回内容为空";
            }
        }
        catch (BusinessException ex) {
            connected = false;
            errorCode = ex.errorCode().name();
            message = ex.getMessage();
        }
        catch (RuntimeException ex) {
            connected = false;
            errorCode = ErrorCode.AI_PROVIDER_ERROR.name();
            message = "AI 连接失败";
        }

        config.markTested(connected, testedAt);
        configRepository.save(config);
        return new ConnectionTestData(connected, errorCode, message, testedAt);
    }

    private AiConfigResponseData toData(AiConfig config) {
        if (config == null) {
            return new AiConfigResponseData(false, null, null, false, false,
                    AiConfig.TEST_NOT_TESTED, null, null);
        }
        return new AiConfigResponseData(config.isConfigured(), config.getEndpoint(),
                config.getModel(), config.isEnabled(), config.hasApiKey(),
                config.getLastTestStatus(), config.getLastTestedAt(), config.getUpdatedAt());
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    public record AiConfigUpdateCommand(String endpoint, String apiKey, String model,
            Boolean enabled, Boolean clearApiKey) {
    }

    public record AiConfigResponseData(boolean configured, String endpoint, String model,
            boolean enabled, boolean hasApiKey, String lastTestStatus, Instant lastTestedAt,
            Instant updatedAt) {
    }

    public record ConnectionTestData(boolean connected, String errorCode, String message,
            Instant testedAt) {
    }
}
