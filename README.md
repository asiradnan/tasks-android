# <img src="app/src/main/ic_launcher-playstore.png" alt="Asir Tasks Icon" height="32" align="center"> Asir Tasks

<p align="center">
  <img src="screenshots/phone/dark/01_home_dark.png" alt="Asir Tasks Dark Mode Screenshot" width="250"/>
</p>

## <img src="https://cdn.simpleicons.org/googleplay/414141" alt="Play Store Icon" height="24" align="center"> Live Link

Check out Asir Tasks on Google
Play: [Live on Play Store](https://play.google.com/store/apps/details?id=com.asiradnan.asirtasks)

## Overview

The Android client for Asir Tasks (https://tasks.asiradnan.com), built with Kotlin and Jetpack
Compose. Manage tasks offline-first with a local Room database, quick-add bottom sheet,
swipe-to-complete gestures, and actionable reminders—and sync reliably in the background with the
shared Django REST Framework (DRF) backend whenever you're online.

## Features

- **Offline-First & Reliable Sync:** Local Room database with optimistic-concurrency sync,
  non-cancelling retry queue, and automatic background & foreground sync.
- **Fast Task Capture:** 1-tap Quick-Add bottom sheet with Today/Tomorrow chips, inline search,
  swipe-to-complete, and instant Undo.
- **Organized View:** Automatic grouping into Overdue, Today, Tomorrow, Upcoming, No Date, and
  Completed.
- **Actionable Reminders:** Exact-alarm notifications with inline **Mark Done** & **Snooze 15m**
  actions, deep-linking, and boot/update persistence.
- **Encrypted Authentication:** Android Keystore AES-256-GCM token storage with automatic JWT
  refresh and safe session-expiry handling.
- **Minimalist Light & Dark Modes:** Pure OLED dark mode and crisp monochrome light theme with
  adaptive tablet layouts.

## Tech Stack

- **Language:** Kotlin
- **UI Toolkit:** Jetpack Compose (Material 3)
- **Local Storage:** Room Database & DataStore Preferences
- **Background Work:** WorkManager
- **Networking:** Retrofit & OkHttp (DRF + JWT backend)
- **Min SDK:** 29
- **Target SDK:** 37
- **Build Tool:** Gradle (Kotlin DSL)

## License

This project is open source under the **MIT License**.
