package com.personalspace.sso.account;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 从 sso_core 加载用户凭据，并提供事务化密码修改。 */
@Service
public class JdbcAccountService implements UserDetailsService {

    private static final String ACCOUNT_QUERY = """
            SELECT c.id, c.user_id, u.login_id, c.password_hash, c.password_algo
            FROM app_user u
            JOIN user_credential c ON c.user_id = u.user_id
            WHERE u.login_id = ?
              AND u.deleted_at IS NULL
              AND u.status = 'active'
              AND c.status = 'active'
              AND c.identity_type = 'password'
            """;

    private final JdbcTemplate jdbcTemplate;
    private final PasswordEncoder passwordEncoder;

    public JdbcAccountService(JdbcTemplate jdbcTemplate, PasswordEncoder passwordEncoder) {
        this.jdbcTemplate = jdbcTemplate;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        AccountCredential account = findCredential(username);
        if (!"bcrypt".equalsIgnoreCase(account.passwordAlgo())) {
            throw new UsernameNotFoundException("账号或密码不正确");
        }
        return User.withUsername(account.loginId())
                .password(account.passwordHash())
                .authorities("ROLE_USER")
                .build();
    }

    /** 仅当账号存在且恰有一条可用 BCrypt 凭据时视为完整。 */
    public boolean hasCompleteAdmin(String loginId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM app_user u
                JOIN user_credential c ON c.user_id = u.user_id
                WHERE u.login_id = ?
                  AND u.deleted_at IS NULL
                  AND u.status = 'active'
                  AND c.status = 'active'
                  AND c.identity_type = 'password'
                  AND c.password_algo = 'bcrypt'
                """, Integer.class, loginId);
        return count != null && count == 1;
    }

    /** 首次迁移使用；唯一键冲突由调用方在事务外处理。 */
    @Transactional
    public void createAdmin(String loginId, String initialPassword) {
        String normalizedLoginId = normalizeLoginId(loginId);
        validateNewPassword(initialPassword);

        String userId = UUID.randomUUID().toString();
        jdbcTemplate.update("""
                INSERT INTO app_user (user_id, login_id, display_name_masked, created_by)
                VALUES (?, ?, '系统管理员', 'bootstrap-admin')
                """, userId, normalizedLoginId);
        jdbcTemplate.update("""
                INSERT INTO user_credential
                    (user_id, identity_type, identity_value_hash, password_hash,
                     password_algo, pwd_changed_at, created_by)
                VALUES (?, 'password', ?, ?, 'bcrypt', CURRENT_TIMESTAMP(3), 'bootstrap-admin')
                """, userId, sha256(normalizedLoginId.toLowerCase(Locale.ROOT)),
                passwordEncoder.encode(initialPassword));
    }

    /** 自助注册：账号、凭据与默认租户成员关系必须在同一事务内全部写入。 */
    @Transactional
    public void register(String loginId, String displayName,
            String password, String confirmPassword) {
        String normalizedLoginId = normalizeRegistrationLoginId(loginId);
        String normalizedDisplayName = normalizeDisplayName(displayName);
        if (!Objects.equals(password, confirmPassword)) {
            throw new RegistrationException("两次输入的密码不一致");
        }
        String passwordError = passwordValidationError(password, "密码");
        if (passwordError != null) {
            throw new RegistrationException(passwordError);
        }

        String userId = UUID.randomUUID().toString();
        try {
            jdbcTemplate.update("""
                    INSERT INTO app_user (user_id, login_id, display_name_masked, created_by)
                    VALUES (?, ?, ?, 'self-register')
                    """, userId, normalizedLoginId, normalizedDisplayName);
        } catch (DuplicateKeyException ex) {
            // user_id 使用随机 UUID，此处唯一现实冲突为全局登录名唯一键。
            throw new RegistrationException("账号已存在", ex);
        }
        jdbcTemplate.update("""
                INSERT INTO user_credential
                    (user_id, identity_type, identity_value_hash, password_hash,
                     password_algo, pwd_changed_at, created_by)
                VALUES (?, 'password', ?, ?, 'bcrypt', CURRENT_TIMESTAMP(3), 'self-register')
                """, userId, sha256(normalizedLoginId.toLowerCase(Locale.ROOT)),
                passwordEncoder.encode(password));
        jdbcTemplate.update("""
                INSERT INTO membership
                    (tenant_id, user_id, sub, username, role_code, status, created_by)
                VALUES ('t_personal', ?, ?, ?, 'member', 'active', 'self-register')
                """, userId, normalizedLoginId, normalizedLoginId);
    }

    @Transactional
    public void changePassword(String username, String currentPassword,
            String newPassword, String confirmPassword) {
        if (currentPassword == null || currentPassword.isEmpty()) {
            throw new PasswordChangeException("请输入当前密码");
        }
        if (!Objects.equals(newPassword, confirmPassword)) {
            throw new PasswordChangeException("两次输入的新密码不一致");
        }
        validateNewPassword(newPassword);
        if (currentPassword.equals(newPassword)) {
            throw new PasswordChangeException("新密码不能与当前密码相同");
        }

        AccountCredential account;
        try {
            account = findCredential(username);
        } catch (UsernameNotFoundException ex) {
            throw new PasswordChangeException("当前账号不可用，请重新登录");
        }
        if (!"bcrypt".equalsIgnoreCase(account.passwordAlgo())
                || !passwordEncoder.matches(currentPassword, account.passwordHash())) {
            throw new PasswordChangeException("当前密码不正确");
        }

        String newHash = passwordEncoder.encode(newPassword);
        int updated = jdbcTemplate.update("""
                UPDATE user_credential
                SET password_hash = ?, password_algo = 'bcrypt',
                    pwd_changed_at = CURRENT_TIMESTAMP(3)
                WHERE id = ?
                  AND BINARY password_hash = BINARY ?
                  AND status = 'active'
                """, newHash, account.credentialId(), account.passwordHash());
        if (updated != 1) {
            throw new PasswordChangeException("密码已在其他请求中变更，请重新登录后重试");
        }
    }

    private AccountCredential findCredential(String username) {
        String loginId = username == null ? "" : username.trim();
        List<AccountCredential> accounts = jdbcTemplate.query(ACCOUNT_QUERY,
                (rs, rowNum) -> new AccountCredential(
                        rs.getLong("id"),
                        rs.getString("user_id"),
                        rs.getString("login_id"),
                        rs.getString("password_hash"),
                        rs.getString("password_algo")),
                loginId);
        if (accounts.size() != 1) {
            throw new UsernameNotFoundException("账号或密码不正确");
        }
        return accounts.get(0);
    }

    private static String normalizeLoginId(String loginId) {
        String normalized = loginId == null ? "" : loginId.trim();
        if (normalized.isEmpty()) {
            throw new IllegalStateException("管理员登录名不能为空");
        }
        return normalized;
    }

    static String normalizeRegistrationLoginId(String loginId) {
        String normalized = loginId == null ? "" : loginId.trim();
        if (!normalized.matches("[A-Za-z][A-Za-z0-9._-]{2,31}")) {
            throw new RegistrationException("账号须为 3–32 位，以字母开头，仅可包含字母、数字、点、下划线和连字符");
        }
        return normalized;
    }

    static String normalizeDisplayName(String displayName) {
        if (displayName == null) {
            throw new RegistrationException("显示名称须为 1–32 个字符，且不能包含控制字符");
        }
        String normalized = displayName.strip();
        int length = normalized.codePointCount(0, normalized.length());
        if (length < 1 || length > 32
                || displayName.codePoints().anyMatch(Character::isISOControl)) {
            throw new RegistrationException("显示名称须为 1–32 个字符，且不能包含控制字符");
        }
        return normalized;
    }

    private static void validateNewPassword(String newPassword) {
        String error = passwordValidationError(newPassword, "新密码");
        if (error != null) {
            throw new PasswordChangeException(error);
        }
    }

    private static String passwordValidationError(String password, String label) {
        if (password == null) {
            return "请输入" + label;
        }
        int length = password.codePointCount(0, password.length());
        if (length < 8 || length > 64) {
            return label + "长度须为 8–64 个字符";
        }
        if (!password.matches(".*[A-Za-z].*") || !password.matches(".*[0-9].*")) {
            return label + "须同时包含英文字母和数字";
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            return label + "的 UTF-8 长度不能超过 72 字节";
        }
        return null;
    }

    static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("当前运行环境不支持 SHA-256", ex);
        }
    }

    private record AccountCredential(long credentialId, String userId, String loginId,
            String passwordHash, String passwordAlgo) {
    }

    /** 只携带可安全展示给注册用户的固定错误文案。 */
    public static class RegistrationException extends RuntimeException {
        public RegistrationException(String message) {
            super(message);
        }

        public RegistrationException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    /** 只携带可安全展示给当前登录用户的固定错误文案。 */
    public static class PasswordChangeException extends RuntimeException {
        public PasswordChangeException(String message) {
            super(message);
        }
    }
}
