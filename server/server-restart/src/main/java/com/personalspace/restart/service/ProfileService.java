package com.personalspace.restart.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.personalspace.restart.error.ApiException;
import com.personalspace.restart.profile.ProfileDeriver;
import com.personalspace.restart.profile.ProfileExporter;
import com.personalspace.restart.profile.ProfileOptions;
import com.personalspace.restart.profile.ProfilePayload;
import com.personalspace.restart.profile.ProfileRequest;
import com.personalspace.restart.profile.ProfileValidator;
import com.personalspace.restart.profile.ProfileView;
import com.personalspace.restart.repository.ProfileRepository;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * 「我的现状」业务层：读取、保存、重置、摘要导出。
 */
@Service
@Transactional
public class ProfileService {

    private final ProfileRepository repository;
    private final ProfileValidator validator;
    private final ProfileExporter exporter;
    private final ObjectMapper mapper;

    public ProfileService(ProfileRepository repository,
                          ProfileValidator validator,
                          ProfileExporter exporter,
                          ObjectMapper mapper) {
        this.repository = repository;
        this.validator = validator;
        this.exporter = exporter;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public ProfileView load(String subject) {
        Optional<ProfileRepository.Stored> stored = repository.find(subject);
        if (stored.isEmpty()) {
            return view(subject, 0, null, ProfilePayload.empty());
        }
        ProfileRepository.Stored value = stored.get();
        return view(subject, value.version(), value.updatedAt(), parse(value.payloadJson()));
    }

    public ProfileView save(String subject, ProfileRequest request) {
        if (request == null || request.profile() == null) {
            throw ApiException.badRequest("profile 不能为空");
        }
        long version = request.version() == null ? 0 : request.version();
        if (version < 0) {
            throw ApiException.badRequest("version 必须大于等于 0");
        }

        ProfilePayload payload = validator.normalizeAndValidate(request.profile());
        ProfileView.Derived derived = ProfileDeriver.derive(payload);
        String json = write(payload);

        if (version == 0) {
            if (repository.find(subject).isPresent()) {
                throw ApiException.profileVersionConflict();
            }
            try {
                repository.insert(subject, json, derived.completeness().total(), derived.stage().code());
            } catch (DuplicateKeyException ex) {
                throw ApiException.profileVersionConflict();
            }
        } else {
            int updated = repository.update(subject, json,
                    derived.completeness().total(), derived.stage().code(), version);
            if (updated != 1) {
                throw ApiException.profileVersionConflict();
            }
        }
        return load(subject);
    }

    public ProfileView reset(String subject) {
        repository.delete(subject);
        return view(subject, 0, null, ProfilePayload.empty());
    }

    @Transactional(readOnly = true)
    public String export(String subject) {
        return exporter.export(load(subject));
    }

    public ProfileOptions.Response options() {
        return ProfileOptions.response();
    }

    private ProfileView view(String subject, long version, String updatedAt, ProfilePayload payload) {
        return new ProfileView(subject, version, updatedAt, payload, ProfileDeriver.derive(payload));
    }

    private ProfilePayload parse(String json) {
        try {
            ProfilePayload payload = mapper.readValue(json, ProfilePayload.class);
            return payload == null ? ProfilePayload.empty() : payload;
        } catch (JsonProcessingException ex) {
            // 档案损坏时不阻塞页面：返回空档案，用户可重新保存覆盖
            return ProfilePayload.empty();
        }
    }

    private String write(ProfilePayload payload) {
        try {
            return mapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("现状档案序列化失败", ex);
        }
    }
}
