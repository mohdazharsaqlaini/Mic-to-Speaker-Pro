# 🎙️ Mic to Speaker Pro

A real-time, low-latency **Microphone-to-Speaker** Android application built in **Kotlin**. Route live audio from your phone microphone, wired headset, or USB mic directly to external speakers with studio-grade DSP effects, background music mixing, and lock-screen background execution.

---

## ✨ Key Features

- **⚡ Low-Latency Live Audio Engine:** Powered by `AudioRecord` and `AudioTrack` at 48kHz PCM for crisp, real-time voice routing.
- **🎛️ Live Session Studio:**
  - Real-time **Session Timer** (`00:00:00`) and 19-bar **Animated Waveform Visualizer**.
  - **Voice Changer:** Switch live between *Normal*, *Deep Bass*, *High Pitch*, and *Robot* effects.
  - **Echo / Reverb Effect:** Real-time circular delay buffer with adjustable **Delay (50ms – 500ms)** and **Echo Level**.
  - **Background Music / Karaoke Mixer:** Pick any local audio track, control playback and volume independently while speaking, or remove the track with one tap.
- **🛡️ Smart Audio Protection:**
  - **Mic Gain Control:** Adjustable amplification from `0.3x` to `3.0x`.
  - **Noise Reduction:** Adaptive noise gate + hardware `NoiseSuppressor` (*Off*, *Normal*, *Strong*).
  - **Feedback Guard:** Hardware `AcousticEchoCanceler` + high-frequency damping to prevent speaker howling/whistling.
- **💾 Auto-Recording & Library Manager:**
  - Toggleable **Auto-Record Sessions** in Settings (saves sessions locally as `.wav`).
  - Built-in **Recordings Player** with interactive seekbar scrubbing, `-5s` / `+5s` skip controls, Rename, Share, and Export to `Music/MicToSpeakerPro`.
- **🔒 Background & Lock-Screen Service:** Runs continuously via a Foreground Service with `PARTIAL_WAKE_LOCK` and lock-screen notification controls (*Mute* / *Stop*).
- **🎨 Personalization & Privacy:**
  - **Themes:** Supports *Dark*, *Light*, and *System* themes.
  - **Languages:** Full localization in **English** and **हिन्दी (Hindi)**.
  - **100% Offline & Private:** All audio processing happens on-device; nothing is ever uploaded to any server.

---

## 📥 Download & Install

1. Go to the **[Releases](https://github.com/mohdazharsaqlaini/Mic-to-Speaker-Pro/releases)** section of this repository.
2. Download the latest **`Mic-to-Speaker-Pro-v1.0.apk`**.
3. Open the downloaded file on your Android device and allow **"Install from unknown sources"** if prompted.

---

## 🛠️ Tech Stack

- **Language:** Kotlin
- **Audio APIs:** Android `AudioRecord`, `AudioTrack`, `NoiseSuppressor`, `AcousticEchoCanceler`, `AudioDeviceCallback`
- **Architecture:** Foreground Service (`FOREGROUND_SERVICE_TYPE_MICROPHONE`), Custom PCM DSP Pipeline, Material 3 (`DayNight`)

---

## 📄 License

This project is open-source and available under the [MIT License](LICENSE).
