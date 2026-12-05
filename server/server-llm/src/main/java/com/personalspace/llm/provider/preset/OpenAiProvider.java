package com.personalspace.llm.provider.preset;

import com.personalspace.llm.provider.Capability;
import com.personalspace.llm.provider.OpenAiCompatibleProvider;
import com.personalspace.llm.provider.PresetModel;
import com.personalspace.llm.provider.ProviderDescriptor;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * OpenAI 预设：官方 OpenAI 兼容协议。
 */
@Component
public class OpenAiProvider extends OpenAiCompatibleProvider {

    private static final ProviderDescriptor DESCRIPTOR = new ProviderDescriptor(
            "openai",
            "OpenAI",
            "BEARER",
            "https://api.openai.com/v1",
            "https://platform.openai.com/docs",
            Capability.chatJsonTool(),
            List.of(
                    new PresetModel("gpt-4o-mini", "GPT-4o mini", Capability.chatJsonTool()),
                    new PresetModel("gpt-4o", "GPT-4o", Capability.chatJsonTool())),
            false);

    @Override
    public ProviderDescriptor descriptor() {
        return DESCRIPTOR;
    }
}
