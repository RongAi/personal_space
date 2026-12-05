package com.personalspace.llm.channel;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.personalspace.llm.audit.Actor;
import com.personalspace.llm.audit.AuditService;
import com.personalspace.llm.config.LlmProperties;
import com.personalspace.llm.crypto.SecretCipher;
import com.personalspace.llm.error.ApiException;
import com.personalspace.llm.error.Codes;
import com.personalspace.llm.provider.PresetModel;
import com.personalspace.llm.provider.ProviderDescriptor;
import com.personalspace.llm.provider.ProviderRegistry;
import com.personalspace.llm.usage.RequestLogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * 渠道管理：校验、加密落库、模型目录、启停默认与连通性测试。
 */
@Service
public class ChannelService {

    private static final Logger log = LoggerFactory.getLogger(ChannelService.class);
    private static final Pattern MODEL_PATTERN = Pattern.compile("^[A-Za-z0-9._:/-]{1,128}$");
    private static final Set<String> EXTRA_KEYS = Set.of("headers", "organization", "apiVersion");
    private static final int MIN_TIMEOUT_MS = 1000;
    private static final int MAX_TIMEOUT_MS = 300000;
    private static final int DEFAULT_TIMEOUT_MS = 60000;
    private static final int DEFAULT_MAX_RETRIES = 1;
    private static final long TEST_INTERVAL_MS = 5000;

    private final ChannelRepository repository;
    private final ProviderRegistry registry;
    private final SecretCipher secretCipher;
    private final ConnectivityService connectivity;
    private final AuditService audit;
    private final RequestLogRepository requestLogs;
    private final LlmProperties properties;
    private final ObjectMapper mapper;
    private final Map<Long, Long> lastTestAt = new ConcurrentHashMap<>();

    public ChannelService(ChannelRepository repository,
                          ProviderRegistry registry,
                          SecretCipher secretCipher,
                          ConnectivityService connectivity,
                          AuditService audit,
                          RequestLogRepository requestLogs,
                          LlmProperties properties,
                          ObjectMapper mapper) {
        this.repository = repository;
        this.registry = registry;
        this.secretCipher = secretCipher;
        this.connectivity = connectivity;
        this.audit = audit;
        this.requestLogs = requestLogs;
        this.properties = properties;
        this.mapper = mapper;
    }

    public List<ChannelView> list() {
        return repository.findAll().stream()
                .map(row -> view(row, repository.findModels(row.id())))
                .toList();
    }

    public ChannelView get(long id) {
        ChannelRow row = requireRow(id);
        return view(row, repository.findModels(id));
    }

    @Transactional
    public ChannelView create(ChannelInput input, Actor actor) {
        ProviderDescriptor descriptor = registry.require(input.providerCode()).descriptor();
        String name = resolveName(input.name(), descriptor.label());
        String baseUrl = BaseUrlValidator.normalizeAndValidate(
                firstNonBlank(input.baseUrl(), descriptor.defaultBaseUrl()),
                properties.getHttp().isAllowPrivateNetwork());
        String apiKey = input.apiKey() == null ? "" : input.apiKey().trim();
        validateApiKey(apiKey);
        List<String> modelCodes = normalizeModels(input.models(), descriptor);
        String defaultModel = resolveCreateDefault(input.defaultModel(), modelCodes);
        int timeout = input.timeoutMs() == null ? DEFAULT_TIMEOUT_MS : validateTimeout(input.timeoutMs());
        int retries = input.maxRetries() == null
                ? Math.min(DEFAULT_MAX_RETRIES, maxRetriesCap()) : validateRetries(input.maxRetries());
        boolean enabled = input.enabled() == null || input.enabled();
        boolean wantDefault = Boolean.TRUE.equals(input.isDefault());
        if (wantDefault && !enabled) {
            throw ApiException.badRequest(Codes.INVALID_REQUEST, "默认渠道必须处于启用状态");
        }
        Map<String, Object> extra = validateExtra(input.extra());
        String extraJson = extra.isEmpty() ? null : serialize(extra);
        String channelUid = UUID.randomUUID().toString();
        String cipherText = secretCipher.encrypt(apiKey, channelUid);
        String fingerprint = SecretCipher.fingerprint(apiKey);

        ChannelRow row = new ChannelRow(
                0L,
                channelUid,
                descriptor.code(),
                name,
                baseUrl,
                cipherText,
                SecretCipher.mask(apiKey),
                fingerprint,
                LocalDateTime.now(),
                defaultModel,
                timeout,
                retries,
                enabled,
                false,
                extraJson,
                null,
                null,
                null,
                1L,
                actor.subject(),
                actor.subject(),
                null,
                null);
        long id = repository.insert(row);
        repository.replaceModels(id, buildModels(id, modelCodes, descriptor, defaultModel));
        if (wantDefault) {
            repository.clearDefault();
            repository.resetAsDefault(id);
        }
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("providerCode", descriptor.code());
        detail.put("baseUrl", baseUrl);
        detail.put("defaultModel", defaultModel);
        detail.put("apiKeyFingerprint", fingerprint);
        audit.record("CREATE", id, actor, detail);
        return get(id);
    }

