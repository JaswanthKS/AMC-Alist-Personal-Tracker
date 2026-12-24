# Changelog

All notable changes to this project are listed here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow the app's `versionName`.

## [1.7.0] - 2026-12-24

### Added
- **Ticket alerts on your Watchlist.** Tap Ticket alert on a movie and pick when its tickets go on sale. You get a notification the evening before, 15 minutes before, and when sales open. Tap it to open AMC.
- **Paste an announcement** such as "Jan 4 10AM ET" and the date and time fill in, in your own time zone.
- **A second time for standard screens**, for movies whose IMAX and Dolby tickets go on sale first.

### Changed
- **Two looks: Light and Black.** Dark and the Skies are gone. If you used one of the bright skies you are on Light now, and everyone else on Black, which is true black for OLED screens. Wallpaper colors work with both.

### Fixed
- **Light is easier to read.** Green, blue, teal, orange and red text and the format names are deeper, chosen year chips have white text, and the tick on a switch shows.
- Settings no longer runs under the phone's navigation buttons.

## [1.6.0] - 2026-12-22

### Changed
- **A new look.** Tall poster lettering, one amber accent, and pages with far fewer boxes. Wallpaper colors and Skies still work, in Settings.
- **The Log opens on what's next:** your next booked movie with its artwork and a countdown, then how many A-List movies you have left this week.
- **Log a visit fills in a ticket.** Save sits at the bottom of the screen and says what is still missing.
- **The movie page takes its color from the poster.** Change poster, refresh and delete are in one menu, and Share ticket has its own button.
- **Stats opens with what A-List has saved you**, a bar for every month, and your formats in one bar. All five pages fit across the top.
- **Lists shows how much you use each choice.** Tap a theater, format, language, swag item or ticket type to see its visits. Old pairs like "Poster + Pin" no longer show as an extra item when both are already in the list.
- The bar at the bottom stays put while you scroll, with Log a visit in the middle of every page.

### Added
- **Rewind plays your year as a story**, one fact at a time. Tap the right side for the next page and the left to go back.

### Fixed
- **Every movie you have seen is counted the same way everywhere.** Movies at other theaters were counted in Stats records and habits but not in Rewind, the year card, Movies per month or Watched more than once. They now count in all of them. A-List savings still count A-List tickets only.
- **Average ticket includes the convenience fee**, like every other price in the app.
- **Member since** is the month of your first membership payment, not of an earlier ticket you paid for yourself.
- Percentages round to the nearest one instead of always down, so they add up.
- Theaters and formats you have never used no longer show up as 0.
- Year vs year: two long theater names no longer run into each other.
- The poster picker and Watchlist follow your look instead of always being red, and the title printed on a poster no longer shows through the text of a Poster ticket.
- Restoring a backup is all or nothing: if it is interrupted, what was in the app stays.
- Settings: Sign out is in one place, under Account and sync.
- **The ticket popup follows your look.** Its buttons and the Classic and Paper tickets use your wallpaper or sky colors instead of always red and purple; without those, tickets are cinema red. The movie page no longer shows through behind the buttons, and the Share label is easier to read.

## [1.5.0] - 2026-12-21

### Added
- **Sign in with an email and password**, next to Continue with Google. New accounts confirm their email before the app opens, with a button to send the message again, and Forgot password emails a reset link. Movies are saved and synced exactly as with Google.
- **Settings → Account → Change password** for people who sign in with an email.

### Changed
- **Delete cloud data is now Delete account**: it removes the sign-in as well as the saved data, after confirming it's you (password, or your Google account).

### Fixed
- **+ New theater puts the cursor in the New theater box** instead of jumping to Movie. Closing any menu, date or time picker, or message no longer jumps to the first text box and opens the keyboard. "+ New" for format, language and swag opens ready to type as well.
- Typing a new format or language that starts with one you already have ("IMAX Laser") no longer closes the box halfway, and clearing it goes back to your last choice.
- Prices accept a comma ("12,50") and only digits; concessions used to read that as 1250. Price and number boxes open the number keyboard.
- Subscription payment: Save is off until the year, month and amount are valid, instead of doing nothing.
- Lists: Done on the keyboard adds the item.
- Log: a booked visit shows its full time ("7:00 PM"), and one visit reads "1 AMC visit".

## [1.4.1] - 2026-12-21

### Changed
- **Log a visit stays short as your lists grow.** Format and Language show your five most-used options (the chosen one always shows), and "+N more" opens the full list with a search and "+ New". Short lists still show in full.
- **Swag is a single "Add swag" button.** It opens a list where you tick everything you got, so a poster and a ticket on one visit no longer need their own "Poster + Collectible Ticket" option. Older visits saved that way show as both items, and the Lists tab counts each one.
- **More details and Popcorn and extras fold** to a one-line summary ("English · AMC theater", "No concessions · no swag"); tap to open them.
- Text boxes in the form have their label inside the box.

### Fixed
- "You saved" showed the fee as a saving before a ticket price was typed; it now shows "—" until there is one.
- A black patch behind the raised "Fee $" (and other) labels in Log a visit.

## [1.4.0] - 2026-12-18

### Added
- **Rate after the show**: a visit logged ahead gets one "How was it?" notification when the movie should be over (showtime + ads + running time + 10 minutes; between 1 and 8 AM it waits until 9 AM). Tapping it opens a star sheet. Rated, deleted or after-the-fact visits get none, and a new showtime moves it.
- **Wednesday streak reminder** at 6 PM when the A-List week (Friday to Thursday) has no movie yet.
- **Settings → Reminders**: turn either reminder off, set the minutes of ads (25 by default) and allow notifications.
- **Booked** in the Log for visits still to come.
- **Duplicate check**: Log a visit asks before saving the same movie, day and showtime twice.
- **Tap to see the movies** in Stats: Out of pocket, Gift card + voucher, Times bought, milestones, Movies per month and every theater, format, language, weekday, showtime, genre, director and actor bar list their visits. A visit, or a record held by one movie, opens its movie page, and back returns to the same spot.

