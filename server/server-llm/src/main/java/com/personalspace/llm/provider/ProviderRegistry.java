package com.personalspace.llm.provider;

import com.personalspace.llm.error.ApiException;
import com.personalspace.llm.error.Codes;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 厂商注册表：启动时收集全部 {@link LlmProvider}，重复 code 直接失败，避免静默覆盖。
 */
@Component
public class ProviderRegistry {

    private static final List<String> DISPLAY_ORDER = List.of(
            "deepseek", "openai", "moonshot", "zhipu", "qwen", "siliconflow", "ollama", "custom");

    private final Map<String, LlmProvider> providers;

    public ProviderRegistry(List<LlmProvider> discovered) {
        Map<String, LlmProvider> map = new LinkedHashMap<>();
        for (LlmProvider provider : discovered) {
            String code = provider.code();
            if (code == null || code.isBlank()) {
                throw new IllegalStateException("厂商 Provider 的 code 不能为空");
            }
            if (map.putIfAbsent(code, provider) != null) {
                throw new IllegalStateException("厂商 Provider code 重复: " + code);
            }
        }
        this.providers = Map.copyOf(map);
    }

    public Optional<LlmProvider> find(String code) {
        return code == null ? Optional.empty() : Optional.ofNullable(providers.get(code));
    }

    public LlmProvider require(String code) {
        return find(code).orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST,
                Codes.INVALID_REQUEST, "未知厂商预设: " + code));
    }

    public List<ProviderDescriptor> descriptors() {
        return providers.values().stream()
                .map(LlmProvider::descriptor)
                .sorted(Comparator
                        .comparingInt((ProviderDescriptor d) -> {
                            int index = DISPLAY_ORDER.indexOf(d.code());
                            return index < 0 ? Integer.MAX_VALUE : index;
                        })
                        .thenComparing(ProviderDescriptor::code))
                .toList();
    }

    public Optional<PresetModel> findPresetModel(ProviderDescriptor descriptor, String modelCode) {
        return descriptor.presetModels().stream()
                .filter(model -> model.code().equals(modelCode))
                .findFirst();
    }
}
