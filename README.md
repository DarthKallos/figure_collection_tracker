# Figfolio: a figure collection tracker for Android

Scan the barcode on a figure's box and Figfolio looks it up for you. You can then browse your
collection as a list, a gallery, or a lit display cabinet. It's built the same way as Shelfie, the book tracker.

## Features
- **Add by barcode** with the live scanner, using UPCitemdb. Coverage is good for figures sold in Western
  shops and patchy for Japanese releases.
- **Add by photo** of the box, from the camera or gallery. The photo is read on the phone with Google ML Kit:
  a barcode in the photo is used first, otherwise the largest text on the box is searched.
- **Add from a web page.** Share a shop or database page from your browser to Figfolio, or paste its link into
  the search box. The name, maker, picture and barcode are read from the page when the site allows it.
- **Add by name.** Searches UPCitemdb and a built-in list of all 258 amiibo figures, which works offline.
- **Add several at once.** Tick results in the list, then add them all as Owned, Wanted or another status.
  Searching `zelda amiibo` lists every amiibo from that game or series.
- Tapping a single result opens it for review first, and it is only added when you tap **Save**.
- **Three views:** list, gallery, and a shelf where figures are cut out of white product pictures
  so they stand on glass.
- **Sort** by name, franchise, line (in number order), maker, or your own custom order.
- **Status:** Owned, Preordered, For Trade, Wanted. Tap the pill in the list, or long-press in the other views.
- **Details:** character, franchise, type, line and number, maker, scale, barcode, release date, box condition,
  quantity, price paid, current value, info page and notes. The top bar adds up what your figures are worth.
- **Export** a CSV or share a list as text. **Import** the CSV to restore it or move to another phone.
  Photos you took yourself are not in the CSV.
- Everything is stored on the phone in a Room (SQLite) database. You don't need an account.

A new install starts with the figures in `app/src/main/assets/starter.csv`.

## Running it
1. Install **Android Studio** (Ladybug 2024.2 or newer).
2. **File → Open** and select the `Figfolio` folder. Let Gradle sync.
3. Plug in a phone with USB debugging on, or start an emulator, then press **Run ▶**.

Requires Android 8.0 (API 26) or newer with Google Play services. The photo reader is downloaded through
Play services when the app is installed, so the first scan may need a minute and an internet connection.

## Project layout
```
app/src/main/java/com/example/figfolio/
├── MainActivity.kt           navigation, and pages shared from other apps
├── data/                     Room database, photos, CSV export and import
├── lookup/
│   ├── FigureLookup.kt       decides where to look
│   ├── ProductSearch.kt      remembers answers, waits out limits, uses the backup database
│   ├── LookupCache.kt        the remembered answers
│   ├── Pacer.kt              spaces out requests
│   ├── BarcodeDatabase.kt    UPCitemdb
│   ├── UpcDatabase.kt        UPCDatabase.org (optional)
│   ├── AmiiboCatalog.kt      built-in amiibo list
│   ├── PageReader.kt         details from a web page
│   ├── TitleParser.kt        line, number, maker and scale from a shop title
│   └── BoxScanner.kt         ML Kit: barcode + text recognition
└── ui/                       screens; ShelfView.kt is the cabinet, FigureImage.kt the cut-out
```

## Notes
- **UPCitemdb limits:** the free service allows about 100 lookups a day, of which 20 can be searches by name.
  It also limits how many can be sent within a minute, so Figfolio waits for its turn when needed.
- **Remembered lookups:** answers are kept in the app's cache for 60 days (3 days if nothing was found), so repeating a
  search is free. Only text and picture links are kept, up to 300 answers or 5 MB, and the least recently used go first.
  The collection is stored separately and is never affected.
- **Backup database (optional):** with a free [UPCDatabase.org](https://upcdatabase.org/apikeys) key saved in Settings,
  Figfolio asks there when UPCitemdb has no answer. The free plan allows 100 lookups and 25 searches a day.
  The key is stored only in the app's own settings, never in this repository.
- **amiibo list:** from [AmiiboAPI](https://github.com/N3evin/AmiiboAPI), MIT license, up to December 2025.
  The license is in `app/src/main/assets/amiibo-LICENSE.txt`.

## Update checks
Each time the app opens, it asks GitHub for the latest release of this repository
(set in `gradle.properties` as `figfolio.githubRepo=owner/name`). If that release is newer
than the installed version, the app offers to download its APK. The check doesn't
sign in or send any data, and it does nothing if you're offline.

## Publishing updates
Releases are built by GitHub Actions (`.github/workflows/release.yml`) when the number in `version.txt` changes.

**One-time setup:** create a signing key and keep it safe. Android only installs an update
if it's signed with the same key as the installed app.
```bash
keytool -genkeypair -v -keystore figfolio-release.jks -alias figfolio \
  -keyalg RSA -keysize 2048 -validity 10000
base64 -w0 figfolio-release.jks   # on macOS: base64 -i figfolio-release.jks
```
In the repo, go to **Settings → Secrets and variables → Actions** and add:
`FIGFOLIO_KEYSTORE_BASE64` (the base64 output), `FIGFOLIO_KEYSTORE_PASSWORD`,
`FIGFOLIO_KEY_ALIAS` (`figfolio`) and `FIGFOLIO_KEY_PASSWORD`.

**Each release:** put the new number in `version.txt` (e.g. `1.2.0`) and what changed in
`release-notes.md`, then push to `main`. GitHub tests, builds, signs and publishes it by itself.
Changes that leave `version.txt` alone are built but not released.

You can also start one by hand: open the **Actions** tab, choose **Release**, click **Run workflow**
and enter the version number.

A few minutes later the release appears with `Figfolio-1.1.0.apk` attached. Installed copies
see it the next time they open.

Install the APK from a release rather than a build run from Android Studio.
Android Studio signs with a different (debug) key, so a release can't update that copy.
