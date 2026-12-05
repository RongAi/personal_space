# miniprogram · 小程序扩展预留目录

> 依据交付方案「后续可演进点」与基线 §14.3（C-5：AI 端点本期零实现）。
> 本目录为**预留扩展位**，本期不实现、不联调，但已定义接入契约与工程骨架占位，确保后续小程序模块可平滑接入而不改造现有认证与多租户体系。

## 为什么预留

三步走交付（① SSO → ② 前后端页面 → ③ 后端核心）当前不包含小程序，但 SaaS 产品后续大概率需要微信/支付宝/抖音小程序入口。提前固化「小程序如何接入统一认证与多租户」的契约，可避免届时侵入式改造。

## 推荐技术栈（待里程碑确认）

- 跨端框架：**Taro**（React 语法，一套代码编译到微信/支付宝/抖音/H5），与本工程 TypeScript 单栈一致。
- 状态/请求：复用前端 `web` 的 OIDC 工具思路（PKCE S256、state/nonce 一次性、AT 仅内存），但适配小程序无 `sessionStorage` 的差异（用小程序内存变量 + 按需重建）。
- 本目录暂为占位，确认启动后由独立子工程初始化（`miniprogram/package.json`、Taro 配置等），保持**独立开发、编译、部署**。

## 接入契约（关键，与现有体系对齐）

1. **统一登录**：小程序不实现账号密码登录（HC-1 红线）。走「小程序授权码 → 后端换发 OIDC Token」链路：
   - 小程序调用平台 `wx.login()` 拿到 `code`；
   - POST 到 `/api/v1/miniprogram/login`（**新端点，需走 M0 契约冻结评审后加入 `contracts/openapi.yaml`**），由 server-core 校验 `code`、绑定/创建 `app_user`，再内部向 sso 请求 OIDC 授权码换发 AT/RT；
   - 返回 AT（内存持有）+ RT（B2 模式下走小程序安全存储或后端 HttpOnly，脚本不可读）。
2. **多租户**：AT 必含 `tid` 声明；所有业务请求经网关，`tid` 来源**仅**已验签 Token，小程序自定义头被网关剥离（与 Web 完全一致，见 `docs/database/design-spec.md` §4）。
3. **B2 设备绑定**：RT 家族绑定 `device_fp`（基线 §6.4 B-2），小程序设备指纹纳入 `rt_family.device_fp`。
4. **API 前缀**：复用 `/api/v1/**`，不另起命名空间；AI 端点 `POST /api/v1/ai/invoke` / `GET /api/v1/ai/quota` 小程序与 Web 共用同一契约（本期预留未实现）。
5. **审计**：小程序登录/调用产生的 L1 审计事件与 Web 同口径（`action` 封闭清单、`tid+trace_id` 检索），不另设审计通道。

## 目录占位

```
miniprogram/
├── README.md          本文件
└── INTEGRATION.md     接入契约与启动 Checklist
```

启动本模块时：在本目录初始化 Taro 工程，在根 `package.json`（commitlint scope）与 `docs/git/branch-strategy.md` 中已预留 `miniprogram` scope，无需改分支模型。