    @Transactional
    public ChannelView update(long id, ChannelInput input, Actor actor) {
        ChannelRow existing = requireRow(id);
        String providerCode = input.providerCode() == null || input.providerCode().isBlank()
                ? existing.providerCode() : input.providerCode().trim();
        ProviderDescriptor descriptor = registry.require(providerCode).descriptor();
        boolean providerChanged = !descriptor.code().equals(existing.providerCode());

        String name = input.name() == null || input.name().isBlank()
                ? existing.name() : input.name().trim();
        if (!name.equals(existing.name())) {
            if (name.length() > 64) {
                throw ApiException.badRequest(Codes.INVALID_REQUEST, "渠道名称长度必须在 1 到 64 字符之间");
            }
            if (repository.findByName(name).isPresent()) {
                throw ApiException.conflict(Codes.CHANNEL_NAME_DUPLICATED, "渠道名称已存在");
            }
        }

        String baseUrl;
        if (input.baseUrl() != null && !input.baseUrl().isBlank()) {
            baseUrl = BaseUrlValidator.normalizeAndValidate(input.baseUrl(),
                    properties.getHttp().isAllowPrivateNetwork());
        } else if (providerChanged) {
            baseUrl = BaseUrlValidator.normalizeAndValidate(descriptor.defaultBaseUrl(),
                    properties.getHttp().isAllowPrivateNetwork());
        } else {
            baseUrl = existing.baseUrl();
        }

        String apiKey = input.apiKey() == null ? "" : input.apiKey().trim();
        boolean keyRotated = !apiKey.isEmpty();
        if (keyRotated) {
            validateApiKey(apiKey);
        }
        String cipherText = existing.apiKeyCipher();
        String hint = existing.apiKeyHint();
        String fingerprint = existing.apiKeyFingerprint();
        LocalDateTime keyUpdatedAt = existing.apiKeyUpdatedAt();
        if (keyRotated) {
            cipherText = secretCipher.encrypt(apiKey, existing.channelUid());
            hint = SecretCipher.mask(apiKey);
            fingerprint = SecretCipher.fingerprint(apiKey);
            keyUpdatedAt = LocalDateTime.now();
        }

        List<String> modelCodes;
        if (input.models() == null || input.models().isEmpty()) {
            if (providerChanged) {
                modelCodes = normalizeModels(null, descriptor);
            } else {
                modelCodes = repository.findModels(id).stream().map(ChannelModel::code).toList();
                if (modelCodes.isEmpty()) {
                    modelCodes = normalizeModels(null, descriptor);
                }
            }
        } else {
            modelCodes = normalizeModels(input.models(), descriptor);
        }
        String defaultModel = resolveUpdateDefault(input.defaultModel(), modelCodes, existing.defaultModel());

        int timeout = input.timeoutMs() == null ? existing.timeoutMs() : validateTimeout(input.timeoutMs());
        int retries = input.maxRetries() == null ? existing.maxRetries() : validateRetries(input.maxRetries());
        boolean enabled = input.enabled() == null ? existing.enabled() : input.enabled();
        boolean isDefault = input.isDefault() == null ? existing.isDefault() : input.isDefault();
        if (isDefault && !enabled) {
            throw ApiException.badRequest(Codes.INVALID_REQUEST, "默认渠道必须处于启用状态");
        }

        String extraJson;
        if (input.extra() == null) {
            extraJson = existing.extraJson();
        } else {
            Map<String, Object> extra = validateExtra(input.extra());
            extraJson = extra.isEmpty() ? null : serialize(extra);
        }

        boolean configChanged = keyRotated || providerChanged || !baseUrl.equals(existing.baseUrl());
        Boolean lastOk = configChanged ? null : existing.lastTestOk();
        Integer lastLatency = configChanged ? null : existing.lastTestLatencyMs();
        LocalDateTime lastAt = configChanged ? null : existing.lastTestAt();

        ChannelRow updated = new ChannelRow(
                existing.id(),
                existing.channelUid(),
                descriptor.code(),
                name,
                baseUrl,
                cipherText,
                hint,
                fingerprint,
                keyUpdatedAt,
                defaultModel,
                timeout,
                retries,
                enabled,
                isDefault,
                extraJson,
                lastOk,
                lastLatency,
                lastAt,
                existing.version(),
                existing.createdBy(),
                actor.subject(),
                existing.createdAt(),
                existing.updatedAt());
        if (isDefault) {
            repository.clearDefault();
        }
        repository.update(updated);
        repository.replaceModels(id, buildModels(id, modelCodes, descriptor, defaultModel));

        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("providerCode", descriptor.code());
        detail.put("baseUrl", baseUrl);
        detail.put("defaultModel", defaultModel);
        detail.put("keyRotated", keyRotated);
        if (keyRotated) {
            detail.put("apiKeyFingerprint", fingerprint);
        }
        audit.record("UPDATE", id, actor, detail);
        return get(id);
    }

