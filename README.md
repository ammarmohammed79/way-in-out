<p align="center">
  <img src="assets/icon.png" alt="Way In Out App Icon" width="128" height="128" />
</p>

<h1 align="center">Way In Out</h1>

<p align="center">
  <strong>Offline Multi-Story Indoor Building Navigator &amp; Smart Exit Path Reverser</strong><br/>
  Log your indoor route once while walking in — get an auto-reversed exit path immediately, and reuse saved routes on every future visit.
</p>

---

## Why Way In Out?

Large hospitals, government complexes, malls, and multi-story office buildings often have confusing corridors, multiple elevators, staircases, and unmarked doors — and zero GPS or cell reception indoors.

**Way In Out** solves two everyday problems completely offline:
1. **Never lose your way out:** Tap turns, elevators, stairs, doors, and landmarks as you walk in. When you arrive, Way In Out automatically generates the **exact mirrored exit route** — reversing step order, flipping **Right &harr; Left** turns, reversing **Up &harr; Down** elevators/stairs, and mirroring landmark sides.
2. **Remember the route on future visits:** Every building and destination is saved locally in your organized library, so next time you visit the building you can follow step-by-step **Go to Destination** directions right from the entrance.

---

## Key Features

- **One-Tap Walking Recorder:** Quickly log straight corridors, left/right turns, U-turns, elevators, stairs, escalators, doors, and visual landmarks (with optional notes and photo thumbnails).
- **Automatic Smart Exit Reversal:** Mirrors turns, floor transitions, and landmark sides with clear explanations.
- **Interactive Multi-Floor Maps:** Live 2D schematic floor plans per floor + vertical **Floor Stack** cross-section showing your current floor and progress.
- **Offline Voice Guidance:** Speaks each step aloud using native Android Text-to-Speech (or Web Speech API in desktop browsers).
- **Saved Buildings Library:** Group multiple destinations under each building, search by building/room/landmark, edit routes anytime, and export/import JSON backups.
- **100% Offline &amp; Zero Permissions:** Works inside basements, elevators, and airplane mode. No internet permission, no trackers, no accounts required.
- **Material Design 3 Light &amp; Dark Themes:** Adapts automatically to your system theme with a quick manual toggle.

---

## Installation

### Option 1: Komi Store (Recommended on Android)
1. Open **Komi Store** on your Android device.
2. Search for **`Way In Out`** (or **`ammarmohammed79/way-in-out`**).
3. Tap **Install latest** — Komi Store will download, verify, and notify you of future releases automatically.

### Option 2: Direct APK Download
1. Go to the [Releases](https://github.com/ammarmohammed79/way-in-out/releases/latest) page.
2. Download `WayInOut-v1.0.0.apk` and install it on Android 7.0+ (API 24+).

### Option 3: Web / Desktop Browser
Open `docs/index.html` locally in any modern browser (completely offline, no server needed).

---

## Building From Source

Requires JDK 11+ and Android SDK (Platform 35 &amp; Build-Tools 35.0.0):

```bash
chmod +x scripts/build-apk.sh
./scripts/build-apk.sh
```

The signed, zipaligned APK is produced at `build/WayInOut-v1.0.0.apk`.

---

## Verification &amp; Security

Every official release on GitHub includes an accompanying `.sha256` digest and APK signing certificate SHA-256 fingerprint on the [Releases](https://github.com/ammarmohammed79/way-in-out/releases/latest) page, verified automatically by **Komi Store**.

---

## License

MIT License — see [LICENSE](LICENSE).
