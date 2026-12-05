package com.personalspace.llm.channel;

import com.personalspace.llm.audit.Actor;
import com.personalspace.llm.provider.ProviderDescriptor;
import com.personalspace.llm.provider.ProviderRegistry;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 管理端：厂商预设、渠道 CRUD、连通性测试与模型目录。
 *
 * <p>全部路径经 {@code LlmAdminFilter} 管理员校验。</p>
 */
@RestController
@RequestMapping("/api/llm/admin")
public class ChannelAdminController {

    private final ProviderRegistry registry;
    private final ChannelService channelService;

    public ChannelAdminController(ProviderRegistry registry, ChannelService channelService) {
        this.registry = registry;
        this.channelService = channelService;
    }

    @GetMapping("/providers")
    public List<ProviderDescriptor> providers() {
        return registry.descriptors();
    }

    @GetMapping("/channels")
    public List<ChannelView> channels() {
        return channelService.list();
    }

    @PostMapping("/channels")
    public ResponseEntity<ChannelView> create(@RequestBody ChannelInput input,
                                              @AuthenticationPrincipal Jwt jwt,
                                              HttpServletRequest request) {
        ChannelView view = channelService.create(input, Actor.of(jwt, request));
        return ResponseEntity.status(HttpStatus.CREATED).body(view);
    }

    @GetMapping("/channels/{id}")
    public ChannelView channel(@PathVariable long id) {
        return channelService.get(id);
    }

    @PutMapping("/channels/{id}")
    public ChannelView update(@PathVariable long id,
                              @RequestBody ChannelInput input,
                              @AuthenticationPrincipal Jwt jwt,
                              HttpServletRequest request) {
        return channelService.update(id, input, Actor.of(jwt, request));
    }

    @DeleteMapping("/channels/{id}")
    public ResponseEntity<Void> delete(@PathVariable long id,
                                       @AuthenticationPrincipal Jwt jwt,
                                       HttpServletRequest request) {
        channelService.delete(id, Actor.of(jwt, request));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/channels/{id}/test")
    public TestResult test(@PathVariable long id,
                           @AuthenticationPrincipal Jwt jwt,
                           HttpServletRequest request) {
        return channelService.test(id, Actor.of(jwt, request));
    }

    @GetMapping("/channels/{id}/models")
    public List<ChannelView.ModelView> models(@PathVariable long id,
                                              @RequestParam(defaultValue = "false") boolean refresh,
                                              @AuthenticationPrincipal Jwt jwt,
                                              HttpServletRequest request) {
        return channelService.models(id, refresh, Actor.of(jwt, request));
    }
}