### Changed
- **Ties show everywhere**: a stat that names one winner (personal records, year vs year, favorite day and showtime, best streak, longest gap, best savings month, longest and shortest movie, top format, recap highlights) shows the newest plus "+N more", and a tap lists them all. Shortened lists say when more rows tie with the last one shown, and the Year Card names ties on the picture.
- **Streaks and Biggest week count A-List weeks** (Friday to Thursday) instead of Monday to Sunday, and the Overview tile now matches Habits.
- CI builds and tests `feature/**` branches too, with new unit tests for ties, streaks, booked visits and reminder times.

### Fixed
- The week streak skipped the current week when a later visit was booked; it now also says how many weeks are booked ahead.
- "Days since your last movie" ignores visits booked for later.
- Best month in Savings by year showed "+-$" when that month was still behind.

## 1.3.2 - Released as part of 1.4.0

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

### Added
- **Welcome sheet** on a new account's first start: add the AMC theaters you go to, and your A-List plan's monthly price and charge day. Your latest payment is recorded and the rest follow every month. Skip leaves it all for later.
- **Charge day**: membership payments are added on your own billing day instead of always the 30th (Stats → Money → Change price or day). Accounts that never set one keep the 30th.
- **Settings → Your A-List**: your plan (price and charge day) and a shortcut to your theaters on the Lists tab, for anyone who skipped the welcome sheet. Setting a plan on an account with no payments records the latest one, so the monthly payments start.
- An empty Log says so, with a Log a movie button, and a search or filter with no results offers to clear it.

### Changed
- **Own Firebase project.** A-List Tracker now signs in and syncs through its own Firebase project ("A-List Tracker"), no longer the one it shared with Budget Tracker, so Google's sign-in screen and emails show the right name. Everyone signs in once after updating; the movies on the phone upload to the new project by themselves. The database rules are in `firestore.rules`.
- **New accounts start with their own lists**: AMC's formats (Standard, IMAX, IMAX 70mm, 70mm, Dolby Cinema, Prime, XL, Laser at AMC, ScreenX, 4DX), English, and the usual freebies, with no theaters until you add yours. Accounts that already have lists are not touched.
- A new visit's fee starts at the fee of your latest AMC visit rather than a fixed $2.19.
- **Log a visit:** Save moved to the top, next to the title, so it is always on screen. The sheet now opens inside the app instead of a separate window, so it fits the screen and the keyboard no longer pushes the form up twice.
- **Filters** are a Material 3 bottom sheet: filter chips for rating, year, format, language and ticket, "Watched in 3D" and "Rewatched movies", Clear all, and a button with the number of matching visits. Drag it down, tap outside or press back to close.
- **This A-List week** replaces "Last 7 days" on the Log card, the Stats month card and the widget. It counts AMC's real week (Friday to Thursday, resetting every Friday) and includes tickets booked for later in the week, shown as tonal tickets with "booked ahead".
- **Rewatch** now tags every visit of a movie seen more than once, the first viewing too. The filter is "Rewatched movies", and the movie page says how many times you've seen it.
- Smoother: Log rows lay out in one pass, the list keeps its place when you switch tabs, filtering only reruns when something changes, poster thumbnails load at a smaller size, and the Play build is optimized with R8.

## [1.3.0] - 2026-12-07

### Added
- **Wallpaper colors** (Settings → Theme, Android 12 and later): Material You colors from your phone's wallpaper on the Dark, Black and Light looks.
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

## 1.2.1 - Released as part of 1.3.0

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

## 1.1.1 - 2026-12-02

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

## 1.0.6

### Added
- Automatic monthly membership payment with an editable price, shared lists, and sync hardening.

## 1.0.5

### Added
- Itemized concessions, savings and streak stats, theater and screen stats, languages, habits, records and year-vs-year.

## Earlier

- Initial versions: movie log, savings tracking, ratings, filters, concessions, share card styles, a home screen widget and a privacy policy.

[1.7.0]: https://github.com/JaswanthKS/AMC-Alist-Personal-Tracker/compare/v1.6.0...v1.7.0
[1.6.0]: https://github.com/JaswanthKS/AMC-Alist-Personal-Tracker/compare/v1.5.0...v1.6.0
[1.5.0]: https://github.com/JaswanthKS/AMC-Alist-Personal-Tracker/compare/v1.4.1...v1.5.0
[1.4.1]: https://github.com/JaswanthKS/AMC-Alist-Personal-Tracker/compare/v1.4.0...v1.4.1
[1.4.0]: https://github.com/JaswanthKS/AMC-Alist-Personal-Tracker/compare/v1.3.1...v1.4.0
[1.3.1]: https://github.com/JaswanthKS/AMC-Alist-Personal-Tracker/compare/v1.3.0...v1.3.1
[1.3.0]: https://github.com/JaswanthKS/AMC-Alist-Personal-Tracker/compare/v1.2.0...v1.3.0
[1.2.0]: https://github.com/JaswanthKS/AMC-Alist-Personal-Tracker/compare/v1.1.0...v1.2.0
[1.1.0]: https://github.com/JaswanthKS/AMC-Alist-Personal-Tracker/compare/v1.0.8...v1.1.0
[1.0.8]: https://github.com/JaswanthKS/AMC-Alist-Personal-Tracker/compare/v1.0.7...v1.0.8
[1.0.7]: https://github.com/JaswanthKS/AMC-Alist-Personal-Tracker/releases/tag/v1.0.7
