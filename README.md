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

## Screenshots

<table>
  <tr>
    <td align="center">
      <img src="screenshots/01-guide-exit-path.jpg" alt="Auto-Reversed Exit Guide" width="210" /><br/>
      <sub><strong>Auto-Reversed Exit Guide</strong></sub>
    </td>
    <td align="center">
      <img src="screenshots/02-record-start-route.jpg" alt="Start a Building Route &amp; Park Car" width="210" /><br/>
      <sub><strong>Start Route &amp; Park Car</strong></sub>
    </td>
    <td align="center">
      <img src="screenshots/03-saved-library.jpg" alt="Saved Buildings Library" width="210" /><br/>
      <sub><strong>Saved Buildings Library</strong></sub>
    </td>
    <td align="center">
      <img src="screenshots/04-themes-figma-layouts.jpg" alt="15 Themes &amp; 6 Figma App Layouts" width="210" /><br/>
      <sub><strong>15 Themes &amp; 6 Figma Layouts</strong></sub>
    </td>
  </tr>
</table>

---

## Key Features

- **100% Pure Native Kotlin (Zero WebView):** Built natively in Kotlin with **Material 3 Expressive** UI built on a strict **8-point grid**, **60-30-10 solid tonal surface hierarchy (`L0–L4`)**, **concentric corner radii**, **tabular numerals (`tnum`)**, spring physics, shape-morphing emblems (`Scallop / Squircle / Circle`), Split Buttons (`Next Step | Speak`), customizable **M3E Toolbar + Detached FAB / Liquid Glass Dock**, hardware-accelerated interactive 2D Canvas floor plans, native SQLite database + local disk media storage, and background `WalkingService` foreground service.
- **Glanceable Walk Mode &amp; One-Handed Thumb-Zone Controls:** 1-tap `👁` toggle in Guide (or Settings) switches to a distraction-free walking view with an `80dp` shape-morphing emblem, `30sp` hero direction title, segmented progress track, and `56dp` Split Button (`Next Step | Speak`).
- **Interactive 2D Floor Map (Pinch-Zoom, Pan &amp; Live Heading-Up):** Pinch to zoom (`0.7x–3.6x`), drag to pan, double-tap to reset, and toggle **Heading-Up** live compass rotation with always-upright floor labels.
- **One-Handed Swipe Guide &amp; Barometer Auto-Floor Check:** Swipe left/right on the turn-by-turn card to advance/rewind steps (RTL/LTR-aware), with live barometer floor-shift confirmation on elevators, stairs, escalators, and ramps (plus optional auto-advance).
- **Offline Visual PDF Route Cards:** Export any route as a clean multi-page A4 PDF featuring the building photo, embedded 2D floor schematic, Walk ETA, Step-Free badge, and step-by-step cards with photo thumbnails — shareable offline via WhatsApp, Telegram, or email.
- **Duplicate &amp; Branch Routes + Step-Free Accessibility (`♿`):** Clone any saved route to edit only its final destination steps for another office in the same building, and filter your library for **Step-Free** routes (elevators/ramps with no stairs).
- **Instant No-Preview Camera (Camera2) &amp; Fast Hold-to-Talk Voice:** Optional zero-preview Camera2 snap (&lt;1s with no confirmation screen) right on the walking screen, plus **Hold-to-Talk** instant `.m4a` voice memos and **Auto-Play Voice Notes** in Guide mode.
- **Bilingual Arabic &amp; English Speech-to-Text (STT):** Selectable STT language (`Auto / العربية / English`) works reliably in Arabic even when the app or phone UI is in English — saving **both** playable audio and transcribed text.
- **Volume Buttons Hands-Free Mode &amp; Auto-Advance Guide:** Use Volume Up/Down to snap photos or record voice notes while walking (or Next/Prev step in Guide), and optionally auto-advance steps when live Steps reach 100%.
- **Edit &amp; Reorder Steps + Visual Photo Trail + "Where Am I?" Recalibration:** Tap any logged step to edit or reorder (`▲/▼`), browse a horizontal photo breadcrumb strip in Guide mode, recalibrate instantly with **Where Am I?**, or attach a **+ Quick Note** mid-exit.
- **Rich Saved Route Cards with Translucent Building Photo Backdrop, Archive &amp; Post-Tour Notes:** Every saved building route renders as a detailed interactive Card (floors, steps, ETA, entrance, category, Step-Free badge, and route notes) with an optional **translucent Building Photo card backdrop** that fills the entire card cleanly — plus **Archive / Unarchive**, **Favorites (★)**, **Post-Tour Add Note** right after finishing a route or guided walk, **Parking Timer**, and launcher **App Shortcuts**.
- **Built-in 100% Offline QR Camera Scanner:** Scan and share `WIO1:` route QR codes directly with the built-in Camera2 pure-Kotlin Reed-Solomon QR decoder.
- **Material You Dynamic Color (Android 12+), 6 Figma-Inspired App Layouts &amp; 15 Designer Color Themes:** Sync the entire solid tonal palette automatically with your Android 12+ wallpaper via **Material You Dynamic Color**, or choose from **15 Light/Dark solid themes** (`Coral`, `Ocean`, `Emerald`, `Violet`, `Rose`, `Gold`, `AMOLED`, `Nordic`, `Cyber`, `Matcha`, `Sunset`, `Mocha`, `Blueprint`, `Aurora`, `Swiss Mono`) paired with **6 live-previewed layouts** (**M3 Expressive**, **Figma Bento Grid**, **Figma Liquid Glass**, **Figma Map Cockpit**, **Figma Swiss Minimal**, and **Figma High-Contrast**).
- **60 Interface Languages (with Full 7-Script RTL Support):** Switch the app interface offline across **60 world languages** (English, Arabic, Kurdish Sorani &amp; Kurmanji, Turkish, Persian, Urdu, Hebrew, Pashto, Sindhi, French, Spanish, German, Italian, Portuguese, Russian, Chinese, Japanese, Korean, Hindi, Indonesian, Swahili, and 38+ more) via a searchable instant picker — plus `Auto / Light / Night` mode, Normal/Large text scale, full `.json` Backup &amp; Restore, and 1-tap cleanup of unused media files.
- **Hybrid Vertical-IMU + Hardware Steps Counter, Live Compass &amp; Barometer:** Fuses Android `TYPE_STEP_DETECTOR`/`TYPE_STEP_COUNTER` with gravity-projected vertical IMU, compass heading + auto-turn, and barometric floor detection.
- **100% Offline &amp; Private:** Works inside basements, elevators, and airplane mode. Zero internet permission, zero trackers, no accounts required.

