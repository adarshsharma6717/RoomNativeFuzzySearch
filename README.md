# RoomNativeFuzzySearch

A concise, single-screen offline Android English dictionary (**111,199 entries**) demonstrating how to register a **native C SQLite extension (`levenshtein`)** with **Room**, **AndroidX `BundledSQLiteDriver`**, **Paging 3**, and **Jetpack Compose**.

> Companion implementation for the Medium article:  
> **[Custom Functions on Android SQLite with Room](https://medium.com/@adarshsharma1904/custom-functions-on-android-sqlite-with-room-e79b53c4c924)** by Adarsh Sharma

---

## Demo & Sample Screenshots

<p align="center">
  <a href="docs/media/demo.mp4">
    <img src="docs/media/demo.webp" width="280" alt="RoomNativeFuzzySearch live demo preview" />
  </a>
</p>

<p align="center">
  📹 <a href="docs/media/demo.mp4"><b>Watch Full HD Demo Video (<code>docs/media/demo.mp4</code>)</b></a>
</p>

| Browse (111k Words) | Fuzzy Typo Search (`dictonary`) | Multi-Sense Detail Sheet | Dark Theme (`ephemral`) |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/01_browse_dictionary.png" width="200" alt="Browse Dictionary" /> | <img src="docs/screenshots/02_fuzzy_typo_search.png" width="200" alt="Fuzzy Typo Search" /> | <img src="docs/screenshots/03_word_detail_sheet.png" width="200" alt="Word Detail Bottom Sheet" /> | <img src="docs/screenshots/04_dark_theme.png" width="200" alt="Dark Theme" /> |

---

## Highlights

- **Native C SQLite UDF (`libLavenshtein.so`)** — Case-insensitive Levenshtein edit distance written in `-O3` C using $O(\min(N, M))$ stack memory (`levenshtein.c`), linked with 16 KB ELF page alignment for Android 15+ devices.
- **Zero Third-Party SQLite Forks** — Uses official `androidx.sqlite:sqlite-bundled` (`BundledSQLiteDriver().addExtension(...)`) instead of deprecated `requery/sqlite-android` bindings.
- **Instant Offline Lexicon** — Ships with a pre-indexed 14 MB SQLite dictionary (`assets/dictionary.sqlite`, 111,199 words) atomically copied on first open and streamed via Room `PagingSource<Int, WordEntry>`.
- **Hybrid Prefix + Edit-Distance Ranking** — Short queries (`1–2` chars) hit `index_entries_word` directly via `LIKE 'q%'`; `3+` char queries combine prefix matches with length-bounded `levenshtein(word, ?) <= ?` so typos like `dictonary` → `dictionary` or `ephemral` → `ephemeral` resolve in milliseconds.
- **Hardened Compose UI** — Editorial serif/sans typography, Light & Dark Material 3 palettes, multi-sense bottom sheet with one-tap clipboard copy, and stress-tested against 200-step UI monkey actions.

---

## How It Works

### 1. Native C SQLite Extension (`app/src/main/cpp/levenshtein.c`)
SQLite invokes `sqlite3_extension_init` when the shared library is loaded, registering `levenshtein(str1, str2)` as a deterministic scalar SQL function:

```c
__attribute__((visibility("default")))
int sqlite3_extension_init(sqlite3 *db, char **pzErrMsg, const sqlite3_api_routines *pApi) {
    int rc = SQLITE_OK;
    SQLITE_EXTENSION_INIT2(pApi);

    rc = sqlite3_create_function(
        db, "levenshtein", 2, SQLITE_UTF8 | SQLITE_DETERMINISTIC, 0, levenshtein, 0, 0
    );
    return rc;
}
```

### 2. Loading the Extension in Room (`MyDatabase.kt`)
Android's built-in framework SQLite disables `sqlite3_load_extension`. Pairing Room 2.7+ with `BundledSQLiteDriver` enables loading native `.so` extensions cleanly on every connection:

```kotlin
System.loadLibrary("Lavenshtein")
val extPath = File(appContext.applicationInfo.nativeLibraryDir, "libLavenshtein.so")
    .takeIf { it.exists() }?.absolutePath ?: "libLavenshtein.so"

val bundledDriver = BundledSQLiteDriver().apply {
    addExtension(extPath, "sqlite3_extension_init")
}
```

### 3. Parameterized `@RawQuery` Fuzzy Ranking (`MyDatabase.kt`)
Room's compile-time SQL verifier does not know about custom runtime C functions, so `WordDao.searchWords` uses `@RawQuery` with bound parameters (`RoomRawQuery`) and a `LENGTH(word) BETWEEN ? AND ?` pre-filter before calling `levenshtein`:

```sql
SELECT * FROM entries
WHERE word LIKE ? ESCAPE '\'
   OR (LENGTH(word) BETWEEN ? AND ? AND levenshtein(word, ?) <= ?)
ORDER BY
    CASE
        WHEN word = ? THEN 0
        WHEN word LIKE ? ESCAPE '\' THEN 1
        ELSE 2
    END,
    levenshtein(word, ?) ASC,
    word ASC,
    id ASC
```

---

## Project Structure

```text
app/src/
├── main/
│   ├── assets/dictionary.sqlite        # Pre-populated 111,199-word English SQLite DB
│   ├── cpp/
│   │   ├── CMakeLists.txt              # Builds libLavenshtein.so (-O3, 16 KB page size)
│   │   ├── levenshtein.c               # Levenshtein DP + sqlite3_extension_init
│   │   └── sqlite3ext.h                # Official SQLite loadable-extension API header
│   └── java/com/example/roomnativefuzzysearch/
│       ├── MainActivity.kt             # Edge-to-edge Compose host
│       ├── MyDatabase.kt               # WordEntry, WordDao, BundledSQLiteDriver & SQL builder
│       ├── DictionaryViewModel.kt      # Debounced search StateFlow + Paging 3 stream
│       └── ui/
│           ├── DictionaryScreen.kt     # Dictionary list, search bar & detail bottom sheet
│           └── Theme.kt                # Editorial Light & Dark Material 3 theme
├── test/                               # JVM unit tests (SQL query thresholds & sense parser)
└── androidTest/                        # Instrumented DB/JNI tests + 200-step UI monkey suite
```

---

## Build & Run Tests

**Requirements:** Android Studio Ladybug+ / AGP 9.1+, JDK 17+, Android SDK 36, NDK + CMake 3.22.1.

```bash
# Assemble debug APK (compiles Kotlin + native C libLavenshtein.so for all ABIs)
./gradlew :app:assembleDebug

# Run fast JVM unit tests
./gradlew :app:testDebugUnitTest

# Run instrumented Room + native extension + UI monkey stress tests on a connected device/emulator
./gradlew :app:connectedDebugAndroidTest
```
