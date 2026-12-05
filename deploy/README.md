# 部署说明（deploy/）

本目录记录 personal_space 的部署形态与运维手册。

- **当前已落地形态：原生安装（非 Docker）** —— 目标机 `<DEPLOY_HOST>`，目录 `/data/personal`，本文档 §1~§9 为实际部署结果。
- **可选形态：Docker Compose** —— 仅用于本地联调，见 §10。生产编排（K8s 清单）在后续里程碑补齐。

---

## 1. 目标环境

| 项 | 值 |
|---|---|
| 主机 | <DEPLOY_HOST>（内网） |
| 操作系统 | CentOS Linux 7.5.1804（kernel 3.10.0-862.el7.x86_64，glibc 2.17） |
| 系统盘 / 数据盘 | `/` 16G；`/data` 独立盘（sdb1，50G） |
| 防火墙 | firewalld 开启，仅放行 `80/tcp`、`443/tcp`（SSH 走 ssh 服务） |
| SELinux | Enforcing（已对 web 根目录 / 日志 / MySQL 数据目录设置上下文） |
| yum 源 | 阿里云 CentOS 7.9 Vault 源 + epel |

> CentOS 7 已 EOL，官方源不可用，必须使用 Vault 归档源。

## 2. 目录契约

```
/data/personal/
├── jdk17/jdk-17.0.21+9/          # Temurin JDK 17（运行时）
├── mysql/mysql-8.0.28/           # MySQL 8.0.28 通用二进制包（basedir）
│   ├── data/                     # datadir
│   ├── logs/binlog/              # binlog
│   ├── run/mysql.sock, run/*.pid # socket / pid
│   └── my.cnf                    # 实例配置
├── redis/                        # Redis 7.2.5 源码编译产物
│   ├── bin/redis-server|redis-cli
│   ├── redis.conf
│   ├── data/                     # RDB/AOF
│   ├── logs/redis.log
│   └── run/redis.pid
├── app/
│   ├── sso/sso.jar + application-prod.yml          # 认证中心 (9000)
│   ├── gateway/gateway.jar + application-prod.yml  # API 网关 (8080)
│   ├── core/core.jar + application-prod.yml        # 核心应用 (8081)
│   └── web/                                        # 前端静态产物（Nginx root）
├── logs/{sso,core,gateway,mysql,nginx}/            # 日志按服务分目录
├── sql/                                            # 库表初始化脚本（000/core/audit/verify）
├── scripts/                                        # 运维脚本
├── backups/                                        # 安装包与源码归档
└── .secrets/
    ├── app.env                     # 应用密钥（chmod 600，systemd EnvironmentFile）
    └── mysql-root.env              # MySQL root 口令（chmod 600，仅运维使用）
```

Nginx 不在此目录：`/usr/local/nginx`（源码编译，`--prefix=/usr/local/nginx`）。

## 3. 组件版本

| 组件 | 版本 | 安装方式 |
|---|---|---|
| JDK | Temurin 17.0.21+9 | tar.gz 解压至 `/data/personal/jdk17` |
| MySQL | 8.0.28（linux-glibc2.12 通用包） | 二进制包 + 自建 `my.cnf` |
| Redis | 7.2.5 | 源码编译（`make MALLOC=libc`） |
| Nginx | 1.24.0 | 源码编译（ssl/v2/gzip_static/realip/stream） |
| 应用 | sso / gateway / core（Spring Boot 3.3.6 fat jar） | systemd 托管 |
| 前端 | Vue3 + Vite 静态产物 | Nginx 直接托管 |

## 4. 端口与网络面

| 服务 | 监听 | 暴露范围 | 说明 |
|---|---|---|---|
| Nginx | `*:80` | 公网（防火墙放行） | 唯一对外入口 |
| sso | `127.0.0.1:9000` | 仅本机 | 由 Nginx 反代 |
| gateway | `127.0.0.1:8080` | 仅本机 | `/api/` 入口 |
| core | `127.0.0.1:8081` | 仅本机 | 网关后端，资源服务器 |
| MySQL | `127.0.0.1:3306` | 仅本机 | X Plugin 已关闭（33060 不监听） |
| Redis | `127.0.0.1:6379` | 仅本机 | `requirepass` + AOF |