---

## Installation

### Option 1: Komi Store (Recommended on Android)
1. Open **Komi Store** on your Android device.
2. Search for **`Way In Out`** (or **`ammarmohammed79/way-in-out`**).
3. Tap **Install latest** — Komi Store will download, verify, and notify you of future releases automatically using our permanent signing key.

### Option 2: Direct APK Download
1. Go to the [Releases](https://github.com/ammarmohammed79/way-in-out/releases/latest) page.
2. Download `WayInOut-v3.6.2.apk` and install it on Android 7.0+ (API 24+).

---

## Building From Source (100% Native Kotlin)

Requires JDK 11+, Kotlin compiler (`kotlinc` or Gradle), and Android SDK (Platform 35 &amp; Build-Tools 35.0.0):

```bash
chmod +x scripts/build-apk.sh
./scripts/build-apk.sh build/WayInOut-v3.6.2.apk
```

The signed, zipaligned Native Kotlin APK is produced at `build/WayInOut-v3.6.2.apk`.

---

## Verification &amp; Security

Every official release on GitHub includes an accompanying `.sha256` digest and permanent APK signing certificate SHA-256 fingerprint (`de4e5876e99ccd2476eb6c0ad9821adce2df799d99c2a57f91dc865d67eb8511`) on the [Releases](https://github.com/ammarmohammed79/way-in-out/releases/latest) page, verified automatically by **Komi Store**.

---

## License

MIT License — see [LICENSE](LICENSE).
