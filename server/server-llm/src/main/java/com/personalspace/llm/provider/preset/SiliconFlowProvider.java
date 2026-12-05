package com.personalspace.llm.provider.preset;

import com.personalspace.llm.provider.Capability;
import com.personalspace.llm.provider.OpenAiCompatibleProvider;
import com.personalspace.llm.provider.PresetModel;
import com.personalspace.llm.provider.ProviderDescriptor;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 硅基流动预设：OpenAI 兼容协议，模型名含组织前缀。
 */
@Component
public class SiliconFlowProvider extends OpenAiCompatibleProvider {

    private static final ProviderDescriptor DESCRIPTOR = new ProviderDescriptor(
            "siliconflow",
            "硅基流动",
            "BEARER",
            "https://api.siliconflow.cn/v1",
            "https://docs.siliconflow.cn",
            Capability.chat(),
            List.of(
                    new PresetModel("Qwen/Qwen2.5-7B-Instruct", "Qwen2.5 7B Instruct", Capability.chat()),
                    new PresetModel("deepseek-ai/DeepSeek-V3", "DeepSeek V3", Capability.chat())),
            false);

    @Override
    public ProviderDescriptor descriptor() {
        return DESCRIPTOR;
    }
}
