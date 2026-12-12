<div align="center">

# KotoFloat（言葉フロート）

**免费开源、无广告、AI 驱动的 Android 悬浮窗日语实时聊天 & 屏幕翻译器**

**简体中文** | [English](./README.md)

[![Android](https://img.shields.io/badge/Platform-Android%208.0%2B-3DDC84?logo=android&logoColor=white)](#)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0-7F52FF?logo=kotlin&logoColor=white)](#)
[![License: MIT](https://img.shields.io/badge/License-MIT-4F46E5.svg)](./LICENSE)

</div>

---

## 为什么做 KotoFloat？

在 **GRAVITY、LINE、Discord** 和日本朋友聊天，或者玩生肉 **日服手游** 时，传统屏幕翻译软件要么**广告多、开会员收费**，要么还是**生硬的机翻腔**，更没法帮你自然回复地道日语。

**KotoFloat** 是专为“日语实时聊天 + 游戏屏幕翻译”打造的**非侵入式开源悬浮伴侣**：

- **纯离线 0 Key 免费**支持日中双向翻译。首次联网下载 Google ML Kit 日语和中文语言包，之后可断网使用，无需密钥。
- **AI 增强**提供智谱、豆包、硅基流动、DeepSeek、阿里云百炼、Gemini、OpenAI 与自定义 Ollama 预设。云端免费模型也需使用对应平台的 API Key，费用和额度以平台为准。
- **聊天区自动实时翻译（日 → 中）**：用手指框选一次聊天消息区，纯本地离线 **Google ML Kit 日文 OCR** 后台静默监测，**只有出现新日语消息时才触发翻译**，极省电省流。
- **读懂语气 & 日语网络梗**：不止直译字面意思，还会附带简短语气提示（敬语 / 熟人平语 / 开玩笑）和网络缩写解释（`草`、`w`、`りょ`、`それな` 等）。
- **地道日语快捷回复（中 → 日）**：在任意 App 里点悬浮条的 **「💬 回复」**，打中文、选风格（**礼貌敬语 / 朋友平语 / 轻松可爱**），结合对方刚发的话一键生成自然不机翻的日语并复制粘贴。
- **一键单次翻译**：遇到看不懂的日文菜单、个人简介或按钮，点 **「译一次」** 或长按悬浮球立刻翻译。
- **安全合法、自带 API（BYOK）**：完全不修改任何第三方 App、不碰游戏内存，支持所有 OpenAI 兼容接口（**DeepSeek、Gemini、硅基流动、OpenAI、本地 Ollama**），无第三方中转服务器。

---

## 3 步快速上手

1. 从 [Releases](../../releases) 下载最新 `.apk` 安装到 Android 手机（或按下方说明自行打包）。
2. 打开 **KotoFloat**：
   - 开启 **悬浮窗权限** 与 **通知权限**；
   - **无需密钥**时，保留「纯离线 0 Key 免费」，点「下载日语和中文语言包」。如果下载中断，检查网络能否访问 Google ML Kit，点「重试下载」只补齐缺少的语言包。
   - **使用云端 AI** 时，点「AI 增强」→「智谱 GLM（免费模型）」，直接选择 `glm-4.7-flash` 或 `glm-4-flash-250414`，填写[智谱 API Key](https://bigmodel.cn/usercenter/proj-mgmt/apikeys) 后点「测试连接」。无需先拉取列表。可在[官方价格表](https://docs.bigmodel.cn/cn/guide/start/pricing)确认费用。
3. 点击 **「启动悬浮翻译器」** 并同意系统屏幕捕获授权，然后切到 **GRAVITY** 或任意日文 App：
   - 点 **「框选」** 拖动框住聊天区域；
   - 点 **「▶ 实时监控」** 开始自动实时翻译；
   - 想回复时点 **「💬 回复」**，打中文一键生成地道日语并复制发送！

---

## 本地编译打包

### Windows 一键编译
```powershell
.\build-local.ps1
```

### 标准 Gradle 编译
```bash
./gradlew assembleDebug
```
生成的安装包位置：
`app/build/outputs/apk/debug/app-debug.apk`

---

## 开源协议

本项目基于 [MIT License](./LICENSE) 开源，欢迎提 Issue、PR，如果帮到了你，欢迎点一个 Star ⭐！