Nginx 路由规则（`/usr/local/nginx/conf/nginx.conf`）：

- `^/(oauth2|.well-known|userinfo|connect)` → `127.0.0.1:9000`（OIDC 端点）
- `^/(login|logout)$` → `127.0.0.1:9000`（登录页）
- `/api/` → `127.0.0.1:8080`（网关）
- `/assets/` → 静态资源，缓存 7 天
- `/` → SPA 回退（`try_files $uri $uri/ /index.html`）
- `^/(actuator|internal)/` → `403`（禁止公网探测）

## 5. systemd 单元

| 单元 | 用户 | 关键点 |
|---|---|---|
| `ps-mysql` | mysql | `Type=notify`，`--defaults-file=/data/personal/mysql/my.cnf` |
| `ps-redis` | psredis | `Type=forking`，PIDFile `redis/run/redis.pid` |
| `ps-nginx` | root | `Type=forking`，启动前 `nginx -t` |
| `ps-sso` | psapp | `EnvironmentFile=.secrets/app.env`，`--spring.profiles.active=prod` |
| `ps-core` | psapp | `Wants=ps-redis`，`-Xms256m -Xmx1024m` |
| `ps-gateway` | psapp | `Wants=ps-core`，`-Xmx512m` |

六个单元均已 `enable`（开机自启）+ `active`。

```bash
systemctl status  ps-mysql ps-redis ps-nginx ps-sso ps-core ps-gateway
systemctl restart ps-sso            # 单服务重启
journalctl -u ps-sso -n 100 --no-pager
```

启动顺序：`ps-mysql` → `ps-redis` → `ps-nginx` → `ps-sso` → `ps-core` → `ps-gateway`。

## 6. 密钥与账号

- `REDIS_PASSWORD`：Redis `requirepass`，同时注入 sso / core。
- `MYSQL_SSO_PASSWORD`、`MYSQL_AUDIT_WRITER_PASSWORD`、`MYSQL_AUDIT_READER_PASSWORD`：数据库应用账号口令。
- `SSO_ADMIN_PASSWORD`：认证中心默认登录账号 `admin` 的口令。
- `SSO_CLIENT_SECRET`：OIDC 客户端 `rp-portal` 的 client_secret。
- `PS_SSO_SIGNING_KEY` / `PS_SSO_SIGNING_KID`：认证中心签名私钥（RSA 2048，PKCS#8 DER 的 Base64）与固定 kid，注入 SSO 进程；SSO 启动时优先加载，**保证重启前后 kid / 公钥不变，存量 AT / id_token 仍可验签**。未配置时降级为内存生成并打 WARN。
- `MYSQL_ROOT_PASSWORD`：仅存 `mysql-root.env`，不注入任何应用。

全部落盘在 `/data/personal/.secrets/`（`chmod 600`，`umask 077` 生成），**不入仓库、不回显**。

> 签名私钥生成与轮换（一次性，在服务器执行，会同步写入 app.env）：
> ```bash
> SEC=/data/personal/.secrets/app.env
> openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out /tmp/pk.pem 2>/dev/null
> openssl pkcs8 -topk8 -nocrypt -in /tmp/pk.pem -outform DER -out /tmp/pk8.der 2>/dev/null
> KID=$(openssl rand -hex 8); KEY=$(base64 -w0 < /tmp/pk8.der)
> sed -i '/^PS_SSO_SIGNING_KEY=/d; /^PS_SSO_SIGNING_KID=/d' $SEC
> printf 'PS_SSO_SIGNING_KEY=%s\nPS_SSO_SIGNING_KID=%s\n' "$KEY" "$KID" >> $SEC
> chmod 600 $SEC; rm -f /tmp/pk.pem /tmp/pk8.der
> systemctl restart ps-sso
> ```
> 轮换时旧 kid 的公钥仍需在 JWKS 中保留至重叠期结束（当前实现为单 key，多 key 并存待迁移到 KMS/Vault 或 `signing_key` 表）。

数据库账号（最小权限）：

