# Changelog

All notable changes to this project are listed here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow the app's `versionName`.

## [1.4.0] - Unreleased

### Added
- **Rate after the show.** A movie you log ahead gets one "How was it?" notification once it should be over: showtime + ads (25 minutes by default) + the movie's length (3 hours when unknown) + 10 minutes. A time between 1 AM and 8 AM waits until 9 AM. Tapping it opens a star sheet for that visit. No notification when the visit is already rated, was logged after the movie, or was deleted; changing the showtime moves it.
- **Wednesday streak reminder.** At 6 PM on Wednesday, if there's no movie yet in this A-List week (Friday to Thursday), a reminder to watch one by Thursday and keep your streak.
- **Settings → Reminders** turns either reminder off, sets the minutes of ads, and asks for notification permission when it's off.
- **Booked** after the date and time in the Log for visits still to come.
- **Already logged?** Log a visit asks before saving the same movie on the same day and showtime as a visit already in your log.
- **Tap a bar or a month in Stats** to list its visits: theaters, formats, languages, weekdays, showtimes, genres, directors and actors, Movies per month, and the formats and years in Theater stats. Times bought and each concession purchase open too.
- **Stats → Money:** tap Out of pocket or Gift card + voucher to see which visits they count (movie, date, theater, price); tap one to open its movie page.
- **Stats → Habits → Milestones** now show the movie, date and theater for each milestone (First movie, Movie #10…); tap one to open its movie page.
- A Personal record held by one movie (most expensive ticket, earliest or latest showtime, biggest concession run, most-watched movie) opens that movie when tapped, and so does each movie in a tie popup.
- Back from a movie page opened in Stats returns to the same stats page and spot.

### Changed
- **Ties show everywhere.** Any stat that names one winner now keeps every entry that shares it. The row shows the most recent one plus "+N more", and tapping it opens a popup listing them all, newest first (top 5, then Show all). This covers every Personal record (biggest month, biggest week, most in one day, most-watched movie, most expensive ticket, best month for free tickets, earliest and latest showtime, biggest concession run), Year vs year (top format, top theater, busiest month), favorite day and showtime, best streak, longest gap, best savings month, longest and shortest movie, the Overview top format tile, and the recap's busiest day, busiest month, favorite format and top theater.
- Lists cut to their top rows (Overview formats, top genres, directors, actors, most-bought concessions) add a "+N more with …" line when rows left out tie with the last one shown.
- The Year Card names tied stats on the picture ("IMAX & Dolby Cinema (12)" or "IMAX +2 more (12)").
- **Streaks count A-List weeks** (Friday to Thursday) instead of Monday to Sunday, on Habits and the Overview "Best streak" tile, which now use the same count. Biggest week in Personal records uses A-List weeks too.

### Fixed
- The current week streak skipped this week when you had logged a visit for a later week; it now counts back from this A-List week and says how many weeks are already booked ahead.
- "Days since your last movie" counts from your last movie already watched, not one booked for later.
- Best month in Savings by year showed "+-$…" when the best month was still behind.

### Development
- CI also builds and tests `feature/**` branches. New unit tests cover tied stats, A-List week streaks, booked visits and the reminder times.

## [1.3.2] - Not released on its own (ships in 1.4.0)

### Added
- **Rewatches keep your rating.** Logging a movie you have rated before starts the stars at your last rating for it ("from last time"); tap a star to change it.
- **Rate all visits.** Changing the rating of a movie you have seen more than once asks whether to give every visit the same rating or just this one.
- **Settings → Movie data → Fill missing rewatch ratings** gives unrated rewatches the rating of your first rated viewing (shows a preview first, never changes a rating you set).
- **Top rated on the recap** now lists every movie tied at your best rating: the first one plus "+N more", and tapping opens a popup with the top 5 (Show all for the rest).

### Changed
- **Log a visit** fills in the screen by itself when you picked a theater and format you have almost always seen in the same auditorium (for example IMAX at one theater, Dolby at another). It learns from your own visits, so a new account starts empty and picks it up after the first one or two visits; tap the field to change it.
- **Log a visit** won't save a new visit until the theater, ticket price and (for AMC visits) screen number and showtime are filled in; Save lists what is missing and marks those fields red. Editing an old visit is not blocked.
- **Stats month card** now says how many movies you saw and how many of them were on A-List ("16 movies · 11 on A-List"); vouchers and paid tickets were left out of the old count, which only covers the A-List tickets the savings are worked out from.
- Tied top-rated movies are ranked by how often you saw them, then by most recent; the Year Card uses the same order.

## [1.3.1] - 2026-12-09

### Moved
- **Own Firebase project.** A-List Tracker now signs in and syncs through its own Firebase project ("A-List Tracker"), no longer the one it shared with Budget Tracker, so Google's sign-in screen and emails show the right name. Everyone signs in once after updating; the movies on the phone upload to the new project by themselves. The database rules are in `firestore.rules`.

### Added
- **Welcome sheet** on a new account's first start: add the AMC theaters you go to, and your A-List plan's monthly price and charge day. Your latest payment is recorded and the rest follow every month. Skip leaves it all for later.
- **Charge day**: membership payments are added on your own billing day instead of always the 30th (Stats → Money → Change price or day). Accounts that never set one keep the 30th.
- **Settings → Your A-List**: your plan (price and charge day) and a shortcut to your theaters on the Lists tab, for anyone who skipped the welcome sheet. Setting a plan on an account with no payments records the latest one, so the monthly payments start.
- An empty Log says so, with a Log a movie button, and a search or filter with no results offers to clear it.

### Changed
- **New accounts start with their own lists**: AMC's formats (Standard, IMAX, IMAX 70mm, 70mm, Dolby Cinema, Prime, XL, Laser at AMC, ScreenX, 4DX), English, and the usual freebies, with no theaters until you add yours. Accounts that already have lists are not touched.
- A new visit's fee starts at the fee of your latest AMC visit rather than a fixed $2.19.
- **Log a visit:** Save moved to the top, next to the title, so it is always on screen. The sheet now opens inside the app instead of a separate window, so it fits the screen and the keyboard no longer pushes the form up twice.
- **Filters** are a Material 3 bottom sheet: filter chips for rating, year, format, language and ticket, "Watched in 3D" and "Rewatched movies", Clear all, and a button with the number of matching visits. Drag it down, tap outside or press back to close.
- **This A-List week** replaces "Last 7 days" on the Log card, the Stats month card and the widget. It counts AMC's real week (Friday to Thursday, resetting every Friday) and includes tickets booked for later in the week, shown as tonal tickets with "booked ahead".
- **Rewatch** now tags every visit of a movie seen more than once, the first viewing too. The filter is "Rewatched movies", and the movie page says how many times you've seen it.
- Smoother: Log rows lay out in one pass, the list keeps its place when you switch tabs, filtering only reruns when something changes, poster thumbnails load at a smaller size, and the Play build is optimized with R8.

## [1.3.0] - 2026-12-07

### Added
- **Wallpaper colors** (Settings → Theme, Android 12 and later): Material You colours from your phone's wallpaper on the Dark, Black and Light looks.
- Last-7-days card on the Log: A-List movies used of the weekly limit, and whether this month has paid for itself.

### Changed
- Material 3 Expressive redesign. New cinema-red tonal palette for Dark, Black and Light; bold sans headings.
- Floating toolbar: the chosen tab stretches with its name, with a square + button beside it on the Log.
- Log: connected AMC / Other / Watchlist buttons, a round search bar with a filter button, and visits as ticket stubs in grouped cards. Tags stay tappable to filter.
- Stats: member-since line and share, pill tabs, a Total saved card with a wavy return ring, Movies seen / Per $1 / Top format / Best streak tiles, a month card with a Paid off badge and wavy bar, and top formats. The money tiles moved to the Money page.
- Rewind: previous / next arrows with Month / Year, a headline card with a fan of posters, Share recap and Year card buttons, shaped stat tiles, highlights (top rated, busiest day or month, favorite format) and every poster below.
- Log a visit is a bottom sheet: movie field with poster, date and showtime, theater and screen, format chips with 3D, A-List / Paid / Gift card / Voucher, ticket and fee with "You saved", big rating stars, then language, popcorn and extras, swag and notes, with Save pinned at the bottom.
- Movie page: the backdrop across the top with the title on it, tags, your rating, When / Where / Ticket rows, a savings card and notes, then the synopsis, cast and other details as before.
- Settings: profile card, the look (Dark / Black / Light / Sky, wallpaper colors and skies) on the main page, and rows with shaped icons.

## [1.2.1] - 2026-12-07 (released as part of 1.3.0)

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

[1.3.1]: https://github.com/JaswanthKS/AMC-Alist-Personal-Tracker/compare/v1.3.0...v1.3.1
[1.3.0]: https://github.com/JaswanthKS/AMC-Alist-Personal-Tracker/compare/v1.2.0...v1.3.0
[1.2.0]: https://github.com/JaswanthKS/AMC-Alist-Personal-Tracker/compare/v1.1.0...v1.2.0
[1.1.0]: https://github.com/JaswanthKS/AMC-Alist-Personal-Tracker/compare/v1.0.8...v1.1.0
[1.0.8]: https://github.com/JaswanthKS/AMC-Alist-Personal-Tracker/compare/v1.0.7...v1.0.8
