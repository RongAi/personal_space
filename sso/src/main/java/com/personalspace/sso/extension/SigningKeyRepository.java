package com.personalspace.sso.extension;

/**
 * 扩展点 ①：签名密钥持久化仓库（KMS / Vault 托管）。
 *
 * <p><b>基线落点</b>：SSO 架构卷 §2.3 / §4.7，交付计划 §2.2.5。</p>
 *
 * <p><b>问题背景</b>：Spring Authorization Server 默认在启动时<b>内存生成 JWK</b>，
 * 重启即换密钥 → 全量已签发 Token 失效，生产不可接受。</p>
 *
 * <p><b>当前实现（M0 修复「重启换 kid」）</b>：{@code AuthorizationServerConfig#jwkSource} 已不再使用
 * 内存随机密钥，改为从环境变量 {@code PS_SSO_SIGNING_KEY}（RSA 2048 / PKCS#8 DER 的 Base64）
 * 与 {@code PS_SSO_SIGNING_KID}（固定 kid）加载<b>固定签名密钥</b>，经 systemd EnvironmentFile 注入；
 * 缺失时降级为内存生成并打 WARN。私钥存放于 {@code /data/personal/.secrets/app.env}（chmod 600），
 * 不入库、不入代码库、不硬编码。已通过「签发 → 重启 → 旧 Token 验签」演练。</p>
 *
 * <p><b>本接口仍是未来契约（M1+）</b>：多实例部署与密钥轮换需「双 kid 重叠期并存」，届时应实现本接口，
 * 从 KMS / Vault 加载私钥、公钥落 {@code signing_key} 表，按 status/activated_at/overlap_until 管理
 * 版本化与常规/紧急轮换。<b>禁止使用 SAS 默认内存 JWK</b>。</p>
 *
 * <p><b>M1 验收硬门槛</b>：滚动重启演练 —— 认证中心重启前后 {@code kid} 不变、公钥一致、
 * 存量 AT / id_token 仍可验签、存量 RT 仍可刷新。</p>
 */
public interface SigningKeyRepository {
}
