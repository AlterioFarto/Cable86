# 📺 Retro TV Simulator for Android

An Android application that transforms an old smartphone, tablet, or Android TV box into a retro television set. It auto-scans local media folders into TV channels, uses continuous broadcast schedule math to simulate live programming, and features CRT-style channel static, station logos, and retro OSD overlays.

---

## ✨ Features

* **Continuous Broadcast Clock:** Calculates live show offsets using `elapsed % schedule_duration` math so channels feel genuinely live without consuming background resources.
* **Dynamic Channel Scanner:** Automatically builds channels and show schedules directly from storage directory structures.
* **Analog CRT Transitions:** Visual channel-switch static noise and customizable random ambient reception glitches.
* **Authentic Overlays:** Temporary top-right OSD channel popup, permanent station watermarks (`logo.png`), and a bottom-centered retro volume bar.
* **Remote-Ready Input:** Key listeners mapped for D-Pad, Volume controls, and 0–9 number keys with a 1.5-second multi-digit buffer.
* **Seeded Commercial Breaks:** Deterministic, seeded random commercial selection between scheduled shows.

---

## 📁 Media Folder Setup

Organize your media files inside the public `Movies/TV` directory on your Android device (`/storage/emulated/0/Movies/TV/`):

```text
Movies/
└── TV/
    ├── 01_Cartoon_Network/
    │   ├── logo.png             <-- Station watermark (Optional)
    │   ├── episode1.mp4
    │   └── episode2.mp4
    ├── 02_Nickelodeon/
    │   ├── logo.png
    │   └── show.mp4
    └── commercials/             <-- Commercial pool (Optional)
        ├── ad1.mp4
        └── ad2.mp4