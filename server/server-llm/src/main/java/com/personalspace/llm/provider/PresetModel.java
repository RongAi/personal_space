package com.personalspace.llm.provider;

import java.util.List;

/**
 * 厂商预设模型。
 */
public record PresetModel(String code, String label, List<String> capabilities) {
}
