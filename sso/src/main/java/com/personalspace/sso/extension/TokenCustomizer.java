package com.personalspace.sso.extension;

/**
 * 扩展点 ④：Token 声明定制器（注入 {@code tid} / scope 收敛）。
 *
 * <p><b>基线落点</b>：SSO 架构卷 §4.2 / §5.2，交付计划 §2.4 / 五大自研扩展点。</p>
 *
 * <p><b>问题背景</b>：多租户隔离要求 AT 携带签名保护的 {@code tid}（≡ tenant_id），
 * 网关 / 资源服务器强制校验 {@code Token.tid == 上下文 tid == 资源 owner tid}；
 * scope 需按租户套餐裁剪。需通过 {@code OAuth2TokenCustomizer<JwtEncodingContext>}
 * 在签发阶段注入与收敛，AT 与 id_token 分离定制，<b>不放角色进 AT</b>。</p>
 *
 * <p><b>本期形态</b>：扩展点桩（仅接口），M1 起逐步实现。<b>禁止使用 SAS 默认内存 JWK</b>。
 * 实现时挂接到 SAS 的 {@code OAuth2TokenCustomizer}，并通过 {@code domain.port} 接口隔离，
 * 不侵入 SAS 内部类。</p>
 */
public interface TokenCustomizer {
}
