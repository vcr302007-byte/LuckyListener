# LuckyListener: YumaPlayer foundation migration

LuckyListener is being rebuilt on the existing YumaPlayer architecture, not as a standalone local-file player.

## Product contract

- Keep YumaPlayer's established navigation, library, discovery, search, player, queue, album, artist, and playlist experience as the UI/UX foundation.
- Rebrand the application as LuckyListener. Do not present it as an official Spotify client or imply affiliation with Spotify, YouTube, or Google.
- Support online music discovery and playback through supported provider integrations, plus local device music.
- Provide Spotify-style user features: liked songs, playlists, queue editing, shuffle, repeat, playback history, artist/album pages, and personalized discovery.
- Keep recommendation ranking independent of a Spotify subscription or Spotify account.
- Preserve upstream GPL-3.0 notices and add clear notices for every adapted source file. Keep the complete GPL-3.0 license.

## Engineering approach

1. Replace the current minimal single-screen application foundation with YumaPlayer's modular Android/Compose architecture. Preserve the upstream playback, data, navigation, and provider layers instead of reimplementing them in a simplified screen.
2. Rebrand package/application metadata, app name, icons, theme and user-facing copy for LuckyListener. Keep upstream attribution and license headers.
3. Bring online search, metadata resolution, stream resolution and playback together as one tested vertical slice.
4. Integrate local MediaStore tracks into the same library, queue and player experience.
5. Implement liked songs, playlists, queue editing, history and account-independent recommendations using the shared data layer.
6. Add regression tests and build/install verification after each migration slice.

## Acceptance criteria

- Home, Search, Library and Now Playing use the YumaPlayer interaction model, not a custom form-based screen.
- Search returns online songs, artists, albums and playlists; selecting a playable song starts streaming.
- Album art and metadata are shown consistently in search, library, queue, mini-player and Now Playing.
- Local and online tracks can coexist in queues and playlists.
- Playback continues in the background with media notification and lock-screen controls.
- Recommendations are generated without requiring Spotify credentials or a paid subscription.
- No feature is described as complete until it has passed build checks and the relevant runtime test.

## Current baseline

The existing LuckyListener main branch is a small Compose prototype with local MediaStore playback, Room-backed playlists/history and a basic recommendation prototype. It does not yet contain YumaPlayer's online provider stack or full UI architecture. This branch is the migration workspace; the main branch remains untouched while the foundation is integrated and verified.
