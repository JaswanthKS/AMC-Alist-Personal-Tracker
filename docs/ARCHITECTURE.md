# Architecture

A single-module Android app written in Kotlin with Jetpack Compose. Data lives in a local Room database and is mirrored to the signed-in user's Firestore area.

```
app/src/main/java/com/alisttracker/
├── MainActivity.kt        Entry point and MainVM, the one ViewModel that exposes data to the UI
├── MonthWidget.kt         Home screen widget (this month's visits and savings)
├── ReleaseReminders.kt    Watchlist release reminders, scheduled with WorkManager
├── TicketReminders.kt     "Tickets on sale" alerts set on watchlist movies, scheduled with AlarmManager
├── Reminders.kt           "How was it?" rating prompts after booked shows and the Wednesday streak reminder
├── data/
│   ├── Data.kt            Room entities (movies, watchlist, options, subscription payments), DAO and database
│   ├── Cloud.kt           Who is signed in, Google sign-in (Credential Manager) and Firestore sync (CloudSync)
│   ├── EmailAuth.kt       Email and password sign-in: create, confirm, reset
│   ├── Posters.kt         TMDB search and image URLs
│   ├── FilmInfo.kt        Runtime, genres, directors and cast parsed from TMDB details
│   ├── Lists.kt           The lists the user can extend (theaters, formats, languages, swag)
│   ├── Billing.kt         Membership price and automatic monthly payments
│   └── Xlsx.kt            Styled Excel export
└── ui/
    ├── Theme.kt           The two looks (Light and Black) and every shared color (Bg, Surface1, Ink, Gold, ...)
    ├── Marquee.kt         The marquee look: Up next, the week strip, torn tickets, the bottom bar, savings by month
    ├── Story.kt           Rewind's year as a full-screen story
    ├── ListsScreen.kt     Lists: theaters, formats, languages, swag and ticket types, with their visits
    ├── Screens.kt         App shell, Log, Stats overview and the movie form
    ├── Stats.kt           Numbers behind the Stats pages
    ├── Insights.kt, MoreStats.kt, Concessions.kt, Charts.kt, MultiPerDay.kt, FormatFilter.kt
    │                      Sections of the Stats pages
    ├── Ties.kt            Ties in stats ("+N more" and the popup) and the visits popup behind bars and tiles
    ├── Sheet.kt, FormPickers.kt, Expressive.kt   Bottom sheets, the form's pickers and shared Material 3 pieces
    ├── Detail.kt          Movie page with the poster-colored fade
    ├── Rewind.kt, YearCard.kt, ShareCard.kt, Stub.kt   Year in review, share cards and ticket stubs
    ├── Watchlist.kt, TicketSheet.kt   The watchlist and setting a ticket alert
    ├── PosterPicker.kt, PosterTint.kt   Choosing a poster and taking colors from it
    └── Settings.kt, SignIn.kt, Welcome.kt
```

## Data flow

1. Screens read state from `MainVM`, which collects Room flows.
2. Edits go through the DAO. `CloudSync` listens to local changes and pushes them to Firestore, and applies remote changes to Room.
3. Posters and film details are fetched from TMDB on demand, cached in Room (`movie_info`) and refreshed at every start for missing items.

## Themes

`Pal` in `ui/Theme.kt` holds the current look as Compose state. The shared colors are properties that read from it, so every screen redraws when the look changes. New UI should use those colors (`Ink` for text, `Surface1` for cards, `Gold` for the accent) and never hard-code white or black text.

## Adding a list

Add one line to `Lists.kinds` in `data/Lists.kt`. The Lists tab, the movie form and Stats pick it up from there.

## Tests

Unit tests live in `app/src/test` (`BillingTest`, `CountsTest`, `EmailRulesTest`, `ListsTest`, `MarqueeTest`, `RemindersTest`, `ThemeTest`, `TicketRemindersTest`, `TiesAndStreaksTest`, `WeekAndRewatchTest`) and run with `./gradlew testDebugUnitTest`.
