# DropMarkup Android

DropMarkup is a native Android visual website editor prototype implemented with Kotlin and XML layouts. Editable projects are stored locally. The Build Site action generates a self-contained static website folder and ZIP archive.

## Project requirements

- Android Studio with Android Gradle Plugin 8.7.3 support
- JDK 17
- Android SDK Platform 35
- Kotlin 2.0.21
- Gradle 8.9 (the Gradle distribution configured for this project)

## Build

Open this folder in Android Studio, allow Gradle sync to finish, then select **Build > Build Bundle(s) / APK(s) > Build APK(s)**.

Or, in an environment with Gradle and Android SDK configured:

```bash
gradle --no-daemon :app:assembleDebug
```

Debug APK output:

```text
app/build/outputs/apk/debug/app-debug.apk
```

This delivery includes source and build configuration. The current execution environment did not have an Android SDK or Gradle installation and had no network access, so an APK could not be compiled or emulator-tested here. Do not treat source-level checks as a successful Android build.

## Implemented foundation

- Native Kotlin + XML app shell with Home, Projects and Settings.
- Local JSON project persistence.
- Mobile and desktop canvases with independent element lists.
- Canvas text, image, shape, button and carousel elements.
- Dragging, bottom-right resizing, rotation controls, duplication and visibility per device.
- Text styling, imported font files, text gradients and optional selected-text gradient range.
- Background solid, up-to-four-color gradient, RGB gradient and circular source lighting controls.
- Website animation presets and duration control.
- Button actions: URL, section scroll, popup, close popup, back, email and download URL.
- Twelve carousel style choices with touch/arrow navigation in exported websites.
- Live WebView preview with Auto, Mobile and Desktop viewport controls.
- Website-only ZIP export, asset copying and artifact listing/sharing.
- Native motion adaptations documented in `docs/ANIMATION_SKILLS_INTEGRATION.md`.

## Important limitations

This is an initial working source delivery, not a claim that every item in the original wish list is production-complete. In particular, full multi-page site authoring, timeline/keyframe editing, precise crop tools, complete layer locking/visibility controls, full carousel-library integrations (Swiper/Embla/Splide), browser/device QA and a signed release APK remain future work. The current carousel engine is self-contained vanilla JavaScript rather than bundling all three external carousel libraries.

Always build and test on an Android SDK-equipped machine before installing or distributing the APK.

## Generate a Gradle wrapper on your machine

After installing Gradle 8.9 and syncing the project once, run:

```bash
gradle wrapper --gradle-version 8.9 --distribution-type bin
```

This creates the standard `gradlew` launcher and wrapper JAR locally.


## Latest build fix
Fixed EditorActivity button callback argument ordering that caused Kotlin compilation errors in GitHub Actions. Use `.github/workflows/android-apk.yml` for the debug APK workflow.
