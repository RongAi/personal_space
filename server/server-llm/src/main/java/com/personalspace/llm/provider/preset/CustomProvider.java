package com.personalspace.llm.provider.preset;

import com.personalspace.llm.provider.Capability;
import com.personalspace.llm.provider.OpenAiCompatibleProvider;
import com.personalspace.llm.provider.ProviderDescriptor;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 自定义 OpenAI 兼容厂商：Base URL 与模型由管理员填写。
 */
@Component
public class CustomProvider extends OpenAiCompatibleProvider {

    private static final ProviderDescriptor DESCRIPTOR = new ProviderDescriptor(
            "custom",
            "自定义 OpenAI 兼容",
            "BEARER",
            "",
            "",
            Capability.chatJsonTool(),
            List.of(),
            false);

    @Override
    public ProviderDescriptor descriptor() {
        return DESCRIPTOR;
    }
}
