# LuckyListener

Your next favourite song is waiting.

LuckyListener is an independent, free and open-source Android music player. It focuses on local music playback, personal library management, and on-device music discovery.

## Current features

- Scans music stored on the device.
- Plays local audio through Android Media3.
- Background playback through a MediaSessionService.
- Playback controls, seeking, and media-session metadata.
- Local album artwork metadata where the device provides it.
- Search and favourites.
- Create, rename, delete, and play playlists.
- Listening history updated as tracks change.
- A local recommendation prototype based on listening history, artist affinity, and favourites. No Spotify account or Spotify API is required.

## Project status

The project is under active development. CI builds verify that the Android app compiles and packages. Real-device testing is still required for playback behaviour, permissions, notifications, album artwork, and recommendation quality. A successful CI build is not a substitute for device testing.

## Upstream foundation and licensing

LuckyListener is an independent project developed with reference to [YumaPlayer](https://github.com/MuwMx/YumaPlayer). YumaPlayer is licensed under GNU GPL v3. Adapted code retains applicable notices, license terms, and attribution. Changes and original components are documented as development continues.

This repository is licensed under GNU GPL v3. See [LICENSE](LICENSE).

LuckyListener is not affiliated with, endorsed by, or sponsored by Spotify, YouTube, Google, or the YumaPlayer project.
