<p align="center">
  <img src="./app/src/main/ic_launcher-playstore.png" width="120" alt="Gymuu Logo" />
</p>

<h1 align="center">Gymuu</h1>

<p align="center">
  A minimal, offline-first gym workout tracker built with Jetpack Compose.
  <br />
  Create routines, organize workout days, choose exercises, and track sets, reps, weight, rest, and notes.
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Platform-Android-3DDC84?logo=android&logoColor=white" alt="Platform" />
  <img src="https://img.shields.io/badge/Version-1.3.0-blue" alt="Version" />
  <img src="https://img.shields.io/badge/Min_SDK-26_(Oreo)-blue" alt="Min SDK" />
  <img src="https://img.shields.io/badge/Kotlin-2.5.0-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin" />
  <img src="https://img.shields.io/badge/Jetpack_Compose-Material_3-4285F4?logo=jetpackcompose&logoColor=white" alt="Compose" />
  <img src="https://img.shields.io/badge/License-Unlicensed-lightgrey" alt="License" />
</p>

---

## Features

### Exercise Media Previews
- **Built-in exercise demos** - bundled exercise records include remote GIF URLs for visual previews.
- **Coil 3 loading** - renders GIFs with `AnimatedImageDecoder` on API 28+ (`GifDecoder` fallback on older versions) and generates video frame thumbnails.
- **Video playback** - custom video attachments and links play with Media3 ExoPlayer and support fullscreen viewing.
- **Smart image caching** - a shared Coil image loader uses memory caching (up to 25% of app memory) plus a 256 MB disk cache to reduce repeat network loading.
- **Graceful fallback** - missing or failed media shows a simple exercise placeholder.

<table align="center">
  <tr>
    <td><img src="./docs/images/img1.png" width="220"/></td>
    <td><img src="./docs/images/img2.png" width="220"/></td>
  </tr>
</table>

### Routine Management
- **Create and manage routines** - add, rename, delete, export, and import routines from the routine list.
- **Multi-day workouts** - each routine can contain multiple workout days with swipe paging and previous/next controls.
- **Day controls** - add, rename, or remove workout days while staying inside the active routine.
- **Navigation drawer** - switch routines, jump to routine management, open **Settings**, and view the installed app version.

<p align="center">
  <img src="./docs/images/img3.png" width="220" alt="RoutineImage" />
</p>

### Workout Tracking
- **Sets, reps, and weight** - track each set with editable reps and weight fields.
- **Set completion** - check off completed sets as you train.
- **Rest timer** - completing a set can start a rest countdown. Gymuu restores pending timers after reboot and lets you customize vibration intensity, pattern, repeat count, and vibrate-until-confirmed alerts in **Settings** (which also surfaces notification and exact-alarm permission shortcuts when disabled). Android may delay alerts when exact alarms or notifications are restricted.
- **Notes** - store per-exercise notes for cues, setup details, or reminders.
- **Exercise ordering** - move exercises up or down, delete individual exercises, or swap them for another exercise.
- **Bulk actions** - select multiple exercises to copy, cut, paste, or delete across workout days.
  A cut keeps the original rows saved until you paste. Moving keeps completed sets. Copying gives you fresh, unchecked sets.

### Exercise Library
- **1,500 built-in exercises** - after the workout screen opens, Gymuu reads the bundled JSON and prepares search results in the background.
- **Search** - find exercises by name, body part, equipment, target muscle, or secondary muscle.
- **Category filters** - browse All, Custom, Chest, Back, Legs/Glutes, Biceps, Triceps, Shoulders, and Core.
- **Exercise details** - view body parts, equipment, target muscles, secondary muscles, and instructions for built-in exercises.
- **Custom exercises** - create, edit, and delete your own exercises with name, set count, reps, rest defaults, and optional media.
- **Add or swap** - tap the floating white + in the workout to add exercises. A row's swap action opens the same picker.
- **Local or linked media** - attach a remote `http(s)` link or choose an image, GIF or video using Photos or a compatible file manager. Gymuu keeps a private copy of picked files when you confirm.

<table align="center">
  <tr>
    <td><img src="./docs/images/img4.png" width="220"/></td>
    <td><img src="./docs/images/img5.png" width="220"/></td>
  </tr>
</table>

Category filters are applied to the bundled exercise JSON like this:

