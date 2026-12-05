package com.personalspace.llm.provider;

import java.util.List;

/**
 * 厂商预设元数据：只读，随版本发布扩展，管理端据此渲染「仅填 API Key」的接入表单。
 */
public record ProviderDescriptor(
        String code,
        String label,
        String authStyle,
        String defaultBaseUrl,
        String docsUrl,
        List<String> capabilities,
        List<PresetModel> presetModels,
        boolean requiresPrivateNetwork) {
}