| 账号 | 来源主机 | 权限 |
|---|---|---|
| `root` | localhost | 全部（仅运维，socket 登录） |
| `sso_app` | 127.0.0.1 | `sso_core.*` 的 SELECT/INSERT/UPDATE/DELETE（无 DDL） |
| `sso_audit_writer` | 127.0.0.1 | `sso_audit.audit_event` 的 INSERT/SELECT |
| `sso_platform_audit` | 127.0.0.1 | `sso_audit.audit_event` 的 SELECT |

## 7. 数据库初始化（首次部署）

```bash
BIN=/data/personal/mysql/mysql-8.0.28/bin
SOCK=/data/personal/mysql/run/mysql.sock
mysql -S $SOCK -uroot -p < /data/personal/sql/000_create_databases.sql
mysql -S $SOCK -uroot -p < /data/personal/sql/core/V1__schema.sql
mysql -S $SOCK -uroot -p < /data/personal/sql/audit/V1__schema.sql   # 必须先于 core/V2
mysql -S $SOCK -uroot -p < /data/personal/sql/core/V2__seed_demo.sql
mysql -S $SOCK -uroot -p < /data/personal/sql/verify/isolation-matrix.sql
```

> `core/V2__seed_demo.sql` 尾部包含审计库演示事件，依赖 `sso_audit.audit_event`，因此 **audit schema 必须先导入**。

生产环境 `application-prod.yml` 中 `spring.flyway.enabled=false`：jar 内未打包迁移脚本，库表统一由 `sql/` 目录脚本管理。

## 8. 发布 / 回滚

```bash
# 后端：替换 fat jar 后重启
scp sso/target/sso-0.1.0.jar root@<DEPLOY_HOST>:/data/personal/app/sso/sso.jar.new
ssh root@<DEPLOY_HOST> 'mv -f /data/personal/app/sso/sso.jar.new /data/personal/app/sso/sso.jar \
  && chown psapp:psapp /data/personal/app/sso/sso.jar && systemctl restart ps-sso'

# 前端：整目录替换静态产物
scp -r web/dist/* root@<DEPLOY_HOST>:/data/personal/app/web/
ssh root@<DEPLOY_HOST> 'chcon -R -t httpd_sys_content_t /data/personal/app/web'
```

回滚：保留上一版本 jar / dist 目录，按同样步骤替换回旧版本并重启即可。

## 9. 验证清单（当前实测结果）

```bash
curl -s -o /dev/null -w '%{http_code}\n' http://<DEPLOY_HOST>/                                   # 200 前端
curl -s -o /dev/null -w '%{http_code}\n' http://<DEPLOY_HOST>/login                              # 200 登录页
curl -s http://<DEPLOY_HOST>/.well-known/openid-configuration | head -c 200                      # 200 OIDC 元数据
curl -s -o /dev/null -w '%{http_code}\n' http://<DEPLOY_HOST>/oauth2/jwks                        # 200 JWKS
curl -s -o /dev/null -w '%{http_code}\n' http://<DEPLOY_HOST>/api/v1/me                          # 401 未带令牌
curl -s -o /dev/null -w '%{http_code}\n' http://<DEPLOY_HOST>/actuator/health                    # 403 Nginx 拦截
```

完整链路（授权码 + PKCE S256 → 换 token → 资源访问 → 刷新令牌）：

| 步骤 | 结果 |
|---|---|
| 登录页表单登录（admin） | 302 → `/`，会话建立 |
| `/oauth2/authorize`（PKCE S256） | 200 同意页 → 同意后 302 回调携带 `code` |
| `/oauth2/token`（authorization_code） | 200，AT(JWT, 672B) + RT(128B) |
| `/api/v1/me` 带 AT | 200：`{"code":0,"message":"success","data":{"sub":"admin",...}}` |
| `/oauth2/token`（refresh_token） | 200，`token_type=Bearer` |

其余实测：`java -version` = 17.0.21；`redis-server -v` = 7.2.5；`nginx -v` = 1.24.0；`mysql --version` = 8.0.28；`sso_core` 20 表、`sso_audit` 1 表；`/data` 已用 4.1G / 50G。

## 10. 已知问题与后续事项（M1 硬门槛）

