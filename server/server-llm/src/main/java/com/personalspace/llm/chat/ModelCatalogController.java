package com.personalspace.llm.chat;

import com.personalspace.llm.channel.ChannelService;
import com.personalspace.llm.channel.ModelCatalogItem;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 运行时模型目录：仅返回已启用渠道与已启用模型，不含任何凭证。
 */
@RestController
@RequestMapping("/api/llm")
public class ModelCatalogController {

    private final ChannelService channelService;

    public ModelCatalogController(ChannelService channelService) {
        this.channelService = channelService;
    }

    @GetMapping("/models")
    public List<ModelCatalogItem> models() {
        return channelService.catalog();
    }
}
