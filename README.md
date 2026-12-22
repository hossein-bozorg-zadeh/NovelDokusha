
## ⚠️ Project Status: No Longer Maintained

This project is no longer actively maintained.
Feel free to fork it or use it as-is, but note that no further updates, bug fixes, or support will be done.

# NovelDokusha
Android web novel reader. Reader focused on simplicity, improving reading immersion.
Search from a large catalog of content, open your pick and just enjoy.

## This fork

Additions on top of upstream:

- English-only source catalog: non-English sources (Indo Webnovel, Baca
  Lightnovel, Sakura Novel and Meio Novel) were removed, so Finder and source
  search only return English-language novels.
- New sources: WuxiaWorld EU, WuxiaSpot, Scribble Hub, Free Web Novel,
  Novel Phoenix, Re:Library and Dragonholic.
- Find and merge another source when a book stops loading: search the built-in
  English sources from a library book, the chapter list or a failed reader
  chapter, preview the merge, and approve it explicitly. Existing chapters keep
  their links, read state, scroll positions and downloads; matched chapters use
  the new source as a fallback and new chapters are appended in merged order.
- Extension-list directory introduced by [miyomi.app](https://miyomi.app/):
  **Settings → Extension lists (miyomi.app)** lists external novel/light-novel
  extension lists for reference (refreshable). miyomi is only a directory that
  introduces these lists; the lists are not built into the app and the finder
  searches the app's native English sources.
- Downloads tab with a live queue: chapters are queued per book, progress and
  failures are shown per chapter, downloads survive navigation, and already
  saved chapters are skipped.
- Backup history: every automatic or manual backup is listed with its size,
  result and location; manual backups are never pruned by retention.
- Redesigned Settings: grouped sections for library, downloads, backups,
  sources and reading, with the most used actions surfaced first.
- Networking: automatic retries (search POSTs included), per-host throttling,
  Cloudflare challenge handling and cancellable requests. Supported catalogs
  protected by a Cloudflare managed or interactive challenge open a visible
  verification screen that closes automatically once cleared. Sources that
  were dead, parked or unreachable without JavaScript were removed (latest:
  1stKissNovel, BestLightNovel, Box Novel, Korean Novels MTL and Wuxia).
- **Settings → Sources → Check sources** exercises every remote source
  (catalog, table of contents, first chapter text) and produces a copyable
  report, so a broken selector shows up in the app instead of in the reader.
- Chapters show download progress per row and report the outcome, and bulk
  download skips chapters that are already saved.
- Library pull-to-refresh now runs the update worker for the visible tab,
  serializes periodic and manual runs, and reports when the library is
  already up to date.
- Library backups can include app settings. Automatic backups can run daily or
  weekly to a chosen folder, optionally include images, keep a configurable
  number of archives, or run immediately with **Back up now**. Restores
  validate the archive, settings and book paths before writing and report one
  final outcome. JVM tests cover the settings codec, backup archive
  writer/reader and restore plan, including legacy archives without
  `preferences.json`.
- Offline fixture tests for new and reworked sources. See
  [`scraper/SOURCES.md`](scraper/SOURCES.md) for how a source is added or fixed.

# License
Copyright © 2023, [nani](https://github.com/nanihadesuka), Released under [GPL-3](LICENSE) FOSS

## Features
  - Multiple sources from where to read novels
  - Multiple databases to search for novels
  - Local source to read local EPUBs
  - Easy backup and restore
  - Light and dark themes
  - Follows modern Material 3 guidelines
  - Reader
    - Infinite scroll
    - Custom font, font size
    - Live translation
    - Text to speech
      - Background playback
      - Adjust voice, pitch, speed
      - Save your preferred voices

  
## Screenshots
 
|              Library               |                Finder                |
|:----------------------------------:|:------------------------------------:|
|    ![](screenshots/library.png)    |     ![](screenshots/finder.png)      |
|             Book info              |            Book chapters             |
|   ![](screenshots/book_info.png)   |  ![](screenshots/book_chapers.png)   |
|               Reader               |           Database search            |
|    ![](screenshots/reader.png)     | ![](screenshots/database_search.png) |
|           Global search            |                                      |
| ![](screenshots/global_search.png) |                                      |

## Tech stack
  - Kotlin
  - XML views
  - Jetpack compose
  - Material 3
  - Coroutines
  - LiveData
  - Room (SQLite) for storage
  - Jsoup
  - Okhttp
  - Coil, glide
  - Gson, Moshi
  - Google MLKit for translation
  - Android TTS
  - Android media (TTS playback notification controls)