1. ~~**签名密钥仍在内存中生成**~~ ✅ 已修复：改为加载持久化固定 RSA 私钥（`PS_SSO_SIGNING_KEY` / `PS_SSO_SIGNING_KID`，经 systemd EnvironmentFile 注入），重启前后 kid / 公钥不变，存量 AT / id_token 可验签（已通过「签发 → 重启 → 旧 token 验签」演练）。当前为单 key；**多实例部署与密钥轮换的双 kid 重叠期**仍需迁移到 KMS / Vault 或 `signing_key` 表 + 私钥托管。
2. **`/userinfo` 携带合法 AT 返回 `401 invalid_token`**：`/oauth2/introspect` 对同一 AT 返回 `active=true`，说明令牌本身有效；问题在 `OidcUserInfoEndpointFilter` 的认证链路。当前 RP 侧通过本地验签（JWKS）获取身份，不影响 `/api/v1/me`，M1 与自定义 `UserInfo` 映射一并修复。
3. **客户端注册与授权仍为内存实现**：`rp-portal` 由 `ps.sso.client.*` 配置注入，重启回到配置值；M1 落库到 `oidc_client` 等表并支持按租户注册。
4. **审计库未接入应用**：`sso_audit` 已建表并建好账号，但 core 目前仅单数据源，审计写入链路（第二数据源/Flyway 实例）待 M1 落地。
5. **未启用 HTTPS**：当前仅 80 端口，生产须配置证书（`/usr/local/nginx/conf` 增加 443 server 块）并将 issuer 改为 `https://域名`。
6. **登录页为 SAS 默认页**：未做品牌化定制与验证码/风控接入。

## 11. 本地联调（Docker Compose，可选）

```powershell
# 1. 构建 Java 制品（需 JDK 17）
$env:JAVA_HOME = 'D:\SoftWare\JDK17\jdk-17.0.16+8'
& 'D:\SoftWare\apache-maven-3.6.3\bin\mvn.cmd' -f sso\pom.xml -DskipTests package
& 'D:\SoftWare\apache-maven-3.6.3\bin\mvn.cmd' -f server\pom.xml -DskipTests package

# 2. 构建前端
cd web; npm.cmd install; npm.cmd run build; cd ..

# 3. 一键启动（MySQL 首次启动自动执行 sql/ 下初始化脚本）
docker compose -f deploy\docker-compose.yml up -d
```

> Docker 联调下 SSO 未注入 `PS_SSO_SIGNING_KEY` / `PS_SSO_SIGNING_KID`，会**降级为内存生成密钥**（启动打 WARN），重启即换 kid、存量 Token 失效——本地联调可接受。若需在容器内验证持久化行为，按 §6 生成后通过 `environment` 或宿主机 `env_file` 注入这两个变量即可。

## 12. 生产部署要点（长期）

> §12 为**长期目标基线**。当前 M0 阶段：签名私钥、DB/客户端口令暂以 systemd `EnvironmentFile`（`/data/personal/.secrets/app.env`，chmod 600）托管，已满足「重启不丢密钥 / 不硬编码 / 不入镜像」；M1+ 逐步迁移到 KMS/Vault，对应 `SigningKeyRepository` 扩展点与双 kid 重叠轮换（见 §6、§10）。

- **密钥**：JWK 私钥、数据库密码、客户端密钥全部走 KMS/Vault，禁硬编码、禁入镜像（基线 §4.4.2 RK-02/RK-05）。
- **网络面隔离**：`/api/v1/admin/*`、`/actuator/*`、`/internal/*` 仅内网可达，网关拒绝公网。
- **多可用区**：无状态服务（sso/gateway/core/web）≥2 副本跨 AZ；MySQL 主备 + 只读副本；Redis 主从/Cluster。
- **可观测**：OTel 统一采集 trace/metrics/logs；Prometheus 抓取 `/actuator/prometheus`。
- **滚动发布**：先发布认证中心，保证新旧 JWK 并存窗口；密钥轮换遵循架构卷 §4.2（不导致现有会话中断）。
- **CI 7 阶段串行链**（交付方案 §10）：构建 → 单元测试 → SAST → 契约漂移校验 → 安全与合规扫描 → 镜像构建与签名 → 部署（staging 冒烟 → prod）。任一阶段失败不进入下一阶段。
