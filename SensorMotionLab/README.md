# Sensor Motion Lab

Native Android sensor diagnostics for devices exposing an accelerometer and magnetometer. Estimates roll, pitch and magnetic heading with Android SensorManager.

## Important limitation

This app does **not** create a physical gyroscope, register a system-wide virtual sensor, inject motion into other apps, or make PUBG Mobile detect gyroscope input. A normal third-party Android app cannot add a replacement sensor to the system sensor HAL without privileged/system support. This is a standalone diagnostic companion.

## Build APK

The project is stored in the `SensorMotionLab/` folder of the `sensor-motion-lab` branch of the connected `widget` repository. The existing `main` branch is kept separate.

1. Open the repository on GitHub.
2. Select branch `sensor-motion-lab`.
3. Open **Actions** and select **Build Sensor Motion Lab APK**.
4. Wait for the workflow to finish successfully.
5. Download artifact `SensorMotionLab-debug-apk`, extract it, then install `app-debug.apk`.

## Features

- Live accelerometer and magnetometer availability.
- Smoothed roll, pitch and magnetic heading estimates.
- Time-based low-pass filtering to keep the visual response steady across sensor update rates.
- Sensitivity adjustment with a conservative smooth-response default (0.90x).
- Session-only neutral-position calibration.
- No network permission and no telemetry.

The smooth response is inspired by the calm feel of iPhone motion interfaces; it is not an iPhone sensor profile or a gyroscope replacement.

## Technical details

- Minimum Android API 26; compile/target SDK 35.
- JDK 17; Gradle 8.9.
- Android Gradle Plugin 8.7.3; Kotlin 2.0.21.
