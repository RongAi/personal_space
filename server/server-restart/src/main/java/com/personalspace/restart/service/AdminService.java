package com.personalspace.restart.service;

import com.personalspace.restart.content.ContentType;
import com.personalspace.restart.content.Page;
import com.personalspace.restart.content.PageQuery;
import com.personalspace.restart.directory.DirectoryService;
import com.personalspace.restart.directory.SsoAdminAccountClient;
import com.personalspace.restart.error.ApiException;
import com.personalspace.restart.repository.ContentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

@Service
public class AdminService {

    private final DirectoryService directory;
    private final ContentRepository contents;
    private final SsoAdminAccountClient ssoAccounts;

    public AdminService(DirectoryService directory, ContentRepository contents,
                        SsoAdminAccountClient ssoAccounts) {
        this.directory = directory;
        this.contents = contents;
        this.ssoAccounts = ssoAccounts;
    }

    @Transactional(readOnly = true)
    public Overview overview(Actor actor) {
        requireMember(actor);
        DirectoryService.UserStats users = directory.userStats();
        ContentRepository.ContentCounts counts = contents.adminCounts(actor.subject());
        return new Overview(
                users.totalUsers(), users.activeUsers(), users.adminUsers(), users.memberUsers(),
                counts.pendingCount(), counts.publishedCount(), counts.contentCounts(),
                contents.todayEventCount(actor.subject()));
    }

    public Page<DirectoryService.DirectoryUser> users(Actor actor, PageQuery page) {
        requireMember(actor);
        return directory.users(page);
    }

    public SsoAdminAccountClient.CreatedUser createUser(
            Actor actor, SsoAdminAccountClient.CreateUserRequest input) {
        requireMember(actor);
        return ssoAccounts.createUser(actor.subject(), input);
    }

    public DirectoryService.DirectoryUser updateUser(
            Actor actor, long id, SsoAdminAccountClient.UpdateUserRequest input) {
        requireMember(actor);
        return ssoAccounts.updateUser(actor.subject(), id, input);
    }

    public void deleteUser(Actor actor, long id) {
        requireMember(actor);
        ssoAccounts.deleteUser(actor.subject(), id);
    }

    public SsoAdminAccountClient.PasswordReset resetPassword(Actor actor, long id) {
        requireMember(actor);
        return ssoAccounts.resetPassword(actor.subject(), id);
    }

    private void requireMember(Actor actor) {
        if (actor == null || actor.subject() == null || actor.subject().isBlank()) {
            throw ApiException.forbidden("需要有效成员身份");
        }
    }

    public record Overview(
            long totalUsers,
            long activeUsers,
            long adminUsers,
            long memberUsers,
            long pendingCount,
            long publishedCount,
            Map<ContentType, Long> contentCounts,
            long todayEventCount
    ) {
    }
}
