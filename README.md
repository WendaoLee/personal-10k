# Personal 10-K — 个人 US GAAP / Form 10-K 双分录记账与同步系统

一套零 Python 依赖的个人长期财务报告系统：底层使用标准纯文本 **Beancount** 复式记账 + 官方 **`rustledger-wasm`** 引擎，Web 端按美股 **Form 10-K / Apple 财报结构**呈现 5 张标准主表与 String Diagram 勾稽图，并配套纯原生 **Kotlin + Jetpack Compose Android App** 实现离线本地 SQLite 记账与服务器幂等同步。

---

## 核心特性

- **标准 5 张主表 + 附注**：利润表 (IS)、综合收益表 (CI)、资产负债表 (BS)、股东权益变动表 (EQ)、现金流量表 (CF) 与表外披露附注，强制试算平衡（`MaxDiff = 0.00`）。
- **隐私与术语友好**：Web 与 Android 双端均内置「眼睛隐私遮罩」与「标准财报术语 / 生活白话」一键切换。
- **零内嵌凭证安全架构**：
  - 公开仓库与云端编译的 Android Release `.apk` 中 **不包含任何服务器地址、密码、Token 或个人账本数据**。
  - 服务器通过 `.env` 的 `P10K_PASSWORD` 开启鉴权；手机首次打开扫描 PC 网页端「手机配对 (Android)」一次性二维码（或输入服务器地址与主密码）即可完成绑定，设备令牌使用 **Android Keystore** 硬件级加密存储，此后打开无需再输密码，且可随时在网页端单台吊销。
- **离线优先 + 零冲突同步**：
  - Android 端使用 Room (SQLite) 本地落盘，断网可记账、查流水、看资产简报、导出 `.beancount`。
  - 联网后通过 `POST /api/sync` 按 `client_id` 幂等去重写入 `YYYY/YYYY-MM-mobile.beancount`，与 PC 端 `YYYY/YYYY-MM.beancount` 天然隔离零冲突；服务端写操作受每账本互斥锁保护完整临界区。

---

## 快速本地启动（PC 开发/离线使用）

需要 [Bun](https://bun.sh/)（无需 Python）：

```bash
bun start
# 默认监听 http://127.0.0.1:4318（无 P10K_PASSWORD 时本地免登）
```

运行自动化验证：

```bash
bun run verify
```

---

## Linux 服务器部署（Docker Compose + Nginx HTTPS）

1. 克隆仓库到服务器（例如 `/opt/personal-10k`）：
   ```bash
   git clone <your-repo-url> /opt/personal-10k
   cd /opt/personal-10k
   cp .env.example .env
   ```
2. 编辑 `.env`，设置高强度 `P10K_PASSWORD`（可选填 `P10K_PUBLIC_URL=https://你的域名`）。
3. 将你的真实 `ledger/` 目录通过 `scp`/`rsync` 安全同步到 `/opt/personal-10k/ledger/`（`ledger/` 与 `data/` 均在 `.gitignore` 中，不走 Git）。
4. 启动容器（仅监听 `127.0.0.1:4318`，由 Nginx 提供 HTTPS 反向代理）：
   ```bash
   docker compose up -d --build
   ```
5. 参考 `deploy/nginx.conf.example` 配置 Nginx HTTPS 站点，重载 Nginx 即可。

---

## Android App 云端构建（GitHub Actions）

无需在本地安装 Android Studio、SDK 或 JDK 17。

1. **配置稳定 Release 签名（推荐，确保升级不丢本地 SQLite 数据）**：
   生成一次签名密钥（在有 `keytool` 的机器或服务器上执行）：
   ```bash
   keytool -genkeypair -v -keystore release.keystore -alias personal10k \
     -keyalg RSA -keysize 2048 -validity 10000
   base64 -w 0 release.keystore
   ```
   在 GitHub 仓库 `Settings -> Secrets and variables -> Actions` 中添加 4 个 Secrets：
   - `ANDROID_KEYSTORE_BASE64`（上面的 base64 字符串）
   - `ANDROID_KEYSTORE_PASSWORD`
   - `ANDROID_KEY_ALIAS`（例如 `personal10k`）
   - `ANDROID_KEY_PASSWORD`
2. 推送 `v*` 标签（如 `git tag v0.2.0 && git push origin v0.2.0`）或在 Actions 页面手动点击 **Run workflow**，约 2-3 分钟即可在 Releases / Artifacts 下载签名 `.apk`。
3. 手机安装后首次打开，扫描电脑网页端右上角菜单「手机配对 (Android)」二维码即完成绑定。

---

## 本地与服务器联网同步 & 防入侵快照备份

建议日常电脑与手机均以线上 HTTPS 服务作为唯一实时主库，同时在本机启用定时 **只读拉取 + 熔断校验 + 不可变快照** 机制（即便线上服务器被入侵清空或勒索加密，本地历史快照绝不会被反向破坏）：

1. 在本地创建 `backups/sync.config.json`（已被 `.gitignore` 忽略，不入库）：
   ```json
   { "remoteHost": "your-ssh-host", "remoteDir": "/home/ubuntu/personal-10k" }
   ```
2. 注册 Windows 定时快照任务（每 6 小时 + 登录自动补跑）：
   ```powershell
   .\scripts\install-backup-task.ps1 -IntervalHours 6
   ```
3. 手动同步 / 查看备份状态 / 灾备恢复：
   ```powershell
   .\scripts\sync-ledger.ps1 -Mode pull    # 从线上拉取并校验快照（自动刷新本地 ledger/）
   .\scripts\sync-ledger.ps1 -Mode status  # 查看最新快照、本地 Git 历史与计划任务状态
   .\scripts\sync-ledger.ps1 -Mode push    # 显式将本地账本推送到线上（先在远端自动备份）
   .\scripts\sync-ledger.ps1 -Mode restore -PushToRemote  # 校验 SHA-256 并从最新本地快照恢复到新服务器
   ```
