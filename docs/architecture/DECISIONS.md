# LuckyListener architecture decisions

## Product boundary

LuckyListener is an independent Android music player. The initial release prioritizes local audio playback, a dependable library, and a clear player experience. Online discovery is developed as a separate capability and must not make local playback depend on a third-party account.

## Android foundation

- Kotlin and Jetpack Compose for application code and UI.
- AndroidX Media3 for audio playback.
- MediaStore for discovering audio files on the device.
- A modular architecture as the application grows.
- Repository and domain layers must remain independent of UI code.

## Playback

The playback engine is a dedicated subsystem. UI state observes playback state and sends commands to the playback layer. The next implementation step is to move playback into a MediaSessionService so audio continues when the activity is backgrounded and system media controls work.

## Music discovery

Recommendation logic must not require Spotify authentication or Spotify track identifiers. Listening history, explicit likes, skips, and recency can inform ranking. Any remote catalogue provider must be replaceable and must clearly identify unavailable or provider-sourced metadata.

## Privacy

- Local playback and library browsing should work without an account.
- Do not transmit listening history without clear user consent.
- Do not add advertising or analytics SDKs by default.
- Keep API credentials out of source control.

## Upstream acknowledgement

The project studies and may adapt concepts or code from [YumaPlayer](https://github.com/MuwMx/YumaPlayer). YumaPlayer is licensed under GNU GPL v3. Any code copied or adapted from it must retain applicable copyright notices, document modifications, and comply with GPL v3. LuckyListener is not the upstream repository.
