package com.personalspace.llm.provider.preset;

import com.personalspace.llm.provider.Capability;
import com.personalspace.llm.provider.OpenAiCompatibleProvider;
import com.personalspace.llm.provider.PresetModel;
import com.personalspace.llm.provider.ProviderDescriptor;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 智谱 GLM 预设：OpenAI 兼容协议。
 */
@Component
public class ZhipuProvider extends OpenAiCompatibleProvider {

    private static final ProviderDescriptor DESCRIPTOR = new ProviderDescriptor(
            "zhipu",
            "智谱 GLM",
            "BEARER",
            "https://open.bigmodel.cn/api/paas/v4",
            "https://open.bigmodel.cn/dev/api",
            Capability.chatJson(),
            List.of(
                    new PresetModel("glm-4-flash", "GLM-4 Flash", Capability.chatJson()),
                    new PresetModel("glm-4-plus", "GLM-4 Plus", Capability.chatJson())),
            false);

    @Override
    public ProviderDescriptor descriptor() {
        return DESCRIPTOR;
    }
}
