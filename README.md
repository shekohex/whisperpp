<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="app_icon.svg">
    <img alt="Whisper++ Logo" src="app_icon.svg" width="200">
  </picture>
  <br>
  <b>Whisper++</b>
  <br>
  <i>Seamless speech-to-text integration for Android.</i>
  <br><br>
  <a href="https://github.com/shekohex/whisperpp/releases/latest">
    <img src="https://img.shields.io/github/v/release/shekohex/whisperpp?label=Stable&logo=github&style=for-the-badge&color=green" alt="Stable Release">
  </a>
  <a href="https://github.com/shekohex/whisperpp/releases/tag/nightly">
    <img src="https://img.shields.io/badge/Nightly-Download-blue?logo=github&style=for-the-badge" alt="Nightly Release">
  </a>
</p>

An Android keyboard that turns speech into text in any app, either on the phone or with the cloud speech-to-text provider you choose. In on-device mode nothing is uploaded; in cloud modes audio is only ever sent to your provider.

## Features

- **Telegram-style recording**: hold to talk, slide left to cancel, slide up to lock hands-free, or tap to start (configurable). A live waveform follows your voice.
- **Pauses your music** while recording and resumes it afterwards (can be turned off).
- **On-device transcription**: live text while you speak, with no account and no network once a language is downloaded. See [On-device transcription](#on-device-transcription).
- **Providers**: OpenAI and any OpenAI-compatible API (Groq, self-hosted Whisper ASR webservice, NVIDIA NIM, ...), plus Google Gemini and the cloud speech providers Deepgram, ElevenLabs, Mistral (Voxtral), Soniox, Speechmatics, AssemblyAI, xAI and Cartesia. Add a key, tap **Test connection**, and pull the model list straight from the provider.
- **Realtime transcription**: partial text appears while you speak (OpenAI Realtime, Deepgram, ElevenLabs, Mistral, Soniox, Speechmatics, AssemblyAI, xAI, Cartesia), with an automatic fall back to normal transcription where the provider offers it (Deepgram, ElevenLabs, Mistral and the OpenAI-compatible providers). Soniox, Speechmatics, AssemblyAI, xAI and Cartesia are realtime only.
- **Enhancement**: clean up, punctuate and rewrite the transcript with an LLM (OpenAI-compatible or Gemini). If enhancement fails you still get your raw text.
- **Modes**: bundle language, models, prompt and output behaviour, and assign modes to apps. Switch modes from the keyboard.
- **Dictionary**: word replacements and custom vocabulary. Optional **Auto-Learn** (off by default) proposes new entries from the corrections you make by hand.
- **History and insights**: searchable transcript history (text only, audio kept only if you opt in), time saved, activity and model usage.
- **Privacy first**: API keys are encrypted with the Android Keystore, secure fields and blocked apps are never dictated into, and encrypted backup/restore keeps your settings portable.
- **Material 3** with dynamic color, edge-to-edge, tablet-friendly layouts, TalkBack actions, and Arabic (RTL) localization.

## Installation

1. Download the latest APK from the [Releases](https://github.com/shekohex/whisperpp/releases) page (a [nightly build](https://github.com/shekohex/whisperpp/releases/tag/nightly) is published for every push to `main`).
2. Install the APK (allow "Install from unknown sources").
3. Open **Whisper++**. The first-run guide walks you through enabling the keyboard, selecting it, granting the microphone permission, and choosing on-device transcription or adding a provider.
4. In any text field, switch to Whisper++ and press the mic.

The microphone permission is requested only when you ask for it, either in the first-run guide or the first time you press the mic on the keyboard.

## Configuration

### On-device transcription
Open **More → On-device transcription**, download a language and dictate. It also appears as the **On-device** mode, so you can assign it to particular apps.

- **Phones**: 64-bit ARM (`arm64-v8a`) on Android 7.0 or newer. Other builds install and work with cloud providers, and say that on-device transcription is unavailable.
- **Models**: [TinyASR](https://huggingface.co/TelegramMessenger/TinyASR), downloaded from Hugging Face at a pinned revision and checked by size and SHA-256. Downloads resume, ask before using mobile data, and are left out of Android backup and settings export.
- **Ready when the keyboard opens**: the model is loaded when the keyboard shows and stays in memory until Android needs it back. A loaded model never uses the microphone.
- **Languages**: one language per recording, chosen by you or by Auto-Detect. English words inside Arabic speech are written in Arabic letters.
- **Privacy**: audio is transcribed on the phone. Enhancement uses a cloud model, so it is off unless you turn it on for an on-device mode. Command mode is unavailable in on-device modes, and a failed on-device transcription is never retried in the cloud.

The speech engine is built from source with [`android/native/asr/build.sh`](android/native/asr/build.sh); the built library is committed, so a normal build needs no Rust toolchain or NDK.

### OpenAI
- **Endpoint**: `https://api.openai.com/v1/audio/transcriptions`
- **Model**: for example `whisper-1` or `gpt-4o-transcribe`
- **API key**: your OpenAI secret key.

### Self-hosted (Whisper ASR / NVIDIA NIM / custom)
- **Endpoint**: `https://<YOUR_SERVER>:9000/asr` (or `/v1/audio/transcriptions`)
- **API key**: optional (if required by your proxy).
- **HTTPS is required** for all servers. Plain `http://` is only allowed for local-network servers
  (`localhost`, `10.x.x.x`, `172.16-31.x.x`, `192.168.x.x`, link-local, or `*.local`), e.g. `http://192.168.1.10:9000/asr`.

### Using a gateway (LiteLLM etc.) for realtime
Realtime dictation (text while you speak) works with any OpenAI-compatible gateway that exposes the Realtime API over WebSocket at `/v1/realtime`, for example LiteLLM.
1. Add a **Custom** provider with your gateway as the base URL (`https://litellm.example.com`, `https://litellm.example.com/v1` or `https://host/litellm/v1`; a LAN address such as `http://192.168.1.10:4000` is fine).
2. Add the transcription model exactly as the gateway names it (the `model_name` in your LiteLLM config) and tick **Realtime (WebSocket)** on it. OpenAI's own `whisper-1` and `*-transcribe` models stream without the checkbox.
3. Tap **Test connection**. For a realtime model it also opens the WebSocket and reports whether the key was rejected, the gateway has no `/v1/realtime` (HTTP 404/426), or the session was never confirmed.

The app connects to `wss://<gateway>/v1/realtime?model=<model>&intent=transcription` and uses the current (GA) session format; if the gateway rejects it, it retries once with the older beta format. If realtime fails for any reason, the recording is transcribed normally instead. The **Use realtime transcription when available** switch in Dictation settings turns it off globally.

### Enhancement
Turn on **Enhancement** and pick a text model (OpenAI-compatible or Gemini). Prompts and presets are editable, and each mode can use its own.

## Development & CI/CD

This project uses **Fastlane** and **GitHub Actions** for automated releases.

- **Nightly Builds**: Every push to `main` triggers a nightly release.
- **Official Releases**: Tagged pushes (e.g., `v1.0.0`) generate full releases with automated changelogs.

### Build Locally

```bash
JAVA_HOME="/path/to/jdk-17" ./android/gradlew -p android assembleDebug lintDebug testDebugUnitTest
```

## License

GPLv3 - See [LICENSE](LICENSE) for details.
