<div align="center">

# KotoFloat (言葉フロート)

**Free, Open-Source, Ad-Free AI Floating Real-Time Japanese Translator for Android**

[简体中文](./README_CN.md) | **English**

[![Android Build](https://img.shields.io/badge/Platform-Android%208.0%2B-3DDC84?logo=android&logoColor=white)](#)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0-7F52FF?logo=kotlin&logoColor=white)](#)
[![License: MIT](https://img.shields.io/badge/License-MIT-4F46E5.svg)](./LICENSE)

</div>

---

## Why KotoFloat?

Chatting with Japanese friends on **GRAVITY, LINE, Discord**, or playing untranslated **Japanese mobile games** often means switching apps to copy-paste into clunky translators — or paying for ad-filled screen translation apps that still give robotic translations.

**KotoFloat** is a clean, non-invasive floating companion built for real conversations:

- **Zero-Key Offline Free Mode (Out of the Box)**: Built-in **Google ML Kit on-device JP ↔ ZH translation** + common Japanese internet slang glossary — **0 API keys, $0 cost, works offline**.
- **AI Enhanced Mode (Free Tiers & BYOK)**: One-tap presets for **Zhipu GLM-4-Flash (free tier)**, **Doubao / Volcengine Ark**, **SiliconFlow**, **DeepSeek**, **Alibaba DashScope**, **Gemini**, **OpenAI**, and **local Ollama** — complete with **one-tap `/models` discovery**.
- **Live Chat Region Monitoring (JP → ZH)**: Draw a box over the chat feed once. On-device **Google ML Kit Japanese OCR** silently watches for new Japanese messages and only translates when text changes.
- **Tone & Slang Awareness**: Not just literal translation — KotoFloat explains Japanese internet slang (`草`, `w`, `りょ`, `それな`) and nuance (polite keigo vs. casual friend talk).
- **Natural Japanese Quick Reply (ZH → JP)**: Tap `💬 回复` right inside any app, type Chinese, pick a vibe (**Polite / Casual Friend / Cute**), and get a natural Japanese reply ready to paste.
- **Non-Invasive & Privacy-First**: Never modifies third-party apps or touches game memory. Bring Your Own Key (**BYOK**) with any OpenAI-compatible API (**DeepSeek, Gemini, SiliconFlow, OpenAI, or local Ollama**).

---

## Quick Start

1. Download the latest `.apk` from [Releases](../../releases) (or build locally — see below).
2. Open **KotoFloat**, grant **Draw Over Other Apps** and **Notification** permissions.
3. Choose an AI preset (**DeepSeek / Gemini / SiliconFlow / OpenAI / Custom**), paste your API Key, and tap **Test Connection**.
4. Tap **Start Floating Translator**, approve Android's screen capture prompt, and switch to **GRAVITY** or any Japanese app!
5. Tap **框选 (Select Region)** to frame the chat feed, then tap **▶ 实时监控 (Live)** for automatic translation, or **💬 回复 (Reply)** to craft natural Japanese replies.

---

## Build Locally

### Windows (One-Click Script)
```powershell
.\build-local.ps1
```

### Standard Gradle
```bash
./gradlew assembleDebug
```
The output APK will be at:
`app/build/outputs/apk/debug/app-debug.apk`

---

## Tech Stack

- **Kotlin + Jetpack Compose (Material 3)** for the main configuration & playground UI
- **Android `ForegroundService` + `WindowManager`** for rock-solid floating bubble, live subtitle panel, region selector, and focusable reply modal
- **Android `MediaProjection` + Google ML Kit (`text-recognition-japanese`)** for fast, 100% offline on-device Japanese OCR
- **OkHttp + OpenAI-compatible Chat Completions API** for BYOK AI translation
- **GitHub Actions** for automated APK builds and releases

---

## License

MIT License. Free forever — contributions and Stars are warmly welcome!
