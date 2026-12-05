package com.personalspace.llm.provider;

import com.personalspace.llm.error.ApiException;
import com.personalspace.llm.provider.preset.CustomProvider;
import com.personalspace.llm.provider.preset.DeepSeekProvider;
import com.personalspace.llm.provider.preset.MoonshotProvider;
import com.personalspace.llm.provider.preset.OllamaProvider;
import com.personalspace.llm.provider.preset.OpenAiProvider;
import com.personalspace.llm.provider.preset.QwenProvider;
import com.personalspace.llm.provider.preset.SiliconFlowProvider;
import com.personalspace.llm.provider.preset.ZhipuProvider;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProviderRegistryTest {

    private final ProviderRegistry registry = new ProviderRegistry(List.of(
            new DeepSeekProvider(),
            new OpenAiProvider(),
            new MoonshotProvider(),
            new ZhipuProvider(),
            new QwenProvider(),
            new SiliconFlowProvider(),
            new OllamaProvider(),
            new CustomProvider()));

    @Test
    void exposesEightPresetsInOrder() {
        List<String> codes = registry.descriptors().stream().map(ProviderDescriptor::code).toList();

        assertEquals(List.of("deepseek", "openai", "moonshot", "zhipu", "qwen", "siliconflow", "ollama", "custom"), codes);
    }

    @Test
    void requiresKnownProvider() {
        assertTrue(registry.find("deepseek").isPresent());
        assertThrows(ApiException.class, () -> registry.require("unknown"));
    }
}
