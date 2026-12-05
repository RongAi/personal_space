package com.personalspace.llm.provider.preset;

import com.personalspace.llm.provider.Capability;
import com.personalspace.llm.provider.OpenAiCompatibleProvider;
import com.personalspace.llm.provider.PresetModel;
import com.personalspace.llm.provider.ProviderDescriptor;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 本地 Ollama 预设：需开启 {@code llm.http.allow-private-network=true} 才能访问本机端口。
 */
@Component
public class OllamaProvider extends OpenAiCompatibleProvider {

    private static final ProviderDescriptor DESCRIPTOR = new ProviderDescriptor(
            "ollama",
            "本地 Ollama",
            "BEARER",
            "http://127.0.0.1:11434/v1",
            "https://github.com/ollama/ollama/blob/main/docs/openai.md",
            Capability.chat(),
            List.of(
                    new PresetModel("llama3.1", "Llama 3.1", Capability.chat()),
                    new PresetModel("qwen2.5", "Qwen 2.5", Capability.chat())),
            true);

    @Override
    public ProviderDescriptor descriptor() {
        return DESCRIPTOR;
    }
}
