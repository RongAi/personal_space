package com.personalspace.sso.extension;

/**
 * 扩展点 ②：Refresh Token 轮换 + 重放检测 + {@code sid → 家族集合} 二级索引。
 *
 * <p><b>基线落点</b>：SSO 架构卷 §4.3，交付计划 §2.4 / 五大自研扩展点。</p>
 *
 * <p><b>问题背景</b>：SAS 默认 RT 不轮换，无法满足「每次使用必轮换 + 旧 RT 复用即吊销整族」
 * 的安全要求；一个 SSO 会话（{@code sid}）可派生多个 RP 的独立 RT 家族，登出/改密/风控时
 * 需按 sid 批量吊销该会话下全部 RT 家族。</p>
 *
 * <p><b>本期形态</b>：扩展点桩（仅接口），M1 起逐步实现。<b>禁止使用 SAS 默认内存 JWK</b>。
 * 实现要点：RT 为 opaque 高熵随机串，服务端仅存哈希；family_id 维系家族；
 * 旧 RT 复用 → 吊销整个家族 + 强制重认证 + 高优审计告警（{@code token_refresh}
 * 的 {@code result=risk_reuse_detected}）。</p>
 */
public interface RefreshTokenRotationService {
}
