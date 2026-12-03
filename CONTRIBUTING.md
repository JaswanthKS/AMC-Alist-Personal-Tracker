# Contributing

Thanks for taking a look. This is a personal project, so changes are reviewed when time allows, but fixes and suggestions are welcome.

## Set up

1. Follow [Getting started](README.md#getting-started) to add your TMDB token and your own Firebase `google-services.json`.
2. Open the project in Android Studio (JDK 17) and let Gradle sync.
3. Run the `app` configuration. The debug build installs as **A-List DEV** with its own data.

## Before you open a pull request

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

The same two commands run in CI on every pull request.

## Workflow

- Branch from `main` using a short prefix: `feature/`, `fix/`, `docs/` or `chore/`.
- Keep a pull request to one change. Describe what changed and how you tested it.
- Commit messages: a short imperative first line (`Add Sky theme picker`), then a blank line and a few details if needed.
- For UI changes, add screenshots, ideally on a light and a dark theme.

## Code style

- Kotlin with Jetpack Compose and Material 3. Follow the surrounding code and `.editorconfig`.
- Colors come from `ui/Theme.kt` (`Bg`, `Surface1`, `Ink`, `Muted`, `Gold` and so on) so every screen works on all four looks. Please do not hard-code `Color.White` for text.
- Lists the user can extend (theaters, formats, languages, swag) are defined once in `data/Lists.kt`.

## Reporting problems

Use the issue templates. Please never post tokens, keys or personal exports.
