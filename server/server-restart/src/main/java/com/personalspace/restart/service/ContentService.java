package com.personalspace.restart.service;

import com.personalspace.restart.content.Content;
import com.personalspace.restart.content.ContentEvent;
import com.personalspace.restart.content.ContentInput;
import com.personalspace.restart.content.ContentStatus;
import com.personalspace.restart.content.ContentType;
import com.personalspace.restart.content.Page;
import com.personalspace.restart.content.PageQuery;
import com.personalspace.restart.error.ApiException;
import com.personalspace.restart.repository.ContentRepository;
import com.personalspace.restart.repository.ContentRepository.ReviewMode;
import com.personalspace.restart.repository.ContentRepository.WorkflowUpdate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

@Service
@Transactional
public class ContentService {

    private static final Set<ContentStatus> EDITABLE = EnumSet.of(ContentStatus.DRAFT, ContentStatus.REJECTED);
    private static final Set<ContentStatus> SUBMITTABLE = EnumSet.of(ContentStatus.DRAFT, ContentStatus.REJECTED);
    private static final Set<ContentStatus> PUBLISHABLE = EnumSet.of(
            ContentStatus.DRAFT, ContentStatus.REJECTED, ContentStatus.ARCHIVED);

    private final ContentRepository repository;

    public ContentService(ContentRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public Page<Content> published(ContentType type, PageQuery page) {
        return repository.listPublished(type, page);
    }

    @Transactional(readOnly = true)
    public Page<Content> mine(Actor actor, ContentType type, ContentStatus status, PageQuery page) {
        return repository.listMine(actor.subject(), type, status, page);
    }

    @Transactional(readOnly = true)
    public Content myContent(Actor actor, long id) {
        return owned(id, actor.subject());
    }

    public Content createMine(Actor actor, ContentInput input) {
        ContentInput value = validate(input, true);
        long id = repository.create(value, actor.subject(), actor.username());
        repository.appendEvent(id, "CREATED", actor.subject(), null, ContentStatus.DRAFT, null);
        return owned(id, actor.subject());
    }

    public Content updateMine(Actor actor, long id, ContentInput input) {
        ContentInput value = validate(input, true);
        Content current = owned(id, actor.subject());
        checkVersion(current, value.version());
        checkEditable(current);
        if (repository.update(current, value, false) != 1) {
            throw ApiException.versionConflict();
        }
        repository.appendEvent(id, "UPDATED", actor.subject(), current.status(), current.status(), null);
        return owned(id, actor.subject());
    }

    public void deleteMine(Actor actor, long id, Long version) {
        Content current = owned(id, actor.subject());
        checkVersion(current, version);
        checkEditable(current);
        if (repository.softDelete(current, false) != 1) {
            throw ApiException.versionConflict();
        }
        repository.appendEvent(id, "DELETED", actor.subject(), current.status(), current.status(), null);
    }

    public Content submit(Actor actor, long id, Long version) {
        Content current = owned(id, actor.subject());
        checkVersion(current, version);
        checkStatus(current, SUBMITTABLE, "仅草稿或被驳回内容可以提交");
        WorkflowUpdate update = new WorkflowUpdate(
                ContentStatus.PENDING, null, null, ReviewMode.CLEAR, false);
        transition(current, update, false, actor.subject(), "SUBMITTED", null);
        return owned(id, actor.subject());
    }

    public Content withdraw(Actor actor, long id, Long version) {
        Content current = owned(id, actor.subject());
        checkVersion(current, version);
        checkStatus(current, EnumSet.of(ContentStatus.PENDING), "仅待审核内容可以撤回");
        WorkflowUpdate update = new WorkflowUpdate(
                ContentStatus.DRAFT, null, null, ReviewMode.CLEAR, false);
        transition(current, update, false, actor.subject(), "WITHDRAWN", null);
        return owned(id, actor.subject());
    }

    @Transactional(readOnly = true)
    public Page<Content> adminContents(Actor actor, ContentType type, ContentStatus status, PageQuery page) {
        requireMember(actor);
        return repository.listAdmin(actor.subject(), type, status, page);
    }

    @Transactional(readOnly = true)
    public Content adminContent(Actor actor, long id) {
        requireMember(actor);
        return adminVisible(id, actor.subject());
    }

    public Content createAdmin(Actor actor, ContentInput input) {
        requireMember(actor);
        ContentInput value = validate(input, false);
        long id = repository.create(value, actor.subject(), actor.username());
        repository.appendEvent(id, "CREATED", actor.subject(), null, ContentStatus.DRAFT, null);
        return adminVisible(id, actor.subject());
    }

    public Content updateAdmin(Actor actor, long id, ContentInput input) {
        requireMember(actor);
        ContentInput value = validate(input, false);
        Content current = adminVisible(id, actor.subject());
        checkVersion(current, value.version());
        checkEditable(current);
        if (repository.update(current, value, true) != 1) {
            throw ApiException.versionConflict();
        }
        repository.appendEvent(id, "UPDATED", actor.subject(), current.status(), current.status(), null);
        return adminVisible(id, actor.subject());
    }

    public void deleteAdmin(Actor actor, long id, Long version) {
        requireMember(actor);
        Content current = adminVisible(id, actor.subject());
        checkVersion(current, version);
        checkEditable(current);
        if (repository.softDelete(current, true) != 1) {
            throw ApiException.versionConflict();
        }
        repository.appendEvent(id, "DELETED", actor.subject(), current.status(), current.status(), null);
    }

    public Content approve(Actor actor, long id, Long version) {
        Content current = adminTransitionSource(actor, id, version,
                EnumSet.of(ContentStatus.PENDING), "仅待审核内容可以通过");
        WorkflowUpdate update = new WorkflowUpdate(
                ContentStatus.PUBLISHED, null, actor.subject(), ReviewMode.STAMP, true);
        transition(current, update, true, actor.subject(), "APPROVED", null);
        return adminVisible(id, actor.subject());
    }

    public Content reject(Actor actor, long id, Long version, String reason) {
        requireMember(actor);
        if (reason == null || reason.isBlank()) {
            throw ApiException.badRequest("驳回原因必填");
        }
        String note = reason.trim();
        if (note.length() > 1000) {
            throw ApiException.badRequest("驳回原因最长 1000 个字符");
        }
        Content current = adminTransitionSource(actor, id, version,
                EnumSet.of(ContentStatus.PENDING), "仅待审核内容可以驳回");
        WorkflowUpdate update = new WorkflowUpdate(
                ContentStatus.REJECTED, note, actor.subject(), ReviewMode.STAMP, false);
        transition(current, update, true, actor.subject(), "REJECTED", note);
        return adminVisible(id, actor.subject());
    }

    public Content publish(Actor actor, long id, Long version) {
        Content current = adminTransitionSource(actor, id, version,
                PUBLISHABLE, "仅草稿、被驳回或已归档内容可以发布");
        WorkflowUpdate update = new WorkflowUpdate(
                ContentStatus.PUBLISHED, null, actor.subject(), ReviewMode.STAMP, true);
        transition(current, update, true, actor.subject(), "PUBLISHED", null);
        return adminVisible(id, actor.subject());
    }

    public Content archive(Actor actor, long id, Long version) {
        Content current = adminTransitionSource(actor, id, version,
                EnumSet.of(ContentStatus.PUBLISHED), "仅已发布内容可以归档");
        WorkflowUpdate update = new WorkflowUpdate(
                ContentStatus.ARCHIVED, null, null, ReviewMode.PRESERVE, false);
        transition(current, update, true, actor.subject(), "ARCHIVED", null);
        return adminVisible(id, actor.subject());
    }

    @Transactional(readOnly = true)
    public List<ContentEvent> events(Actor actor, long id) {
        requireMember(actor);
        Content content = adminVisible(id, actor.subject());
        return repository.events(content.id());
    }

    private Content adminTransitionSource(Actor actor, long id, Long version,
                                          Set<ContentStatus> allowed, String message) {
        requireMember(actor);
        Content current = adminVisible(id, actor.subject());
        checkVersion(current, version);
        checkStatus(current, allowed, message);
        return current;
    }

    private void transition(Content current, WorkflowUpdate update, boolean admin,
                            String actorSubject, String eventType, String note) {
        if (repository.transition(current, update, admin) != 1) {
            throw ApiException.versionConflict();
        }
        repository.appendEvent(current.id(), eventType, actorSubject,
                current.status(), update.target(), note);
    }

    private Content owned(long id, String ownerSubject) {
        if (id <= 0) {
            throw ApiException.badRequest("id 必须大于 0");
        }
        return repository.findOwned(id, ownerSubject)
                .orElseThrow(() -> ApiException.notFound("内容不存在"));
    }

    private Content adminVisible(long id, String adminSubject) {
        if (id <= 0) {
            throw ApiException.badRequest("id 必须大于 0");
        }
        return repository.findAdminVisible(id, adminSubject)
                .orElseThrow(() -> ApiException.notFound("内容不存在"));
    }

    private void checkVersion(Content current, Long version) {
        if (version == null) {
            throw ApiException.badRequest("version 必填");
        }
        if (current.version() != version) {
            throw ApiException.versionConflict();
        }
    }

    private void checkEditable(Content current) {
        checkStatus(current, EDITABLE, "仅草稿或被驳回内容可以修改或删除");
    }

    private void checkStatus(Content current, Set<ContentStatus> allowed, String message) {
        if (!allowed.contains(current.status())) {
            throw ApiException.statusConflict(message);
        }
    }

    private ContentInput validate(ContentInput input, boolean ordinaryUser) {
        if (input == null) {
            throw ApiException.badRequest("请求体必填");
        }
        if (input.type() == null) {
            throw ApiException.badRequest("type 必填");
        }
        if (ordinaryUser && input.type() != ContentType.JOURNAL && input.type() != ContentType.QUOTE) {
            throw ApiException.badRequest("普通用户内容类型仅支持 JOURNAL 或 QUOTE");
        }
        String title = input.title() == null ? null : input.title().trim();
        if (title == null || title.isEmpty()) {
            throw ApiException.badRequest("标题必填");
        }
        if (title.length() > 120) {
            throw ApiException.badRequest("标题最长 120 个字符");
        }
        if (input.summary() != null && input.summary().length() > 500) {
            throw ApiException.badRequest("摘要最长 500 个字符");
        }
        if (input.body() != null && input.body().length() > 20000) {
            throw ApiException.badRequest("正文最长 20000 个字符");
        }
        if (input.extra() != null && !input.extra().isNull() && !input.extra().isObject()) {
            throw ApiException.badRequest("extra 必须是 JSON 对象");
        }
        return new ContentInput(input.type(), title, input.summary(), input.body(),
                input.extra() != null && input.extra().isNull() ? null : input.extra(), input.version());
    }

    private void requireMember(Actor actor) {
        if (actor == null || actor.subject() == null || actor.subject().isBlank()) {
            throw ApiException.forbidden("需要有效成员身份");
        }
    }
}
