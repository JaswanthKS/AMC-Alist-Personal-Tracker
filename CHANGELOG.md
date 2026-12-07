# Changelog

All notable changes to this project are listed here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow the app's `versionName`.

## [1.3.0] - Unreleased

### Added
- **Wallpaper colors** (Settings → Theme, Android 12 and later): Material You colours from your phone's wallpaper on the Dark, Black and Light looks.
- Last-7-days card on the Log: A-List movies used of the weekly limit, and whether this month has paid for itself.

### Changed
- Material 3 Expressive redesign. New cinema-red tonal palette for Dark, Black and Light; bold sans headings.
- Floating toolbar: the chosen tab stretches with its name, with a square + button beside it on the Log.
- Log: connected AMC / Other / Watchlist buttons, a round search bar with a filter button, and visits as ticket stubs in grouped cards. Tags stay tappable to filter.
- Stats: pill tabs, a Total saved card with a wavy return ring, tiles with shaped icons and a wavy bar for the month.
- Rewind: a headline card with a fan of the month's posters, month pills and stat tiles.
- Log a visit: filter chips, A-List / Paid / Gift card / Voucher buttons and a "You saved" total.
- Movie page: a savings card, rounded stars and tonal Edit / Delete buttons. Settings: profile card and rows with shaped icons.

## [1.2.1] - Unreleased

### Added
- Tap a tag on a Log card (format, 3D, Rewatch or language) to show only those visits; tap it again to clear. Rewatch shows only the second visit onward, never the first.
- "Rewatches only" in Filters.

## [1.2.0] - 2026-12-03

### Added
- Four looks: **Dark**, **Black**, **Light** and **Sky**. Sky offers the ten skies from Budget Tracker, from Sunrise to the Edge of light, with star fields on the night skies.
- Stats is split into five pages: Overview, Money, Theaters, Habits and Films.
- Lists tab shows one list at a time (Theaters, Formats, Languages, Swag, A-List types) with item counts.
- A notice in the Log form when a build has no TMDB key.

### Changed
- Log a movie and Edit movie are a full-screen form in sections, with tap-to-pick date and showtime, pill pickers for theater, format, language, A-List type and swag, a live total and a confirmation before delete.
- A gold-led look with serif headings, flat cards with hairline borders and outlined format tags.
- Movie pages keep their poster-colored fade on every look.
- Rewind follows the chosen look.

## [1.1.1] - 2026-12-02

### Fixed
- Posters and movie details are filled in at every start, not only after the first sync.
- Release builds now refuse to build without a TMDB key, after 1.1.0 shipped without posters or title suggestions.

## [1.1.0] - 2026-12-01

### Added
- Google sign-in and automatic cloud sync (Firebase Authentication and Firestore), with safeguards against bulk deletes.
- Styled Excel (.xlsx) export with a Dashboard (summary, theaters, formats, languages, values, year in review), charts and a movies-per-month tab.
- Profile card and photo; Settings rebuilt as a list with sub-pages.

### Removed
- The Google Sheet import and its Apps Script.

## [1.0.8] - 2026-11-22

### Added
- Tap a theater screen in Theater stats to list the movies watched there.

## [1.0.7] - 2026-11-20

### Added
- Jump chips on Stats and tap-to-scroll-to-top.
- Log visit suggests every film TMDB knows, with poster and year.
- Full-bleed Classic and Paper ticket stubs.

## [1.0.6]

### Added
- Automatic monthly membership payment with an editable price, shared lists, and sync hardening.

## [1.0.5]

### Added
- Itemised concessions, savings and streak stats, theater and screen stats, languages, habits, records and year-vs-year.

## Earlier

- Initial versions: movie log, savings tracking, ratings, filters, concessions, share card styles, a home screen widget and a privacy policy.

[1.2.0]: https://github.com/JaswanthKS/AMC-Alist-Personal-Tracker/compare/v1.1.0...main
[1.1.0]: https://github.com/JaswanthKS/AMC-Alist-Personal-Tracker/compare/v1.0.8...v1.1.0
[1.0.8]: https://github.com/JaswanthKS/AMC-Alist-Personal-Tracker/compare/v1.0.7...v1.0.8
