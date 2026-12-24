<div align="center">

# AMC A-List Personal Tracker

**A native Android app for tracking AMC A-List movie visits, and what the membership is really saving you.**

[![CI](https://github.com/JaswanthKS/AMC-Alist-Personal-Tracker/actions/workflows/ci.yml/badge.svg)](https://github.com/JaswanthKS/AMC-Alist-Personal-Tracker/actions/workflows/ci.yml)
[![Latest release](https://img.shields.io/github/v/release/JaswanthKS/AMC-Alist-Personal-Tracker?style=flat-square)](https://github.com/JaswanthKS/AMC-Alist-Personal-Tracker/releases/latest)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue?style=flat-square)](LICENSE)
![Platform](https://img.shields.io/badge/platform-Android%208.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.0-7F52FF?style=flat-square&logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)

</div>

> **Unofficial personal project.** Not affiliated with, endorsed by, or sponsored by AMC Theatres. Movie data and posters come from [TMDB](https://www.themoviedb.org/).

## Overview

[Android build](app/build.gradle.kts) · **1.7.0** (code 22) · [Development changes](CHANGELOG.md) · [Architecture](docs/ARCHITECTURE.md)

Built as a personal replacement for an Excel tracker. Log every visit, see how much the membership has paid for itself, and look back on your year in movies. Sign in with Google or an email and your data syncs to your own private cloud account, so it follows you across phones and works offline.

## Contents

- [Features](#features)
- [Looks](#looks)
- [Tech stack](#tech-stack)
- [Getting started](#getting-started)
- [Release build](#release-build)
- [Data and privacy](#data-and-privacy)
- [Project layout](#project-layout)
- [Contributing](#contributing)
- [License](#license)

## Features

### Logging
- **Movie log**: date, showtime, theater, screen, format, language, 3D, notes, swag and rating for every visit, with search and filters.
- **Smart title search**: suggestions come from your own history first, then from every film TMDB knows, with poster and year.
- **Full-screen log form**: pick date, showtime, theater, format, language, A-List type and swag with a tap, and see the total as you type. Your most-used formats and languages show as chips with the rest one tap away, swag takes several items at once, and the rarely changed sections fold away.
- **Add-your-own options**: theaters, formats, languages and swag lists grow as you use them, and the Lists tab shows one list at a time with how often each item is used.
- **Booked visits**: tickets logged ahead are marked Booked in the log until the showtime passes.
- **Duplicate check**: saving the same movie on the same day and showtime twice asks first.
- **Filters**: a bottom sheet of filter chips for rating, year, format, language, ticket type (A-List / Gift card / Voucher / Paid), 3D and rewatched movies.
- **This A-List week**: tickets used of the weekly four, counted Friday to Thursday the way AMC does, booked ones included.
- **Welcome for new accounts**: add your AMC theaters and your plan's price and charge day; new accounts start with AMC's formats, not anyone else's lists.
- **Other theaters**: visits outside A-List are tracked separately and never counted in A-List savings.
- **Ratings**: 1–5 stars, saved to your account and in backups.
- **Concessions**: itemised food and drink spend per visit, and how you paid.

### Stats
- **Savings**: A-List value vs. membership cost, value per $1, and whether each month paid for itself.
- **Five pages**: Overview, Money, Places, Habits and Films, so nothing is buried in one long scroll. Tapping Stats again scrolls back to the top.
- **Breakdowns**: theaters, formats, languages, screens, average ticket by format, and a monthly heatmap.
- **Habits and records**: streaks counted in A-List weeks (Friday to Thursday), busiest days, multi-movie days, year vs. year, and per-film stats.
- **Ties**: when several movies, days or months share a record, the newest shows with "+N more", and a tap lists them all.
- **Tap to see the movies**: tiles, bars, months and milestones open a list of the visits behind them, and each visit opens its movie page; back returns to the same spot.
- **Membership**: payments added automatically each month, with an editable current price that never changes past entries.

### Sharing and extras
- **Rewind**: any month or year in review, a full-screen story of your year, and a recap you can share as an image.
- **Ticket stub**: shareable high-resolution card for any visit, in three styles (Classic, Poster, Paper).
- **Movie detail**: poster, cast, rating and overview from TMDB, with a fade taken from the poster's colors on every look.
- **Watchlist**: search TMDB, add movies, get release reminders, and convert a title into a logged visit.
- **Ticket alerts**: set when a watchlist movie's tickets go on sale, or paste an announcement, and get a notification the evening before, 15 minutes before, and when sales open. Standard screens can have their own time.
- **Reminders**: a "How was it?" notification after a booked show (showtime + ads + the movie's length), and a Wednesday reminder when the A-List week has no movie yet. Both can be turned off in Settings.
- **Home screen widget**: this month's visits and savings at a glance.
- **Backup and sync**: JSON backup and restore, styled Excel export, duplicate finder, and Google or email sign-in with automatic cloud sync (Firestore) and safeguards against bulk deletes.

## Looks

Choose **Light** or **Black** in Settings → Look. Black is a true-black page for OLED screens. Both can take their colors from your wallpaper on Android 12 and later.

<!--
## Screenshots
Add images to docs/screenshots and list them here, for example:
<p>
  <img src="docs/screenshots/log.png" width="22%" alt="Movie log" />
  <img src="docs/screenshots/stats.png" width="22%" alt="Stats" />
  <img src="docs/screenshots/rewind.png" width="22%" alt="Rewind" />
  <img src="docs/screenshots/movie.png" width="22%" alt="Movie page" />
</p>
-->

## Tech stack

| Area | Choice |
| --- | --- |
| Language | Kotlin 2.0 |
| UI | Jetpack Compose, Material 3 |
| Storage | Room (on device) |
| Sync | Firebase Authentication (Google, or email and password) and Firestore |
| Background work | WorkManager (release, rating and streak reminders), AlarmManager (ticket alerts) |
| Images | Coil |
| Movie data | TMDB API |
| SDK | Min 26 (Android 8.0), target 36 |

## Getting started

**Requirements:** Android Studio with JDK 17, a device or emulator running Android 8.0+, a free [TMDB](https://www.themoviedb.org/settings/api) read access token and a Firebase project of your own.

1. Clone the repository and open the folder in Android Studio. Let Gradle sync.
2. Add your TMDB token to `local.properties` (git-ignored; it is built into the app at compile time):
   ```properties
   TMDB_TOKEN=your_tmdb_v4_read_access_token
   ```
3. In the [Firebase console](https://console.firebase.google.com/), create a project, add two Android apps (`com.alisttracker` and `com.alisttracker.dev`), enable **Google** and **Email/Password** sign-in and **Firestore**, and download `google-services.json` into `app/` (git-ignored). Add your debug keystore's SHA-1 to the apps so sign-in works.
4. Run the `app` configuration on a device or emulator.

The debug build installs as **A-List DEV** (`com.alisttracker.dev`) with its own data, so it never touches your real app.

### Tests

```bash
./gradlew testDebugUnitTest
```

CI runs the tests and builds a debug APK on every push to `main` and `feature/**` branches, and on pull requests.

## Release build

Create a keystore and a `keystore.properties` file in the project root (both are git-ignored):

```properties
storeFile=../upload-keystore.jks
storePassword=...
keyAlias=upload
keyPassword=...
```

Select the `release` build variant, then choose **Build → Generate App Bundles or APKs → Generate Bundles**. The signed bundle is written to `app/build/outputs/bundle/release/`.

## Data and privacy

Data is stored on the device (Room) and mirrored to Firestore under `users/{uid}/alist_*`. Use rules that restrict `users/{uid}/**` to that user:

```
rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {
    match /users/{uid}/{document=**} {
      allow read, write: if request.auth != null && request.auth.uid == uid;
    }
  }
}
```

See [PRIVACY.md](PRIVACY.md) for what the app collects.

## Project layout

A short tour of the code is in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md). Release history is in [CHANGELOG.md](CHANGELOG.md).

## Contributing

This is a personal project, but issues and suggestions are welcome. See [CONTRIBUTING.md](CONTRIBUTING.md) for setup, workflow and code style. Security problems go to [SECURITY.md](SECURITY.md), not public issues.

## License

Released under the [MIT License](LICENSE).

This product uses the TMDB API but is not endorsed or certified by TMDB.
