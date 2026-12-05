package com.personalspace.sso.extension;

/**
 * 扩展点 ③：单点登出 Back-Channel 广播服务（{@code logout_token} 签发与重试）。
 *
 * <p><b>基线落点</b>：SSO 架构卷 §4.5，交付计划 §2.4 / 五大自研扩展点。</p>
 *
 * <p><b>问题背景</b>：SAS 原生以 RP-Initiated Logout 为主，需自研 {@code logout_token}
 * 的签发、已登记 RP 的 Back-Channel 广播与失败重试；Front-Channel（iframe）因第三方 Cookie
 * 禁用趋势仅作兜底，以 Back-Channel 为主。</p>
 *
 * <p><b>本期形态</b>：扩展点桩（仅接口），M1 起逐步实现。<b>禁止使用 SAS 默认内存 JWK</b>。
 * 实现要点：{@code logout_token} 必校验 {@code iss/aud/exp/jti/sid}，防伪造与重放；
 * 广播失败需重试队列与高优告警；全程产生 {@code logout} + {@code slo_broadcast} 审计事件。</p>
 */
public interface BackChannelLogoutService {
}
