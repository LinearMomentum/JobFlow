package com.jobflow.ai.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

@Entity
@Table(name = "ai_config")
@EntityListeners(AuditingEntityListener.class)
public class AiConfig {

    public static final String DEFAULT_KEY = "default";
    public static final String TEST_NOT_TESTED = "not_tested";
    public static final String TEST_SUCCESS = "success";
    public static final String TEST_FAILED = "failed";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "config_key", nullable = false, length = 32)
    private String configKey;

    @Column(name = "endpoint", length = 500)
    private String endpoint;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "api_key_encrypted")
    private String apiKeyEncrypted;

    @Column(name = "model", length = 100)
    private String model;

    @Column(name = "enabled", nullable = false)
    private boolean enabled;

    @Column(name = "last_test_status", nullable = false, length = 16)
    private String lastTestStatus;

    @Column(name = "last_tested_at")
    private Instant lastTestedAt;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AiConfig() {
    }

    public static AiConfig createDefault() {
        AiConfig config = new AiConfig();
        config.configKey = DEFAULT_KEY;
        config.enabled = false;
        config.lastTestStatus = TEST_NOT_TESTED;
        return config;
    }

    public boolean hasApiKey() {
        return apiKeyEncrypted != null && !apiKeyEncrypted.isBlank();
    }

    public boolean isConfigured() {
        return enabled
                && endpoint != null && !endpoint.isBlank()
                && model != null && !model.isBlank()
                && hasApiKey();
    }

    public void markTested(boolean success, Instant now) {
        this.lastTestStatus = success ? TEST_SUCCESS : TEST_FAILED;
        this.lastTestedAt = now;
    }

    public Long getId() {
        return id;
    }

    public String getConfigKey() {
        return configKey;
    }

    public String getEndpoint() {
        return endpoint;
    }

    public void setEndpoint(String endpoint) {
        this.endpoint = endpoint;
    }

    public String getApiKeyEncrypted() {
        return apiKeyEncrypted;
    }

    public void setApiKeyEncrypted(String apiKeyEncrypted) {
        this.apiKeyEncrypted = apiKeyEncrypted;
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getLastTestStatus() {
        return lastTestStatus;
    }

    public void setLastTestStatus(String lastTestStatus) {
        this.lastTestStatus = lastTestStatus;
    }

    public Instant getLastTestedAt() {
        return lastTestedAt;
    }

    public void setLastTestedAt(Instant lastTestedAt) {
        this.lastTestedAt = lastTestedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
