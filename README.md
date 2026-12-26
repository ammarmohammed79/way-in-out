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

- **15 Walking Actions &amp; 1-Tap Fast Mode:** Instantly log corridors, left/right/slight/U-turns, elevators, stairs, escalators, ramps, doors, security gates, reception desks, and landmarks with a single tap (long-press any tile for full details).
- **Hardware-Fused Step Counter:** Uses Android `TYPE_STEP_DETECTOR` with automatic `TYPE_LINEAR_ACCELERATION` / filtered accelerometer fallback, plus real-time step progress and **Haptic Approaching-Turn Alerts** (double-pulse vibration at 85% of recorded steps).
- **Live Compass &amp; Barometer Floor Detector:** Shows live heading (`TYPE_ROTATION_VECTOR` / magnetometer), suggests turns automatically when you rotate ≥ 65°, plots true headings on the 2D floor map, and detects floor changes via barometric pressure (`TYPE_PRESSURE`).
- **Dual Voice Notes (Audio + Text):** Record offline voice audio notes alongside Speech-to-Text dictation — saving **both** the playable audio clip and transcribed text on every step.
- **Quick Car Parking Mode:** Save your parking pillar photo, garage level, and spot in seconds, then reverse the route straight back to your car.
- **Instant Quick Camera:** Snap building entrances and indoor landmarks directly with the native camera (with automatic EXIF orientation fix).
- **Bilingual English &amp; Arabic (`EN / عربي`):** One-tap language switch with full LTR/RTL layout mirroring and bilingual offline voice guidance.
- **Offline QR Code Sharing &amp; `WIO1:` Route Codes:** Generate scannable offline QR codes to share indoor routes with colleagues or visitors without internet.
- **Keep Screen Awake &amp; Live Notification:** Prevents the screen from dimming while navigating and shows the current turn right in the Android notification shade.
- **Automatic Smart Exit Reversal &amp; Interactive Floor Maps:** Mirrors turns, floor transitions, and landmark sides, with live 2D floor plans and a vertical **Floor Stack** view.
- **100% Offline &amp; Private:** Works inside basements, elevators, and airplane mode. No internet permission, no trackers, no accounts required.

---

## Installation

### Option 1: Komi Store (Recommended on Android)
1. Open **Komi Store** on your Android device.
2. Search for **`Way In Out`** (or **`ammarmohammed79/way-in-out`**).
3. Tap **Install latest** — Komi Store will download, verify, and notify you of future releases automatically using our permanent signing key.

### Option 2: Direct APK Download
1. Go to the [Releases](https://github.com/ammarmohammed79/way-in-out/releases/latest) page.
2. Download `WayInOut-v2.0.1.apk` and install it on Android 7.0+ (API 24+).

### Option 3: Web / Desktop Browser
Open `docs/index.html` locally in any modern browser (completely offline, no server needed).

---

## Building From Source

Requires JDK 11+ and Android SDK (Platform 35 &amp; Build-Tools 35.0.0):

```bash
chmod +x scripts/build-apk.sh
./scripts/build-apk.sh build/WayInOut-v2.0.1.apk
```

The signed, zipaligned APK is produced at `build/WayInOut-v2.0.1.apk`.

---

## Verification &amp; Security

Every official release on GitHub includes an accompanying `.sha256` digest and permanent APK signing certificate SHA-256 fingerprint (`de4e5876e99ccd2476eb6c0ad9821adce2df799d99c2a57f91dc865d67eb8511`) on the [Releases](https://github.com/ammarmohammed79/way-in-out/releases/latest) page, verified automatically by **Komi Store**.

---

## License

MIT License — see [LICENSE](LICENSE).
