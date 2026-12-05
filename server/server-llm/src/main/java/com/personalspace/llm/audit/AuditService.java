package com.personalspace.llm.audit;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Map;

/**
 * 管理动作审计：只记录渠道、动作、操作者、Key 指纹与 IP，绝不记录密钥明文。
 */
@Service
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);

    private final AuditRepository repository;
    private final ObjectMapper mapper;

    public AuditService(AuditRepository repository, ObjectMapper mapper) {
        this.repository = repository;
        this.mapper = mapper;
    }

    public void record(String action, Long channelId, Actor actor, Map<String, Object> detail) {
        try {
            String detailJson = detail == null || detail.isEmpty() ? null : mapper.writeValueAsString(detail);
            repository.insert(action, channelId, actor.subject(), actor.username(), detailJson, actor.clientIp());
        } catch (Exception ex) {
            // 审计失败不影响主流程，但必须留痕
            log.warn("管理审计写入失败 action={} channelId={}", action, channelId, ex);
        }
    }
}
