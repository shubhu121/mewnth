# Mewnth

An illustrated calendar for Android and iOS, with home screen widgets.

- `shared`: Kotlin Multiplatform library with the app's logic and Compose UI.
- `androidApp`: Android application and Glance widgets.
- `iosApp`: iOS application and WidgetKit extension.

## Build

Android needs JDK 21 and the Android SDK (platform 37):

```
./gradlew :androidApp:assembleRelease
```
