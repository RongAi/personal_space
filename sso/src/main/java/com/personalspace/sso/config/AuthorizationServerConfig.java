package com.personalspace.sso.config;

import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.time.Duration;
import java.util.Base64;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.oidc.OidcScopes;
import org.springframework.security.oauth2.server.authorization.client.InMemoryRegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.config.annotation.web.configurers.OAuth2AuthorizationServerConfigurer;
import org.springframework.security.oauth2.server.authorization.settings.AuthorizationServerSettings;
import org.springframework.security.oauth2.server.authorization.settings.ClientSettings;
import org.springframework.security.oauth2.server.authorization.settings.TokenSettings;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.util.matcher.MediaTypeRequestMatcher;

import com.personalspace.sso.web.PortalLoginSuccessHandler;

/**
 * 认证中心安全配置（Spring Authorization Server 1.3 + Spring Security 6）。
 *
 * <p>骨架仅提供「可独立编译启动」的最小闭环：默认 OIDC Provider、一个内存 RegisteredClient、
 * SAS 自带默认登录页。生产所需的 5 大自研扩展点见 {@code com.personalspace.sso.extension} 包，
 * 本期为桩，自 M1 起逐步实现。</p>
 */
@Configuration
@EnableWebSecurity
public class AuthorizationServerConfig {

