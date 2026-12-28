# Contributing

LuckyListener is open-source software. Contributions should focus on reliable playback, accessible UI, privacy, and music discovery that does not require a Spotify account.

## Development

Open the project in Android Studio with Android SDK 35 and JDK 17, or run:

```sh
gradle :app:assembleDebug
```

## Guidelines

- Keep playback independent from recommendation providers.
- Prefer Kotlin, Compose, and AndroidX libraries already used by the project.
- Do not commit API keys, signing keys, local.properties, or personal listening data.
- Add tests for domain logic and playback-related state changes.
- Preserve license and attribution notices for any upstream-derived code.