| Selected category | Exercise JSON match |
|---|---|
| **All** | Shows every matching built-in exercise, with unmatched categories grouped under Other. |
| **Custom** | Shows local custom exercises only; custom search matches the custom exercise name. |
| **Chest** | `bodyParts` contains `chest`, or `targetMuscles` contains `pectorals`, or `secondaryMuscles` contains `chest`. |
| **Back** | `bodyParts` contains `back`, or `targetMuscles` contains `lats`, `upper back`, or `spine`. |
| **Legs/Glutes** | `bodyParts` contains `upper legs` or `lower legs`, or `targetMuscles` contains `glutes`, `quads`, `hamstrings`, `calves`, or `abductors`. |
| **Biceps** | `targetMuscles` or `secondaryMuscles` contains `biceps`. |
| **Triceps** | `targetMuscles` or `secondaryMuscles` contains `triceps`. |
| **Shoulders** | `bodyParts` contains `shoulders`, or `targetMuscles` contains `delts`, or `secondaryMuscles` contains `shoulders`. |
| **Core** | `bodyParts` contains `waist`, or `targetMuscles` contains `abs`, or `secondaryMuscles` contains `core` or `obliques`. |


### Data and Backup
- **Offline-first workout data** - routines and custom exercises are stored locally with SharedPreferences.
- **Bundled exercise metadata** - the core exercise library ships with the app; only remote GIF previews need network access.
- **Versioned backups** - export all routines, custom exercises and their media as a single `.gymuu` archive.
- **File managers** - in Manage routines, tap Import and select a compatible file manager such as ZArchiver. You can also open a `.gymuu` file or share it to Gymuu and confirm the import. If another app opens it as a ZIP, use Share or Import instead. Android controls which installed apps appear and where exports can be saved.
- **Merge imports** - imported routines are added alongside existing routines, while duplicate custom exercises are deduplicated by content signature.
- **Backup format** - import a complete `.gymuu` archive with all referenced local attachments. Plain JSON imports are unsupported.
- **Recovery** - if Gymuu cannot read saved workouts, check your storage and app version first. Restore backup replaces the unreadable workouts only after confirmation and a successful save. The original data stays in private storage and cannot be edited in the app.
- **Backup limits** - up to 4,096 attachments, 64 MiB per file, 512 MiB of media in total, 8 MiB of workout JSON and 1 MiB of manifest JSON. Make sure there is room for both a temporary archive and the restored media.

<p align="center">
  <img src="./docs/images/img6.png" width="220" alt="RoutineImage" />
</p>

---

## Key Design Decisions

| Decision | Rationale |
|---|---|
| **Single-activity, Compose-only UI** | Navigation Compose handles the app flow without fragments. |
| **SharedPreferences storage** | Keeps the app lightweight with no database dependency; `PersistedAppState` provides a versioned JSON format. |
| **Bundled exercise JSON** | The exercise library is available without a live API and is parsed in the background and cached in memory after the workout screen opens. |
| **Coil 3 & Media3** | Coil 3 handles GIF rendering, video thumbnails, and a shared 256 MB disk cache; Media3 ExoPlayer plays custom exercise videos. |
| **Compact adaptive layout** | Uses native Android density and font scaling with compact `dp`/`sp` dimensions and `Typography` defaults, keeping `48.dp` touch targets and stacking set rows on narrow screens. |
| **Portable backups** | A `.gymuu` archive carries the routine state and the picked media, so an import keeps working on another device. |

---

## Getting Started

### Prerequisites

- **Android Studio**
- **JDK 21** for the Gradle daemon
- **Android SDK** with API 37.2 installed

### Build & Run

```bash
# Clone the repository
git clone https://github.com/JitishxD/gymuu.git
cd gymuu

# Build a debug APK
./gradlew assembleDebug

# Install on a connected device/emulator
./gradlew installDebug
```

On Windows, use `.\gradlew.bat assembleDebug` and `.\gradlew.bat installDebug`.

You can also open the project in Android Studio and click **Run**.

### Release Build

The release build enables R8 code and resource shrinking with Android's default keep rules.

```bash
./gradlew assembleRelease
```

Configure signing in Android Studio or in `app/build.gradle.kts` before producing a distributable signed APK.

---

## Screens

| Screen | Description |
|---|---|
| **Routine Launch** | Opens the last saved workout day when available, falling back to the first routine day. |
| **Routine List** | Manage routines, create new routines, and export/import `.gymuu` backups. |
| **Workout Day** | Main workout view with day paging, routine drawer navigation, exercise cards, set tracking, rest timer, notes, and bulk actions. |
| **Select Exercise** | Browse, search, filter, add, swap, and manage custom exercises. |
| **Settings** | Configure rest timer vibration intensity, pattern, repeats, vibrate-until-confirmed alerts, and notification/exact-alarm permissions. |

---

## Contributing

1. Fork the repository
2. Create a feature branch (`git checkout -b feature/awesome-feature`)
3. Commit your changes (`git commit -m 'feat: add awesome feature'`)
4. Push to the branch (`git push origin feature/awesome-feature`)
5. Open a Pull Request

---

## License

This project is currently unlicensed. All rights reserved by the author.

---

<p align="center">
  Made with care by <a href="https://github.com/JitishxD">Jitish</a>
</p>
