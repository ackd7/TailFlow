# TailFlow

**Tailscale 组网管理 + 多 User-Agent 断点续传下载器**（Android & Windows 跨平台客户端）。

基于 **Kotlin Multiplatform + Compose Multiplatform** 构建，UI 视觉与交互参考：
- [compose-miuix-ui/miuix](https://github.com/compose-miuix-ui/miuix)（原生集成 `miuix-ui`、`miuix-preference`、`miuix-squircle`）
- [feice11/mochi-compose](https://github.com/feice11/mochi-compose)（G2 连续圆角、iOS 风格弹性 Spring 动效、液态玻璃浮动导航与卡片，Android 13+ 启用 AGSL `RuntimeShader`）

---

## 核心功能

### 1. Tailscale 组网管理
- **Windows**：直接调用本地 `tailscale` CLI（支持自定义 CLI 路径与 Headscale/自定义 Control URL），查看本机与 Tailnet 全量节点、在线状态、DERP 中继、Exit Node 一键切换、节点 IP 复制与 Ping 延迟测速；未安装 CLI 时自动回退至 Tailscale Control API v2。
- **Android**：自动检测本机 Tailscale VPN 通道与 `100.64.0.0/10` CGNAT IP，一键跳转 Tailscale 客户端，并支持配置 Tailscale Control API v2 同步查看全部 Tailnet 节点。
- **下载代理联动**：实时探测本地 Tailscale SOCKS5 / HTTP 代理端口（默认 `1055`），一键将下载流量路由至 Tailscale 代理或自定义 HTTP/SOCKS5 代理。

### 2. 多 User-Agent 下载管理器
- **内置多套预设 UA**：Chrome (Windows/Android)、Safari (iOS/macOS)、Firefox、Edge、curl、aria2、网盘客户端等。
- **完整 UA 库管理**：支持新增、编辑、删除自定义 User-Agent、设置默认 UA、分类筛选以及一键「用此 UA 新建下载」。
- **下载时自选 / 临时自定义 UA**：创建下载任务时可自由从 UA 库任选或直接输入一次性自定义 User-Agent，并支持自定义 `Referer` / `Cookie` 等请求头。
- **切换 UA 重试 & 断点续传**：支持 `Range` 断点续传（`206 Partial Content`）、跨重定向保持所选 `User-Agent`、失败/暂停任务一键切换 UA 重试、实时速度与剩余时间估算。

---

## 本地构建

```bash
# 运行核心单元测试与 Windows 桌面端编译（无需 Android SDK）
./gradlew -PskipAndroid=true :shared:desktopTest :desktopApp:compileKotlin

# 启动 Windows 桌面端
./gradlew -PskipAndroid=true :desktopApp:run

# 构建 Android APK（需安装 Android SDK）
./gradlew :androidApp:assembleRelease
```

---

## 自动发布 (GitHub Actions)

推送以 `v` 开头的标签（如 `v1.0.0`）或在 Actions 页面手动触发 `Build & Release`，将自动构建并发布：
- `TailFlow-<version>-android-release.apk`
- `TailFlow-<version>-windows-x64.msi`
- `TailFlow-<version>-windows-x64-portable.zip`
