# TIERLY

**A free, offline-first Android tier list maker.**

TIERLY is a native Android app for creating, editing, organizing, and exporting tier lists. No account, subscription, watermark, or artificial item limits.

## Product direction

- Native Android UI built with Kotlin and Jetpack Compose.
- One UI 9 × iOS-inspired visual language, plus a complete Classic theme.
- Russian and English localization.
- Local-first storage; core editing works offline.
- Customizable tiers, colors, images, drag-and-drop ordering, undo/redo, and autosave.
- Export tier lists as PNG or JPEG without watermarks.
- Templates, duplication, and a local library.

## Tech stack

Kotlin · Jetpack Compose · Material 3 · Room · Coroutines/Flow · Coil · MVVM

## Build

Open the project in Android Studio (JDK 17, Android SDK 36) and run the `app` configuration.

A GitHub Actions workflow builds the debug APK on pushes and pull requests. APKs are uploaded as workflow artifacts.

## Status

Early development. Features will be added incrementally and verified through CI before being described as complete.

## License

TBD.
