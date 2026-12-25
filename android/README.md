# Walk & Rest (Native Android)

Native Android (Kotlin + Jetpack Compose) version of the Walk & Rest timer.

## Features
- Walk / Rest cycle timer with editable duration (applies to both).
- Overtime counts up after zero (negative count).
- Alarm sound + high-priority notification when time is up (stop from app or notification).
- Ticking ongoing notification showing remaining time while a timer runs.
- Optional **hourly reminder** (toggle in app): fires an alarm + notification every 1 hour from the moment it is enabled (scheduled via `AlarmManager`, rescheduled on boot/time change).
- Run history stored locally on-device (Room). Walk runs count toward daily total. Logs can be deleted.

## Build
Open the `android/` project root in Android Studio, or build from the command line with JDK 21 (full JDK with `jlink`) and Android SDK 35:

```bash
export JAVA_HOME=/usr/lib/jvm/msopenjdk-21-amd64
export ANDROID_HOME=/home/akhadir/.local/share/android-sdk
./gradlew test assembleDebug --no-daemon --no-parallel
# APK: app/build/outputs/apk/debug/app-debug.apk
```

Min SDK 26, target/compile SDK 35.

## Install on a phone (USB debugging)

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Notes
- On Android 13+ the app requests notification permission.
- Exact alarms are used for the hourly reminder when permitted; otherwise an inexact alarm is used.
