package com.personalspace.restart.directory;

import com.personalspace.restart.content.Page;
import com.personalspace.restart.content.PageQuery;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.support.PropertySourcesPlaceholderConfigurer;
import org.springframework.core.env.MapPropertySource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DirectoryServiceTest {

    @Mock
    private JdbcTemplate jdbc;

    private DirectoryService directory;

    @BeforeEach
    void setUp() {
        directory = new DirectoryService(jdbc);
    }

    @Test
    void activeMemberLookupIsScopedToPersonalTenantAndSubject() {
        DirectoryService.Member member = new DirectoryService.Member(
                "sub-1", "admin", "管理员", "tenant_admin", "active");
        when(jdbc.query(anyString(), ArgumentMatchers.<RowMapper<DirectoryService.Member>>any(),
                any(Object[].class))).thenReturn(List.of(member));

        Optional<DirectoryService.Member> result = directory.findActiveMember("sub-1");

        assertEquals(Optional.of(member), result);
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).query(sql.capture(), ArgumentMatchers.<RowMapper<DirectoryService.Member>>any(),
                args.capture());
        assertArrayEquals(new Object[]{"t_personal", "sub-1"}, args.getValue());
        assertTrue(sql.getValue().contains("m.tenant_id = ?"));
        assertTrue(sql.getValue().contains("m.sub = ?"));
        assertTrue(sql.getValue().contains("m.status = 'active'"));
        assertTrue(sql.getValue().contains("u.status = 'active'"));
    }

    @Test
    void usersQueryUsesSecondPageOffset() {
        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(41L);
        when(jdbc.query(anyString(), ArgumentMatchers.<RowMapper<DirectoryService.DirectoryUser>>any(),
                any(Object[].class))).thenReturn(List.of());

        Page<DirectoryService.DirectoryUser> result = directory.users(PageQuery.of(2, 20, null));

        assertEquals(41, result.total());
        assertEquals(2, result.page());
        assertEquals(20, result.size());
        ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).query(anyString(), ArgumentMatchers.<RowMapper<DirectoryService.DirectoryUser>>any(),
                args.capture());
        assertArrayEquals(new Object[]{"t_personal", 20, 20L}, args.getValue());
    }

    @Test
    void springContextUsesProductionConstructor() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("test", Map.of(
                    "restart.sso.datasource.url", "jdbc:mysql://127.0.0.1:3306/sso_core",
                    "restart.sso.datasource.username", "reader",
                    "restart.sso.datasource.password", "unused")));
            context.register(PropertySourcesPlaceholderConfigurer.class, DirectoryService.class);
            context.refresh();

            assertNotNull(context.getBean(DirectoryService.class));
        }
    }
}