    @Transactional
    public void delete(long id, Actor actor) {
        ChannelRow row = requireRow(id);
        long logs = requestLogs.countByChannel(id);
        if (logs > 0) {
            repository.disable(id, actor.subject());
            Map<String, Object> detail = new LinkedHashMap<>();
            detail.put("reason", "存在历史调用记录，已停用保留");
            detail.put("requestLogs", logs);
            audit.record("DISABLE", id, actor, detail);
            return;
        }
        repository.replaceModels(id, List.of());
        repository.delete(id);
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("name", row.name());
        detail.put("providerCode", row.providerCode());
        audit.record("DELETE", id, actor, detail);
    }

    public TestResult test(long id, Actor actor) {
        ChannelRow row = requireRow(id);
        long now = System.currentTimeMillis();
        Long previous = lastTestAt.put(id, now);
        if (previous != null && now - previous < TEST_INTERVAL_MS) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, Codes.RATE_LIMITED, "测试过于频繁，请 5 秒后重试");
        }
        String apiKey = decryptKey(row);
        TestResult result = connectivity.test(row, apiKey);
        repository.updateLastTest(id, result.ok(), result.latencyMs());
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("ok", result.ok());
        detail.put("latencyMs", result.latencyMs());
        detail.put("upstreamStatus", result.upstreamStatus());
        detail.put("code", result.code());
        audit.record("TEST", id, actor, detail);
        return result;
    }

    @Transactional
    public List<ChannelView.ModelView> models(long id, boolean refresh, Actor actor) {
        ChannelRow row = requireRow(id);
        if (refresh) {
            ProviderDescriptor descriptor = registry.require(row.providerCode()).descriptor();
            String apiKey = decryptKey(row);
            List<String> codes = connectivity.fetchModels(row, apiKey);
            if (codes.isEmpty()) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, Codes.UPSTREAM_BAD_RESPONSE, "上游未返回可用模型");
            }
            Map<String, ChannelModel> existing = new LinkedHashMap<>();
            for (ChannelModel model : repository.findModels(id)) {
                existing.put(model.code(), model);
            }
            String defaultModel = codes.contains(row.defaultModel()) ? row.defaultModel() : codes.get(0);
            List<ChannelModel> models = new ArrayList<>();
            for (int index = 0; index < codes.size(); index++) {
                String code = codes.get(index);
                ChannelModel old = existing.get(code);
                PresetModel preset = registry.findPresetModel(descriptor, code).orElse(null);
                String label = old != null ? old.label() : preset != null ? preset.label() : code;
                List<String> capabilities = old != null ? old.capabilities()
                        : preset != null ? preset.capabilities() : descriptor.capabilities();
                boolean enabled = old == null || old.enabled();
                models.add(new ChannelModel(0, id, code, label, capabilities, enabled,
                        code.equals(defaultModel), index));
            }
            repository.replaceModels(id, models);
            if (!defaultModel.equals(row.defaultModel())) {
                repository.update(withDefaultModel(row, defaultModel));
            }
            Map<String, Object> detail = new LinkedHashMap<>();
            detail.put("count", codes.size());
            detail.put("defaultModel", defaultModel);
            audit.record("MODELS_REFRESH", id, actor, detail);
            row = requireRow(id);
        }
        return repository.findModels(id).stream()
                .map(model -> new ChannelView.ModelView(model.code(), model.label(),
                        model.capabilities(), model.enabled()))
                .toList();
    }

    public List<ModelCatalogItem> catalog() {
        List<ModelCatalogItem> items = new ArrayList<>();
        for (ChannelRow row : repository.findAll()) {
            if (!row.enabled()) {
                continue;
            }
            String providerLabel = registry.find(row.providerCode())
                    .map(provider -> provider.descriptor().label())
                    .orElse(row.providerCode());
            for (ChannelModel model : repository.findModels(row.id())) {
                if (!model.enabled()) {
                    continue;
                }
                items.add(new ModelCatalogItem(row.id(), row.name(), row.providerCode(), providerLabel,
                        model.code(), model.label(), model.capabilities(),
                        model.code().equals(row.defaultModel())));
            }
        }
        return items;
    }

    /**
     * 对话入口的渠道选择：显式 id > 默认渠道 > 首个启用渠道。
     */
    public ChannelRow resolveChannel(Long channelId) {
        ChannelRow row;
        if (channelId != null) {
            row = repository.findById(channelId)
                    .orElseThrow(() -> ApiException.notFound(Codes.CHANNEL_NOT_FOUND, "渠道不存在"));
        } else {
            row = repository.findDefault()
                    .or(() -> repository.findFirstEnabled())
                    .orElseThrow(() -> ApiException.conflict(Codes.NO_AVAILABLE_CHANNEL, "未配置可用的大模型渠道"));
        }
        if (!row.enabled()) {
            throw ApiException.conflict(Codes.CHANNEL_DISABLED, "渠道已停用");
        }
        return row;
    }

    /**
     * 模型白名单校验：未指定时取渠道默认模型，否则必须命中已启用模型。
     */
    public String resolveModel(ChannelRow channel, String requested) {
        List<ChannelModel> models = repository.findModels(channel.id());
        if (requested == null || requested.isBlank()) {
            String configured = channel.defaultModel();
            boolean enabled = models.stream().anyMatch(model -> model.enabled() && model.code().equals(configured));
            if (enabled) {
                return configured;
            }
            return models.stream()
                    .filter(ChannelModel::enabled)
                    .map(ChannelModel::code)
                    .findFirst()
                    .orElseThrow(() -> ApiException.conflict(Codes.CHANNEL_DISABLED, "渠道未启用任何模型"));
        }
        String model = requested.trim();
        boolean allowed = models.stream().anyMatch(item -> item.enabled() && item.code().equals(model));
        if (!allowed) {
            throw ApiException.badRequest(Codes.MODEL_NOT_ALLOWED, "模型未在渠道模型目录中启用: " + model);
        }
        return model;
    }

    public ProviderDescriptor descriptorOf(ChannelRow channel) {
        return registry.require(channel.providerCode()).descriptor();
    }

    public String decryptKey(ChannelRow channel) {
        try {
            return secretCipher.decrypt(channel.apiKeyCipher(), channel.channelUid());
        } catch (IllegalStateException ex) {
            log.error("渠道密钥解密失败 channelId={}", channel.id(), ex);
            throw ApiException.internal(Codes.KEY_DECRYPT_FAILED, "渠道密钥无法解密，请检查主密钥版本");
        }
    }

    private ChannelRow requireRow(long id) {
        return repository.findById(id)
                .orElseThrow(() -> ApiException.notFound(Codes.CHANNEL_NOT_FOUND, "渠道不存在"));
    }

    private ChannelView view(ChannelRow row, List<ChannelModel> models) {
        String providerLabel = registry.find(row.providerCode())
                .map(provider -> provider.descriptor().label())
                .orElse(row.providerCode());
        List<ChannelView.ModelView> modelViews = models.stream()
                .map(model -> new ChannelView.ModelView(model.code(), model.label(),
                        model.capabilities(), model.enabled()))
                .toList();
        ChannelView.LastTest lastTest = row.lastTestOk() == null ? null
                : new ChannelView.LastTest(row.lastTestOk(),
                row.lastTestLatencyMs() == null ? 0 : row.lastTestLatencyMs(), row.lastTestAt());
        return new ChannelView(row.id(), row.providerCode(), providerLabel, row.name(), row.baseUrl(),
                row.apiKeyHint(), row.apiKeyUpdatedAt(), row.defaultModel(), modelViews,
                row.timeoutMs(), row.maxRetries(), row.enabled(), row.isDefault(), row.version(), lastTest);
    }

    private String resolveName(String requested, String providerLabel) {
        if (requested != null && !requested.isBlank()) {
            String name = requested.trim();
            if (name.length() > 64) {
                throw ApiException.badRequest(Codes.INVALID_REQUEST, "渠道名称长度必须在 1 到 64 字符之间");
            }
            if (repository.findByName(name).isPresent()) {
                throw ApiException.conflict(Codes.CHANNEL_NAME_DUPLICATED, "渠道名称已存在");
            }
            return name;
        }
        String base = providerLabel + " 渠道";
        String candidate = base;
        int suffix = 1;
        while (repository.findByName(candidate).isPresent()) {
            suffix++;
            candidate = base + " " + suffix;
        }
        return candidate;
    }

    private void validateApiKey(String apiKey) {
        if (apiKey.isEmpty()) {
            throw ApiException.badRequest(Codes.INVALID_REQUEST, "API Key 不能为空");
        }
        if (apiKey.length() < 8 || apiKey.length() > 512) {
            throw ApiException.badRequest(Codes.INVALID_REQUEST, "API Key 长度必须在 8 到 512 字符之间");
        }
        if (apiKey.indexOf('\n') >= 0 || apiKey.indexOf('\r') >= 0) {
            throw ApiException.badRequest(Codes.INVALID_REQUEST, "API Key 不能包含换行符");
        }
    }

    private List<String> normalizeModels(List<String> requested, ProviderDescriptor descriptor) {
        List<String> source = requested == null || requested.isEmpty()
                ? descriptor.presetModels().stream().map(PresetModel::code).toList()
                : requested;
        if (source.isEmpty()) {
            throw ApiException.badRequest(Codes.INVALID_REQUEST, "必须至少配置一个模型");
        }
        LinkedHashSet<String> unique = new LinkedHashSet<>();
        for (String raw : source) {
            String code = raw == null ? "" : raw.trim();
            if (!MODEL_PATTERN.matcher(code).matches()) {
                throw ApiException.badRequest(Codes.INVALID_REQUEST, "模型名称不合法: " + code);
            }
            unique.add(code);
        }
        if (unique.size() > 50) {
            throw ApiException.badRequest(Codes.INVALID_REQUEST, "模型数量不能超过 50 个");
        }
        return List.copyOf(unique);
    }

    private String resolveCreateDefault(String requested, List<String> modelCodes) {
        if (requested == null || requested.isBlank()) {
            return modelCodes.get(0);
        }
        String model = requested.trim();
        if (!modelCodes.contains(model)) {
            throw ApiException.badRequest(Codes.INVALID_REQUEST, "defaultModel 必须属于模型列表");
        }
        return model;
    }

    private String resolveUpdateDefault(String requested, List<String> modelCodes, String previous) {
        if (requested != null && !requested.isBlank()) {
            String model = requested.trim();
            if (!modelCodes.contains(model)) {
                throw ApiException.badRequest(Codes.INVALID_REQUEST, "defaultModel 必须属于模型列表");
            }
            return model;
        }
        if (previous != null && modelCodes.contains(previous)) {
            return previous;
        }
        return modelCodes.get(0);
    }

    private int validateTimeout(int timeoutMs) {
        if (timeoutMs < MIN_TIMEOUT_MS || timeoutMs > MAX_TIMEOUT_MS) {
            throw ApiException.badRequest(Codes.INVALID_REQUEST,
                    "timeoutMs 必须在 " + MIN_TIMEOUT_MS + " 到 " + MAX_TIMEOUT_MS + " 之间");
        }
        return timeoutMs;
    }

    private int validateRetries(int maxRetries) {
        int cap = maxRetriesCap();
        if (maxRetries < 0 || maxRetries > cap) {
            throw ApiException.badRequest(Codes.INVALID_REQUEST, "maxRetries 必须在 0 到 " + cap + " 之间");
        }
        return maxRetries;
    }

    private int maxRetriesCap() {
        return Math.max(0, Math.min(3, properties.getHttp().getMaxRetries()));
    }

    private Map<String, Object> validateExtra(Map<String, Object> extra) {
        if (extra == null || extra.isEmpty()) {
            return Map.of();
        }
        Map<String, Object> clean = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : extra.entrySet()) {
            String key = entry.getKey();
            if (key == null || !EXTRA_KEYS.contains(key)) {
                throw ApiException.badRequest(Codes.INVALID_REQUEST, "extra 不允许的键: " + key);
            }
            Object value = entry.getValue();
            if ("headers".equals(key)) {
                if (!(value instanceof Map<?, ?> headers)) {
                    throw ApiException.badRequest(Codes.INVALID_REQUEST, "extra.headers 必须是对象");
                }
                Map<String, String> normalized = new LinkedHashMap<>();
                for (Map.Entry<?, ?> header : headers.entrySet()) {
                    String name = header.getKey() == null ? "" : header.getKey().toString();
                    if (name.equalsIgnoreCase("Authorization") || name.equalsIgnoreCase("Host")
                            || name.equalsIgnoreCase("Content-Length")) {
                        throw ApiException.badRequest(Codes.INVALID_REQUEST, "extra.headers 不允许覆盖 " + name);
                    }
                    if (!(header.getValue() instanceof String text) || text.length() > 512) {
                        throw ApiException.badRequest(Codes.INVALID_REQUEST, "extra.headers 的值必须是不超过 512 字符的字符串");
                    }
                    normalized.put(name, text);
                }
                clean.put("headers", normalized);
            } else {
                if (!(value instanceof String text) || text.isBlank() || text.length() > 128) {
                    throw ApiException.badRequest(Codes.INVALID_REQUEST, "extra." + key + " 必须是不超过 128 字符的字符串");
                }
                clean.put(key, text);
            }
        }
        return clean;
    }

    private List<ChannelModel> buildModels(long channelId, List<String> codes,
                                           ProviderDescriptor descriptor, String defaultModel) {
        List<ChannelModel> models = new ArrayList<>();
        int index = 0;
        for (String code : codes) {
            PresetModel preset = registry.findPresetModel(descriptor, code).orElse(null);
            String label = preset != null ? preset.label() : code;
            List<String> capabilities = preset != null ? preset.capabilities() : descriptor.capabilities();
            models.add(new ChannelModel(0, channelId, code, label, capabilities, true,
                    code.equals(defaultModel), index++));
        }
        return models;
    }

    private ChannelRow withDefaultModel(ChannelRow row, String defaultModel) {
        return new ChannelRow(row.id(), row.channelUid(), row.providerCode(), row.name(), row.baseUrl(),
                row.apiKeyCipher(), row.apiKeyHint(), row.apiKeyFingerprint(), row.apiKeyUpdatedAt(),
                defaultModel, row.timeoutMs(), row.maxRetries(), row.enabled(), row.isDefault(),
                row.extraJson(), row.lastTestOk(), row.lastTestLatencyMs(), row.lastTestAt(),
                row.version(), row.createdBy(), row.updatedBy(), row.createdAt(), row.updatedAt());
    }

    private String serialize(Map<String, Object> value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw ApiException.internal(Codes.INTERNAL_ERROR, "渠道扩展配置序列化失败");
        }
    }

    private String firstNonBlank(String first, String second) {
        return first != null && !first.isBlank() ? first : second;
    }
}
