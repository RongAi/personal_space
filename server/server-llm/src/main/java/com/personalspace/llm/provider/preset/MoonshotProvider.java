package com.personalspace.llm.provider.preset;

import com.personalspace.llm.provider.Capability;
import com.personalspace.llm.provider.OpenAiCompatibleProvider;
import com.personalspace.llm.provider.PresetModel;
import com.personalspace.llm.provider.ProviderDescriptor;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 月之暗面 Kimi 预设：OpenAI 兼容协议。
 */
@Component
public class MoonshotProvider extends OpenAiCompatibleProvider {

    private static final ProviderDescriptor DESCRIPTOR = new ProviderDescriptor(
            "moonshot",
            "月之暗面 Kimi",
            "BEARER",
            "https://api.moonshot.cn/v1",
            "https://platform.moonshot.cn/docs",
            Capability.chat(),
            List.of(
                    new PresetModel("moonshot-v1-8k", "Kimi 8K", Capability.chat()),
                    new PresetModel("moonshot-v1-32k", "Kimi 32K", Capability.chat()),
                    new PresetModel("moonshot-v1-128k", "Kimi 128K", Capability.chat())),
            false);

    @Override
    public ProviderDescriptor descriptor() {
        return DESCRIPTOR;
    }
}
