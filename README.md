# TIERLY

An offline-first tier list maker for Android.

## Visual system
- Flutter UI rendered by Impeller.
- Custom GLSL fragment shader for animated aurora backgrounds.
- Glass surfaces, blur, layered gradients, and motion.
- Custom tier editor with drag and drop.
- Local board storage with migration from the previous Android build.
- Image import, board backup, and image sharing.

## Build
Install Flutter stable, then run \`flutter pub get\` and \`flutter run\`.
CI generates the Android platform, runs analysis and tests, then builds a versioned debug APK.

Current rebuild test version: **0.0.4**.
