package com.personalspace.restart.service;

import com.personalspace.restart.content.Content;
import com.personalspace.restart.content.ContentInput;
import com.personalspace.restart.content.ContentStatus;
import com.personalspace.restart.content.ContentType;
import com.personalspace.restart.error.ApiException;
import com.personalspace.restart.repository.ContentRepository;
import com.personalspace.restart.repository.ContentRepository.WorkflowUpdate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ContentServiceTest {

    private static final long ID = 42L;
    private static final Actor USER = new Actor("user-sub", "user", false);
    private static final Actor ADMIN = new Actor("admin-sub", "admin", true);

    @Mock
    private ContentRepository repository;

    private ContentService contents;

    @BeforeEach
    void setUp() {
        contents = new ContentService(repository);
    }

    @Test
    void anotherUsersContentIsNotFound() {
        when(repository.findOwned(ID, USER.subject())).thenReturn(Optional.empty());

        ApiException error = assertThrows(ApiException.class, () -> contents.myContent(USER, ID));

        assertEquals(HttpStatus.NOT_FOUND, error.status());
        assertEquals("NOT_FOUND", error.code());
    }

    @Test
    void anotherUsersPrivateDraftIsNotVisibleToAdmin() {
        when(repository.findAdminVisible(ID, ADMIN.subject())).thenReturn(Optional.empty());

        ApiException error = assertThrows(ApiException.class, () -> contents.adminContent(ADMIN, ID));

        assertEquals(HttpStatus.NOT_FOUND, error.status());
        assertEquals("NOT_FOUND", error.code());
    }

    @Test
    void blankSubjectCannotCallAdminContentService() {
        Actor anonymous = new Actor("", "", false);
        ApiException error = assertThrows(ApiException.class, () -> contents.adminContent(anonymous, ID));

        assertEquals(HttpStatus.FORBIDDEN, error.status());
        assertEquals("FORBIDDEN", error.code());
        verifyNoInteractions(repository);
    }

    @Test
    void staleUpdateVersionIsRejectedBeforeWriting() {
        when(repository.findOwned(ID, USER.subject()))
                .thenReturn(Optional.of(content(ContentStatus.DRAFT, 2)));

        ApiException error = assertThrows(ApiException.class,
                () -> contents.updateMine(USER, ID, input(1)));

        assertEquals(HttpStatus.CONFLICT, error.status());
        assertEquals("VERSION_CONFLICT", error.code());
        verify(repository, never()).update(any(), any(), anyBoolean());
    }

    @Test
    void concurrentUpdateIsReportedAsVersionConflict() {
        Content current = content(ContentStatus.DRAFT, 1);
        when(repository.findOwned(ID, USER.subject())).thenReturn(Optional.of(current));
        when(repository.update(eq(current), any(), eq(false))).thenReturn(0);

        ApiException error = assertThrows(ApiException.class,
                () -> contents.updateMine(USER, ID, input(1)));

        assertEquals(HttpStatus.CONFLICT, error.status());
        assertEquals("VERSION_CONFLICT", error.code());
        verify(repository, never()).appendEvent(anyLong(), anyString(), anyString(), any(), any(), any());
    }

    @Test
    void deleteChecksTheRequestedVersion() {
        when(repository.findOwned(ID, USER.subject()))
                .thenReturn(Optional.of(content(ContentStatus.DRAFT, 3)));

        ApiException error = assertThrows(ApiException.class,
                () -> contents.deleteMine(USER, ID, 2L));

        assertEquals(HttpStatus.CONFLICT, error.status());
        assertEquals("VERSION_CONFLICT", error.code());
        verify(repository, never()).softDelete(any(), anyBoolean());
    }

    @Test
    void rejectReasonCannotExceedDatabaseLimit() {
        ApiException error = assertThrows(ApiException.class,
                () -> contents.reject(ADMIN, ID, 1L, "原".repeat(1001)));

        assertEquals(HttpStatus.BAD_REQUEST, error.status());
        verify(repository, never()).transition(any(), any(), anyBoolean());
    }

    @Test
    void completeReviewWorkflowChangesStateAndWritesEvents() {
        AtomicReference<Content> state = new AtomicReference<>(content(ContentStatus.DRAFT, 1));
        when(repository.findOwned(ID, USER.subject())).thenAnswer(inv -> Optional.of(state.get()));
        when(repository.findAdminVisible(ID, ADMIN.subject())).thenAnswer(inv ->
                state.get().status() == ContentStatus.DRAFT ? Optional.empty() : Optional.of(state.get()));
        when(repository.transition(any(), any(), anyBoolean())).thenAnswer(inv -> {
            Content current = inv.getArgument(0);
            WorkflowUpdate update = inv.getArgument(1);
            state.set(content(update.target(), current.version() + 1));
            return 1;
        });

        Content pending = contents.submit(USER, ID, 1L);
        Content draft = contents.withdraw(USER, ID, pending.version());
        Content resubmitted = contents.submit(USER, ID, draft.version());
        Content rejected = contents.reject(ADMIN, ID, resubmitted.version(), "  需要修改  ");
        Content pendingAgain = contents.submit(USER, ID, rejected.version());
        Content published = contents.approve(ADMIN, ID, pendingAgain.version());
        Content archived = contents.archive(ADMIN, ID, published.version());
        Content republished = contents.publish(ADMIN, ID, archived.version());

        assertEquals(ContentStatus.PENDING, pending.status());
        assertEquals(ContentStatus.DRAFT, draft.status());
        assertEquals(ContentStatus.REJECTED, rejected.status());
        assertEquals(ContentStatus.PUBLISHED, published.status());
        assertEquals(ContentStatus.ARCHIVED, archived.status());
        assertEquals(ContentStatus.PUBLISHED, republished.status());
        assertEquals(9, republished.version());

        ArgumentCaptor<String> eventTypes = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<ContentStatus> fromStatuses = ArgumentCaptor.forClass(ContentStatus.class);
        ArgumentCaptor<ContentStatus> toStatuses = ArgumentCaptor.forClass(ContentStatus.class);
        verify(repository, times(8)).appendEvent(eq(ID), eventTypes.capture(), anyString(),
                fromStatuses.capture(), toStatuses.capture(), nullable(String.class));
        assertEquals(List.of("SUBMITTED", "WITHDRAWN", "SUBMITTED", "REJECTED",
                "SUBMITTED", "APPROVED", "ARCHIVED", "PUBLISHED"), eventTypes.getAllValues());
        assertEquals(List.of(ContentStatus.DRAFT, ContentStatus.PENDING, ContentStatus.DRAFT,
                ContentStatus.PENDING, ContentStatus.REJECTED, ContentStatus.PENDING,
                ContentStatus.PUBLISHED, ContentStatus.ARCHIVED), fromStatuses.getAllValues());
        assertEquals(List.of(ContentStatus.PENDING, ContentStatus.DRAFT, ContentStatus.PENDING,
                ContentStatus.REJECTED, ContentStatus.PENDING, ContentStatus.PUBLISHED,
                ContentStatus.ARCHIVED, ContentStatus.PUBLISHED), toStatuses.getAllValues());
        verify(repository).appendEvent(ID, "REJECTED", ADMIN.subject(),
                ContentStatus.PENDING, ContentStatus.REJECTED, "需要修改");
    }

    private static ContentInput input(long version) {
        return new ContentInput(ContentType.JOURNAL, "  标题  ", "摘要", "正文", null, version);
    }

    private static Content content(ContentStatus status, long version) {
        return new Content(ID, ContentType.JOURNAL, "标题", "摘要", "正文", null,
                USER.subject(), USER.username(), status, null, null, null, null,
                version, null, null);
    }
}
