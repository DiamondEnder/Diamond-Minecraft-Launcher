# 05 · 云服务器部署说明（Diamond Server）

> 后端 jar：`server/build/libs/DiamondServer.jar`（Spring Boot 可执行 jar，零外部安装）。
> 前置：服务器装 JDK 17+（`apt install openjdk-17-jre-headless` 或 `yum install java-17-openjdk`）。
> 数据库为 H2 文件库，**无需安装 MySQL 等数据库**。

## 1. 目录布局（约定工作目录）

```
/app/diamond/
├── DiamondServer.jar      # 后端 jar（上传）
├── html/                  # 官网三页 + assets + downloads（上传，来源：工程 html/ 目录）
└── server-data/           # 运行时自动生成
    ├── db.mv.db           # H2 数据库（账号/会话/记录）
    └── uploads/
        └── Diamond-Minecraft-Launcher-1.0.0-源码.zip   # 受保护源码包
```

> 关键：**必须从 `/app/diamond/` 目录启动**（`file:./html/` 与 `./server-data/` 都相对工作目录）。

## 2. 上传

```bash
# 本地（Windows PowerShell）
scp "D:\wdsj\Diamond_Minecraft_Launcher\server\build\libs\DiamondServer.jar" root@<服务器IP>:/app/diamond/
scp -r "D:\wdsj\Diamond_Minecraft_Launcher\html" root@<服务器IP>:/app/diamond/
scp "D:\wdsj\Diamond_Minecraft_Launcher\server-data\uploads\*.zip" root@<服务器IP>:/app/diamond/server-data/uploads/
```

## 3. 常驻运行（systemd）

`/etc/systemd/system/diamond-server.service`：

```ini
[Unit]
Description=Diamond Minecraft Launcher Backend
After=network.target

[Service]
Type=simple
User=root
WorkingDirectory=/app/diamond
ExecStart=/usr/bin/java -jar /app/diamond/DiamondServer.jar
Restart=on-failure
RestartSec=5

[Install]
WantedBy=multi-user.target
```

```bash
systemctl daemon-reload
systemctl enable --now diamond-server
systemctl status diamond-server
```

## 4. 域名 + HTTPS（nginx 反代）

`/etc/nginx/conf.d/diamond.conf`：

```nginx
server {
    listen 80;
    server_name launcher.example.com;   # 换成你的域名

    location / {
        proxy_pass http://127.0.0.1:8080;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
    }
}
```

```bash
nginx -t && systemctl reload nginx
apt install certbot python3-certbot-nginx && certbot --nginx -d launcher.example.com
```

> 证书签发后自动升级为 HTTPS。**随后把 `AuthController.setSessionCookie` 里 `c.setSecure(false)` 改为 `true`**，重新打包上传重启。

## 5. 上线安全清单（务必执行）

1. 修改初始管理员密码：先启动一次让数据库初始化，用 `root/change-me-please` 登录后……（当前版本未做改密接口，**上线前直接改 `application.yml` 的 `app.admin.password`**，或删除旧数据库重建）。
2. Cookie 开 `Secure`（见第 4 节）。
3. 服务器防火墙仅放行 80/443（及 SSH 22）。
4. 定期备份 `server-data/`（账号与下载记录，防倒卖追踪凭据）。

## 6. 本地联调（Windows 开发机）

```powershell
cd D:\wdsj\Diamond_Minecraft_Launcher
java -jar server\build\libs\DiamondServer.jar
# 打开 http://127.0.0.1:8080 即可
# 停止：Stop-Process -Name java（或任务管理器结束该进程）
```

## 7. 更新流程

```bash
# 新版本发布
systemctl stop diamond-server
# 覆盖上传新 DiamondServer.jar（html/ 如无变化可不动）
systemctl start diamond-server
systemctl status diamond-server
```
