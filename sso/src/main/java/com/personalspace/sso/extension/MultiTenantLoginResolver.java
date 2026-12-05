package com.personalspace.sso.extension;

/**
 * 扩展点 ⑤：多租户登录识别与客户端按租户注册。
 *
 * <p><b>基线落点</b>：SSO 架构卷 §5.2 / §5.4，交付计划 §2.4 / 五大自研扩展点。</p>
 *
 * <p><b>问题背景</b>：登录时需按子域 / 登录页选择 / 邀请码识别租户 → 绑定 SSO 会话与
 * {@code Token.tid}；OIDC 客户端（RP）注册需按租户维度（或平台级）登记，确保隔离正确性。
 * 切换租户 = 重新授权换发新 Token，不原地改声明，禁止静默跨租户。</p>
 *
 * <p><b>本期形态</b>：扩展点桩（仅接口），M1 起逐步实现。<b>禁止使用 SAS 默认内存 JWK</b>。
 * 实现要点：鉴权只认签名 Token 的 {@code tid}，不接受客户端自定义租户头覆盖；
 * 网关按 Host 做路由与品牌展示；跨租户访问返回 404 防资源探测。</p>
 */
public interface MultiTenantLoginResolver {
}
