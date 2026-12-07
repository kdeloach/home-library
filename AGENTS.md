# Agent instructions

## Git workflow
- Work directly on `main`. Do not create branches or pull requests.
- Commit and push to `main` (`git push origin main`); CI runs on every push to `main`.
- Commit identity: author `Kevin DeLoach <43062+kdeloach@users.noreply.github.com>`, committer `Claude <noreply@anthropic.com>` (so the session's commit signature verifies on GitHub).

## Build and verification
- CI (`.github/workflows/ci.yml`) runs `./gradlew assembleDebug testDebugUnitTest` and uploads the debug APK (3-day retention).
- Each passing push to `main` is published as a GitHub release `v0.1.<run number>` with the APK attached (the `release` job; only the 5 newest are kept). `versionCode`/`versionName` come from `GITHUB_RUN_NUMBER` so every release is an update; local builds are version 1. The user installs updates with Obtainium pointed at the repo.
- Cloud sessions may be unable to reach Google's Maven/SDK hosts, so local builds can fail; push and check the CI run instead.
- Kotlin compiler warnings are errors (`allWarningsAsErrors`); fix warnings rather than suppressing them.
- Debug builds are signed with the committed `app/debug.keystore` (password `android`) so new builds install over old ones. Do not replace it, or installed copies must be uninstalled first. Never use it for release builds.

## UI changes: mockups first
- Before building a new screen or a visible layout change, show the user quick mockups and get their choice.
- Make each mockup a static HTML page styled like Material 3. Screenshot it with the preinstalled Playwright/Chromium at a phone viewport (about 412x915 at deviceScaleFactor 2). Put the files in the session scratchpad, not the repo, and send the PNGs to the user.
- Offer 2-3 variants when there's a real design choice. Iterate on the mockups, then implement the approved one in Compose (with an `@Preview`).
- Mockups approximate Material 3. Don't treat them as pixel-exact.

## Debugging and bug reports
- Uncaught crashes are saved by `CrashReporter` and offered for sharing on the next launch.
- Settings > Troubleshooting > Debug log records scans, lookups and HTTP requests (API keys redacted) to a file the user can share. Logs also go to logcat under the tag `HomeLibrary`.
- Use `DebugLog.d/e` for new diagnostic logging. Never log API keys or tokens.
- Android's regex engine (ICU) is stricter than desktop Java's. Escape `[`, `]`, `{` and `}` in patterns; JVM unit tests won't catch this.

## Test data
- Debug builds show Settings > Developer, which adds sample movies (250, `debug/SampleMovies.kt`), books, household objects or computer parts (`debug/SampleItems.kt`, `SampleSet`) and removes them all. Sample barcodes start with `SAMPLE-` (then `B`, `H` or `C` for the non-movie sets). Movies and books get their reserved tag and their covers lazily (books via `searchBook`); household and computer-part items are tagged `household` / `computer parts` with a sub-tag per room or kind.
- On the item page, tapping the artwork opens it full screen (`FullImageDialog`); a long press offers "Change artwork". In library lists, a long press on an item offers Delete.
- Artwork is fetched lazily as covers scroll into view (`LibraryViewModel.ensureArtwork`), never in bulk at startup.

## Project conventions
- Navigation is a small saveable back stack of route strings in `MainActivity.App` (`movie`, `book`, `misc`, `tags`, `settings`, `scan`, `item:ID`, `tag:ID`); the bottom bar shows only on the four tabs (Movies, Books, Other, Tags). Tabs filter by `Category`; they don't decide what a new item is.
- There is no separate type: an item is a movie or a book if it has the reserved `movie` or `book` tag (or a sub-tag of one). Those two tags (`Tag.reserved`) always exist (created at startup) and can't be renamed or deleted. `Item.category` caches the result for tabs and lookups (`LibraryViewModel.syncKind` after tag changes). Every add starts with an identify step: Claude (if a key is set) gives its best guess from the barcode plus UPCitemdb's name, or from a photo, and flags when it isn't sure; the app has no classification heuristics. The guess becomes a tag (movie, book, or for other items a tag Claude picks, preferring existing tags), and a hint asks the user to add movie/book when Claude had no guess (an item with neither tag is Other). Adding or removing movie/book on an unsaved item looks it up again. Movies go to TMDB, books to Open Library (by barcode, else by name), then Google Books (no key). Lookups also save catalog details (`Item.director`, `cast`, `genres`, `overview`, `publisher`, `runtimeMinutes`, `pageCount`; `data.Details`): TMDB's details call with credits for movies/TV, Open Library filled in from Google Books for books. The item page shows the director (or author) under the title, runtime or pages and publisher/genres in the header, then the summary (More/Less) and "Starring" cast above Tags. Library search (`LibraryFilter`) matches title, author, director, cast, genres, publisher, summary (`overview`), notes, year and barcode. `FileCoverStore` rejects tiny or near-flat images (catalog placeholders), and book covers fall back to the next source.
- A barcode scan is only a preview (`ScanStatus.Scanned.saved == false`, artwork downloaded as `draft…` files) until the user taps Save; Discard or leaving deletes it. Unsaved tags live in `DraftTags`; a suggested type tag that doesn't exist yet is created on save. A movie or book lookup also adds up to three genre tags (`genreTags`: TMDB genres or book subjects, minus catalog noise) as sub-tags of `movie`/`book`: draft chips with negative ids (`genreChipId`) that can only be removed, created on save, dropped if the kind changes; saved items (photo adds, re-matches, sample artwork) get them linked directly. Tags (except the type tag) carry to the next item only via "Save and scan/take another".
- Tags can nest: `Tag.parentId` points at the parent (null at top level); helpers in `data/TagTree.kt`. Names are plain labels (a `/` has no special meaning), always stored lowercase (`normalTagName`; existing tags are converted at startup), unique among siblings. Sub-tags are added from a tag's page, with "Create under…" in the tag picker, or from the sheet that opens when any tag chip is tapped (`TagEditSheet`: swap for a sub-tag, create one, open the tag, or remove it from the item; chips have no x, to avoid accidental removal). A parent's counts and items include its sub-tags' (recursive SQL in `TagDao`); deleting a tag deletes its sub-tags. On add screens Tags sit above Notes.
- Items without a barcode are added from a photo (`photo/`): Claude Haiku (`claude-haiku-5-5`, Anthropic key entered in Settings) suggests a name and tag. Without a key the user types the name and adds tags. A photographed movie or book is looked up by name while still on the add screen (`PhotoAdd.match`), and its official cover replaces the photo; the photo is kept only if nothing is found. For barcodes, Claude also returns a clean catalog title to search with. Photo items have an empty `barcode`, except when a scanned barcode turned up nothing (`ScanStatus.Scanned.notFound`): the scan screen then offers only "Take a photo" (no add form), and that photo's item keeps the barcode (`PhotoAdd.scanned`).
- During development there are no migrations: bump the version in `data/AppDatabase.kt` and the database is wiped (`fallbackToDestructiveMigration`). Write migrations before the first public release.
- Kotlin + Jetpack Compose + Material 3; dependency versions live in `gradle/libs.versions.toml`.
- Package: `com.kdeloach.homelibrary`.
