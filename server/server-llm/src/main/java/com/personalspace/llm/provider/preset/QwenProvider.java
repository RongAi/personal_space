package com.personalspace.llm.provider.preset;

import com.personalspace.llm.provider.Capability;
import com.personalspace.llm.provider.OpenAiCompatibleProvider;
import com.personalspace.llm.provider.PresetModel;
import com.personalspace.llm.provider.ProviderDescriptor;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 通义千问预设：阿里云 DashScope 的 OpenAI 兼容模式。
 */
@Component
public class QwenProvider extends OpenAiCompatibleProvider {

    private static final ProviderDescriptor DESCRIPTOR = new ProviderDescriptor(
            "qwen",
            "通义千问",
            "BEARER",
            "https://dashscope.aliyuncs.com/compatible-mode/v1",
            "https://help.aliyun.com/zh/model-studio/",
            Capability.chatJson(),
            List.of(
                    new PresetModel("qwen-plus", "通义千问 Plus", Capability.chatJson()),
                    new PresetModel("qwen-turbo", "通义千问 Turbo", Capability.chatJson()),
                    new PresetModel("qwen-max", "通义千问 Max", Capability.chatJson())),
            false);

    @Override
    public ProviderDescriptor descriptor() {
        return DESCRIPTOR;
    }
}
