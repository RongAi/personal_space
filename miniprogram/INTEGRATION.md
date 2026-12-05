# 小程序接入契约与启动 Checklist

> 配套 `miniprogram/README.md`。本文件是小程序模块启动时的对接契约与验收门槛。

## 1. 登录链路契约

```
小程序                          网关(8080)              server-core(8081)            sso(9000)
  │  wx.login() → code          │                        │                          │
  │  POST /api/v1/miniprogram/login {code, client_id}  │                          │
  │ ──────────────────────────► │ ────────────────────► │ 校验 code/创建 app_user  │
  │                             │                        │ 内部 OIDC 授权码换发 ◄───┤
  │                             │ ◄──── AT/RT ────────── │                          │
  │ ◄── AT(内存) + RT ────────── │                        │                          │
  │  后续请求 Authorization: Bearer AT → /api/v1/**     │                          │
```

- 强制 PKCE S256（由 server-core 与 sso 之间完成，小程序侧只需持有最终 AT/RT）。
- AT 仅存小程序内存变量；刷新即丢，不写持久存储。
- RT 走 B2 安全模式：绑定 `device_fp`，脚本不可读。
- 新端点 `/api/v1/miniprogram/login` **必须先在 `contracts/openapi.yaml` 冻结并同步 Apifox**，再实现（RK-07）。

## 2. 请求与多租户契约

- baseURL：小程序环境的网关地址（生产统一域名，开发 `http://localhost:8080`）。
- 请求头：`Authorization: Bearer <AT>`、`X-Trace-Id`（由网关透传/注入）。
- **禁止**小程序自行设置 `X-Tenant-Id` / `tid`：网关一律剥离，tid 唯一来源是已验签 JWT。
- 跨租户访问返回 404（与 Web 一致）。
- 错误体统一 `{ code, message, trace_id }`。

## 3. 启动 Checklist（里程碑确认后执行）

- [ ] 确认跨端框架（Taro）与目标平台（微信/支付宝/抖音）。
- [ ] 在本目录初始化工程，加入根 `commitlint` scope `miniprogram`（已预留）。
- [ ] 在 `contracts/openapi.yaml` 新增 `/api/v1/miniprogram/login` 并同步 Apifox，走 M0 契约冻结评审。
- [ ] 在 `server-core` 实现小程序登录换发端点（绑定 `app_user` + 内部 OIDC 换发 + B2 设备指纹）。
- [ ] 在 `server` 网关放行 `/api/v1/miniprogram/login` 到 core，其余 `/api/v1/**` 统一鉴权。
- [ ] 小程序侧实现 AT 内存持有、401 跳登录、trace 透传。
- [ ] 补充越权矩阵用例：小程序 token 伪造 tid → 404（与 Web 共用 US-09 验收）。
- [ ] 补充 L1 审计：小程序登录 `login_success` 等进入封闭清单（action 不变，仅 actor/来源不同）。
- [ ] 联调通过后在 `deploy/` 增加小程序构建/部署流水线。

## 4. 不做的事（本期边界）

- 不在本目录写任何业务代码（仅占位与契约文档）。
- 不实现 AI 端点（本期零模型调用，基线 §14.3 C-5）。
- 不绕过统一认证自建密码表单（HC-1 红线）。
