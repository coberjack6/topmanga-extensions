# TopManga extension for Mihon

Read [TopManga](https://topmanga.world) (manhwa, manhua and manga in English) in
[Mihon](https://mihon.app) and other Tachiyomi-based apps.

## Install

1. Open Mihon → **More → Settings → Browse → Extension repos → Add**.
2. Paste this URL and confirm:

   ```
   https://raw.githubusercontent.com/coberjack6/topmanga-extensions/repo/index.pb
   ```

   Older Mihon versions (before 0.20.1) and some forks take the older index instead:

   ```
   https://raw.githubusercontent.com/coberjack6/topmanga-extensions/repo/index.min.json
   ```

3. Go to **Browse → Extensions**, install **TopManga**, and enable it in **Browse → Sources**.

The repo's signing key fingerprint is
`eaf01c2f60f9015ead3198c9f9f81fb3ca110e64b9c5603d8a4bf7f75e883b8b`.

## What it has

- Popular and latest updates, search, genres
- Sort by latest, hot, popular, completed or coming soon
- Manhwa, manhua, manga and adult (18+) lists
- "Open in WebView" goes to the same page on topmanga.world

## Building

The extension lives in [`src/en/topmanga`](src/en/topmanga). The build system (`core`, `gradle/build-logic`,
`lib`, `lib-multisrc`) is taken from [keiyoushi/extensions-source](https://github.com/keiyoushi/extensions-source)
under the Apache License 2.0 (see [LICENSE](LICENSE)); see its [CONTRIBUTING.md](CONTRIBUTING.md) for how
extensions are written.

```
./gradlew :src:en:topmanga:assembleRelease
```

Releases are built and signed locally with `tools/release.ps1`, which writes the `repo` branch.
