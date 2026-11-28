# 04 · 后端服务 API 约定（Diamond Server）

> 自建后端（`server/`）：Spring Boot 3.3 · Java 17 · H2 文件库 · BCrypt 密码 · HttpOnly Cookie 会话。
> 本文档是前端三页与后端对接的权威约定，也是未来**知名开发者加入**时的扩展依据。

## 1. 角色体系（预留扩展点）

| 角色 | 说明 |
|---|---|
| `USER` | 注册即默认。可登录、下载源码包、提交贡献。 |
| `DEVELOPER` | 知名开发者/核心贡献者，由 ADMIN 通过 `POST /api/admin/grant-developer` 授予。 |
| `ADMIN` | 管理员。可查用户/下载/贡献列表、提权。初始管理员由 `app.admin.username/password` 首次启动自动创建。 |

扩展点已留：`User.email` 字段（未来邮箱/验证码）、贡献表 `status`（PENDING/ACCEPTED/REJECTED）。

## 2. 会话机制

- 登录/注册成功后，服务端下发 HttpOnly Cookie：`DML_SESSION=<token>`，`Path=/`，`SameSite=Lax`，有效期 **30 天**。
- 前端一律 `fetch(url, { credentials: 'same-origin' })` 携带会话。
- 生产部署 HTTPS 后，建议把 `AuthController.setSessionCookie` 中 `c.setSecure(false)` 改为 `true`。

## 3. 接口清单

### 认证
| 方法 | 路径 | 鉴权 | 说明 |
|---|---|---|---|
| POST | `/api/auth/register` | 无 | 注册。body `{username,password}`；成功 200 `{ok:true,username}` 并下发会话。用户名 `3~20` 字符（字母/数字/下划线/中文），密码 ≥6 位。 |
| POST | `/api/auth/login` | 无 | 登录。body `{username,password}`；成功 200 `{ok:true,username}` 并下发会话。 |
| POST | `/api/auth/logout` | 会话 | 销毁当前会话并清 Cookie，返回 `{ok:true}`。 |
| GET | `/api/auth/me` | 无（公开） | 当前状态。登录：`{loggedIn:true,username,role,since}`；未登录：`{loggedIn:false}`（不产生 401）。 |

### 源码下载（防盗版核心）
| 方法 | 路径 | 鉴权 | 说明 |
|---|---|---|---|
| GET | `/api/source` | 必须登录 | 返回源码 zip 文件流（`server-data/uploads/Diamond-Minecraft-Launcher-1.0.0-源码.zip`），并写入 `download_logs` 下载记录。未登录返回 401 `{error:"请先登录"}`。 |

### 贡献提交（知名开发者入口）
| 方法 | 路径 | 鉴权 | 说明 |
|---|---|---|---|
| POST | `/api/contributions` | 必须登录 | 提交想法/补丁说明。body `{content}`（≤4000 字）；返回 `{ok:true,id}`。 |
| GET | `/api/contributions/mine` | 必须登录 | 本人提交列表。 |

### 管理（仅 ADMIN）
| 方法 | 路径 | 鉴权 | 说明 |
|---|---|---|---|
| GET | `/api/admin/users` | ADMIN | 用户列表，含 `sourceDownloads`（下载次数，防盗版追踪）。 |
| GET | `/api/admin/downloads` | ADMIN | 源码下载记录（谁/何时/什么文件）。 |
| GET | `/api/admin/contributions` | ADMIN | 全部贡献列表。 |
| POST | `/api/admin/grant-developer` | ADMIN | **知名开发者预留**：body `{username}` → 该用户提升为 `DEVELOPER`。 |

## 4. 错误格式

非 2xx 响应统一为 JSON：`{"error":"对用户友好的中文说明"}`。

## 5. 配置（`server/src/main/resources/application.yml`）

| 项 | 默认 | 说明 |
|---|---|---|
| `server.port` | 8080 | 服务端口 |
| `spring.datasource.url` | `jdbc:h2:file:./server-data/db` | H2 文件库（随工作目录） |
| `spring.web.resources.static-locations` | `file:./html/,classpath:/static/` | **官网三页从 `html/` 目录托管**，工作目录必须包含 `html/` |
| `app.uploads-dir` | `./server-data/uploads` | 受保护文件目录（源码包），**不对外公开** |
| `app.admin.username/password` | root / change-me-please | 初始管理员，**生产部署务必修改** |

## 6. 前端对接要点

- 官网/开源/登录注册三页由后端静态托管，同源访问，无需跨域配置。
- 登录状态：页面加载 `GET /api/auth/me`，`loggedIn=true` 显示用户名+退出，否则显示"登录 / 注册"。
- 开源页源码下载：先 `GET /api/auth/me`，已登录 `location.href='/api/source'`，未登录跳转登录页（`sessionStorage.dml_return` 记录回跳地址）。
