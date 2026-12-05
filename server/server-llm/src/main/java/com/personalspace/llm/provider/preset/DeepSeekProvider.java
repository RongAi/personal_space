package com.personalspace.llm.provider.preset;

import com.personalspace.llm.provider.Capability;
import com.personalspace.llm.provider.OpenAiCompatibleProvider;
import com.personalspace.llm.provider.PresetModel;
import com.personalspace.llm.provider.ProviderDescriptor;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * DeepSeek 预设：OpenAI 兼容协议。
 */
@Component
public class DeepSeekProvider extends OpenAiCompatibleProvider {

    private static final ProviderDescriptor DESCRIPTOR = new ProviderDescriptor(
            "deepseek",
            "DeepSeek",
            "BEARER",
            "https://api.deepseek.com/v1",
            "https://api-docs.deepseek.com",
            Capability.chatJson(),
            List.of(
                    new PresetModel("deepseek-chat", "DeepSeek Chat", Capability.chatJson()),
                    new PresetModel("deepseek-reasoner", "DeepSeek Reasoner", Capability.chat())),
            false);

    @Override
    public ProviderDescriptor descriptor() {
        return DESCRIPTOR;
    }
}
