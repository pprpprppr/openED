<div align="center">
  <img src="desktop/src/main/resources/icon.png" alt="openED Logo" width="88" />
  <h1>openED</h1>
  <p><strong>Local-first, Bring-Your-Own-Key (BYOK) AI study &amp; certification mock-exam app for Android &amp; Desktop.</strong></p>
  <p>Generate structured courses, flashcards, code-prep drills, and timed practice tests using Gemini, OpenRouter, Claude, OpenAI, or local Ollama — with zero subscriptions and full offline storage.</p>

  <p>
    <a href="https://github.com/pprpprppr/openED/releases/latest">
      <img src="https://img.shields.io/github/v/release/pprpprppr/openED?label=Download%20APK&color=2ea44f" alt="Latest Release" />
    </a>
    <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3DDC84" alt="Android Min SDK 26" />
    <a href="https://github.com/pprpprppr/openED/actions/workflows/android-ci.yml">
      <img src="https://github.com/pprpprppr/openED/actions/workflows/android-ci.yml/badge.svg" alt="Build Status" />
    </a>
    <a href="LICENSE">
      <img src="https://img.shields.io/github/license/pprpprppr/openED" alt="License" />
    </a>
  </p>

  <p>
    <a href="#quick-start">Download APK</a> •
    <a href="#key-features">Features</a> •
    <a href="#tech-stack">Tech Stack</a> •
    <a href="#build-from-source">Build from Source</a>
  </p>
</div>

---

## Why openED?

* **No Subscriptions (BYOK):** Connect your own Gemini, OpenRouter, Claude, OpenAI, or local Ollama API key—including free-tier models—and pay only what you use, with optional monthly spend warnings.
* **Offline-First & Private:** Courses, notes, flashcards, quiz history, and mistake logs stay locally in an on-device SQLite database (Room on Android, JDBC SQLite on Desktop) with optional Google Drive backup.
* **Built for Real Studying:** Native Markdown and 2D LaTeX rendering, bi-directional `[[WikiLinks]]`, SSE streaming, chunked TTS audio, pauseable mock tests with scratchpad and exports, and spaced-repetition mistake reviews.

---

## Quick Start

1. **Install the app:** Download the latest signed **Android APK** (`app-release.apk`)—or the **Linux `.deb`** / **Windows `.exe`** desktop installer—from [GitHub Releases](https://github.com/pprpprppr/openED/releases/latest).
2. **Add an API key:** Open **Settings**, pick a provider, and paste a key from [Google AI Studio](https://aistudio.google.com/) (free tier available), [OpenRouter](https://openrouter.ai/keys), [Anthropic Console](https://console.anthropic.com/), [OpenAI Platform](https://platform.openai.com/), or point to a local [Ollama](https://ollama.com/) endpoint.
3. **Start studying:** Run a diagnostic interview to generate your first course, launch a timed certification mock exam, or start a Code Prep practice set.

---

## Key Features

* **AI Learning:** Diagnostic interviews tailor beginner-to-advanced curricula, streamed live via SSE with contextual edits, revision history, Socratic Q&A, and 13 subject tutor personas.
* **Exam Prep & Code Prep:** Timed mock tests with pause/resume, custom question counts, scratchpad, font scaling, focused missed/flagged drills, daily SM-2 mistake review, code-prep reference diffs, and standalone HTML/Anki CSV exports.
* **Knowledge Base & Study Tooling:** Bi-directional `[[WikiLinks]]` with an interactive 2D knowledge graph, native Markdown/GFM, 2D LaTeX math and `\ce{...}` chemistry rendering, diagrams/charts, syntax-highlighted code blocks, and chunked TTS audio playback.
* **Storage & Sync:** 100% local SQLite storage with full-text search, portable ZIP backups (excluding API keys), Obsidian/Anki exports, and optional Google Drive or SAF folder sync.

---

## Privacy & Security

* **On-device keys only:** API keys stay on your device (AES-256-GCM via Android Keystore on Android) and are sent directly over TLS only to the AI provider you select.
* **Zero telemetry:** No analytics SDKs, ads, accounts, or third-party backend servers. See [PRIVACY.md](PRIVACY.md) and [SECURITY.md](SECURITY.md) for details.

---

## Tech Stack

* **Language & UI:** Kotlin 2.0, Compose Multiplatform (Jetpack Compose / Material 3 on Android, Compose Desktop with Skia & bundled Inter / JetBrains Mono fonts)
* **Storage & State:** Room SQLite (Android), SQLite JDBC (Desktop), Jetpack DataStore, Kotlin Coroutines & Flow
* **AI & Networking:** OkHttp SSE streaming, `kotlinx.serialization`, multi-provider client (Gemini, OpenRouter, Claude, OpenAI, Ollama / OpenAI-compatible)
* **Platform & CI:** Android Keystore, WorkManager, Google Drive API v3 / SAF, R8 shrinking, GitHub Actions releasing signed `.apk`, `.deb`, and `.exe`

---

## Build from Source

**Prerequisites:** OpenJDK 21 and Android SDK (Compile/Target SDK 36, Min SDK 26).

```bash
git clone https://github.com/pprpprppr/openED.git
cd openED

# Android Debug APK
./gradlew assembleDebug

# Run Android & Desktop unit tests
./gradlew testDebugUnitTest :desktop:test

# Package Desktop installers (Linux .deb / Windows .exe)
./gradlew :desktop:packageDeb
./gradlew :desktop:packageExe
```

See [ARCHITECTURE.md](ARCHITECTURE.md) for module layout (`:shared`, `:app`, `:desktop`) and database design.

---

## Roadmap & Contributing

- [x] Multi-provider BYOK (Gemini, OpenRouter, Claude, OpenAI, Ollama) with live SSE streaming & budget warnings
- [x] Native 2D LaTeX, chemistry, diagrams, charts, `[[WikiLinks]]` graph, and chunked TTS playback
- [x] Pauseable certification mock tests, Code Prep diffs, SM-2 daily mistake review, and HTML/Anki CSV export
- [x] Cross-platform Desktop app (Linux `.deb` & Windows `.exe`) with `Ctrl+K` quick jump and in-app update check
- [ ] Local edge AI inference (MediaPipe GenAI / ONNX Runtime) and offline diagnostic generation

Contributions, bug reports, and feature requests are welcome—see [CONTRIBUTING.md](CONTRIBUTING.md) or open an [Issue](https://github.com/pprpprppr/openED/issues) or Pull Request.

---

Licensed under the [Apache License 2.0](LICENSE).