    /** 数据库账号统一使用 BCrypt，不保存可逆或明文密码。 */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    /**
     * OAuth2 授权服务器安全链（优先级 1）。
     * 开启 OIDC（{@code .oidc(...)}），使 {@code /.well-known/openid-configuration}、
     * {@code /oauth2/jwks}、{@code /userinfo}、{@code /connect/logout} 等端点可用。
     *
     * <p><b>注意</b>：{@code /userinfo} 必须先于 {@code anyRequest().authenticated()} 放行。
     * SAS 的 {@code OidcUserInfoEndpointFilter} 由 {@code addFilterAfter(.., AuthorizationFilter.class)}
     * 注册在 {@code AuthorizationFilter} 之后，若不放行，携带合法 Bearer Token 的请求会先被
     * {@code AuthorizationFilter} 判为匿名访问而拒绝。该端点自身会校验 Bearer Token，
     * 校验失败仍返回标准 OAuth2 错误（401）。</p>
     */
    @Bean
    @Order(1)
    public SecurityFilterChain authorizationServerSecurityFilterChain(HttpSecurity http) throws Exception {
        OAuth2AuthorizationServerConfigurer authorizationServerConfigurer =
                new OAuth2AuthorizationServerConfigurer();

        http
                .securityMatcher(authorizationServerConfigurer.getEndpointsMatcher())
                .with(authorizationServerConfigurer, authorizationServer ->
                        // 开启 OIDC：UserInfo / 发现文档 / 登出端点
                        authorizationServer.oidc(Customizer.withDefaults()))
                // 授权服务器端点禁用 CSRF（令牌端点等由客户端凭据保护）
                .csrf(csrf -> csrf.ignoringRequestMatchers(authorizationServerConfigurer.getEndpointsMatcher()))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/userinfo").permitAll()
                        .anyRequest().authenticated())
                // 浏览器 HTML 请求未认证 → 重定向 /login；API 客户端得到标准 OAuth2 错误响应（401）
                .exceptionHandling(exceptions -> exceptions.defaultAuthenticationEntryPointFor(
                        new LoginUrlAuthenticationEntryPoint("/login"),
                        new MediaTypeRequestMatcher(MediaType.TEXT_HTML)));
        return http.build();
    }

    /** 本机账号管理服务链：独立令牌认证，不建立或复用浏览器会话。 */
    @Bean
    @Order(2)
    public SecurityFilterChain internalAdminSecurityFilterChain(
            HttpSecurity http,
            @Value("${ps.sso.internal-admin.token:}") String internalToken) throws Exception {
        http
                .securityMatcher("/internal/admin/**")
                .csrf(csrf -> csrf.disable())
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authorize -> authorize.anyRequest().authenticated())
                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable())
                .logout(logout -> logout.disable())
                .addFilterBefore(new InternalAdminTokenFilter(internalToken),
                        UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    /**
     * 默认 HTTP 安全链（优先级 3）：托管登录页（SAS / Spring Security 默认登录页）。
     * 放行登录页与静态资源，其余需认证。
     */
    @Bean
    @Order(3)
    public SecurityFilterChain defaultSecurityFilterChain(HttpSecurity http) throws Exception {
        http
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/assets/**", "/webjars/**", "/login").permitAll()
                        .requestMatchers(HttpMethod.GET, "/register").permitAll()
                        .requestMatchers(HttpMethod.POST, "/register").permitAll()
                        .anyRequest().authenticated())
                // 自定义品牌登录页（templates/login.html）：GET /login 由 LoginPageController 渲染，
                // POST /login 仍由 Spring Security 表单登录过滤器处理（username/password + CSRF）。
                // 成功跳转：授权请求（SavedRequest）继续授权；直接登录则回到 SPA 登录入口并自动发起 PKCE。
                .formLogin(form -> form
                        .loginPage("/login")
                        .successHandler(new PortalLoginSuccessHandler())
                        .permitAll());
        return http.build();
    }

    /**
     * RegisteredClient 仓库。
     *
     * <p>默认使用内存客户端（{@code ps.sso.client.*} 配置注入的 rp-portal），保证
     * 未执行 V3 迁移或未开启开关时仍可独立启动。开启
     * {@code ps.sso.clients.jdbc-enabled=true} 后，从 {@code sso_core.oidc_client}
     * 及其端点、scope 表读取；数据库不可用时降级到内存客户端并记录 WARN。</p>
     *
     * <p>clientId = rp-portal；<b>public client</b>（{@code ClientAuthenticationMethod.NONE}），
     * 不持有 client_secret，令牌端点靠 PKCE(S256) 证明持有；授权码 + refresh_token；
     * redirectUri / postLogoutRedirectUri 由配置注入并精确白名单；scope openid profile。</p>
     */
    @Bean
    public RegisteredClientRepository registeredClientRepository(
            @Value("${ps.sso.clients.jdbc-enabled:false}") boolean jdbcEnabled,
            org.springframework.jdbc.core.JdbcTemplate jdbcTemplate,
            com.fasterxml.jackson.databind.ObjectMapper objectMapper,
            @Value("${ps.sso.client.id:rp-portal}") String clientId,
            @Value("${ps.sso.client.redirect-uri:https://portal.example.com/callback}") String redirectUri,
            @Value("${ps.sso.client.post-logout-uri:https://portal.example.com}") String postLogoutUri) {

        RegisteredClient rpPortal = RegisteredClient.withId(UUID.randomUUID().toString())
                .clientId(clientId)
                // SPA 无法安全保存密钥：注册为 public client，仅允许 PKCE 授权码流程
                .clientAuthenticationMethod(ClientAuthenticationMethod.NONE)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .authorizationGrantType(AuthorizationGrantType.REFRESH_TOKEN)
                .redirectUri(redirectUri)
                .postLogoutRedirectUri(postLogoutUri)
                .scope(OidcScopes.OPENID)
                .scope(OidcScopes.PROFILE)
                .clientSettings(ClientSettings.builder()
                        .requireProofKey(true)   // 强制 PKCE，默认使用 S256
                        .requireAuthorizationConsent(false)
                        .build())
                .tokenSettings(TokenSettings.builder()
                        .accessTokenTimeToLive(Duration.ofMinutes(15))
                        .refreshTokenTimeToLive(Duration.ofDays(7))
                        .build())
                .build();

        InMemoryRegisteredClientRepository inMemory = new InMemoryRegisteredClientRepository(rpPortal);
        if (!jdbcEnabled) {
            return inMemory;
        }
        log.info("已启用 sso_core.oidc_client 客户端仓库（JDBC 模式）");
        return new com.personalspace.sso.oidc.JdbcRegisteredClientRepository(
                jdbcTemplate, objectMapper, inMemory);
    }

    private static final Logger log = LoggerFactory.getLogger(AuthorizationServerConfig.class);

    /**
     * 签名密钥源：优先加载<b>持久化的固定 RSA 私钥</b>（经环境变量注入），保证重启前后
     * kid / 公钥不变，存量 AT / id_token 仍可验签；未配置时降级为启动时内存生成（仅本地开发，
     * 并打 WARN 日志，生产必须配置）。
     *
     * <p>持久化方式：RSA 2048 私钥以 PKCS#8 DER 的 Base64 形式存放于
     * {@code /data/personal/.secrets/app.env} 的 {@code PS_SSO_SIGNING_KEY}，固定 kid 存放于
     * {@code PS_SSO_SIGNING_KID}，由 systemd EnvironmentFile 注入进程环境。私钥不入库、
     * 不入代码库、不硬编码（基线 RK-02 / RK-05）。多实例 / 密钥轮换时应迁移到 KMS / Vault
     * 或 {@code signing_key} 表 + 私钥托管（重叠期双 kid 并存）。</p>
     */
    @Bean
    public JWKSource<SecurityContext> jwkSource(
            @Value("${ps.sso.signing.key:}") String signingKeyBase64,
            @Value("${ps.sso.signing.kid:}") String signingKid) {
        RSAKey rsaKey;
        if (signingKeyBase64 != null && !signingKeyBase64.isBlank()
                && signingKid != null && !signingKid.isBlank()) {
            rsaKey = loadPersistentRsaKey(signingKeyBase64, signingKid);
            log.info("使用持久化签名密钥，kid={}", signingKid);
        } else {
            rsaKey = generateRsa();
            log.warn("未配置持久化签名密钥（ps.sso.signing.key / ps.sso.signing.kid），"
                    + "已降级为启动时内存生成：重启后 kid 变化、存量 Token 将失效，生产环境必须配置。");
        }
        return new ImmutableJWKSet<>(new JWKSet(rsaKey));
    }

    private static RSAKey loadPersistentRsaKey(String base64Der, String kid) {
        try {
            byte[] der = Base64.getDecoder().decode(base64Der.trim());
            KeyFactory keyFactory = KeyFactory.getInstance("RSA");
            RSAPrivateKey privateKey =
                    (RSAPrivateKey) keyFactory.generatePrivate(new PKCS8EncodedKeySpec(der));
            if (!(privateKey instanceof RSAPrivateCrtKey crt)) {
                throw new IllegalStateException("私钥缺少 CRT 参数，无法派生公钥");
            }
            RSAPublicKey publicKey = (RSAPublicKey) keyFactory.generatePublic(
                    new RSAPublicKeySpec(crt.getModulus(), crt.getPublicExponent()));
            return new RSAKey.Builder(publicKey)
                    .privateKey(privateKey)
                    .keyID(kid)
                    .build();
        } catch (IllegalStateException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("加载持久化签名密钥失败（ps.sso.signing.key）", ex);
        }
    }

    private static RSAKey generateRsa() {
        KeyPair keyPair = generateRsaKey();
        RSAPublicKey publicKey = (RSAPublicKey) keyPair.getPublic();
        RSAPrivateKey privateKey = (RSAPrivateKey) keyPair.getPrivate();
        return new RSAKey.Builder(publicKey)
                .privateKey(privateKey)
                .keyID(UUID.randomUUID().toString())
                .build();
    }

    private static KeyPair generateRsaKey() {
        try {
            KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance("RSA");
            keyPairGenerator.initialize(2048);
            return keyPairGenerator.generateKeyPair();
        } catch (Exception ex) {
            throw new IllegalStateException("生成 RSA 密钥对失败", ex);
        }
    }

    /**
     * 授权服务器设置：issuer 由配置注入（{@code spring.security.oauth2.authorizationserver.issuer}）。
     * 开发环境通过 application-dev.yml 覆盖为 http://localhost:9000。
     */
    @Bean
    public AuthorizationServerSettings authorizationServerSettings(
            @Value("${spring.security.oauth2.authorizationserver.issuer}") String issuer) {
        return AuthorizationServerSettings.builder().issuer(issuer).build();
    }
}
