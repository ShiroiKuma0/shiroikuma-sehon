# 白い熊 製本 — shiroikuma-sehon

## What this is

An own Android app, not a fork: what desktop Calibre did for 白い熊’s bought ebooks, done on the
phone. A PDF gets its metadata edited and is saved under the templated name. Any other ebook
(EPUB, FB2/FB2.ZIP, MOBI/AZW3, LIT, DOCX/RTF/TXT/HTML) gets its metadata edited, is converted to a
normalised EPUB, and is saved under the templated name — ready for 白い熊 書籍閲覧.

- Label `白い熊 製本`, UI page `白い熊 製本 UI`, app ID and namespace `shiroikuma.sehon`.
- Kotlin, Jetpack Compose, `minSdk 26`, `arm64-v8a`. Two modules (below).
- Licence GPL-3.0-or-later; third-party parts in `licenses/NOTICE.txt`.
- English and Japanese, both complete in every build. No Czech (白い熊, 2026-12-27);
  `res/xml/locales_config.xml` lists `ja` and `en`.

The plan, with every decision 白い熊 took and the research behind it, is
`~/.claude/plans/sehon-plan.md`. Read it before starting a stage (its section 7); section 10 is
the house form of the app, section 11 the research notes. `CHANGELOG-shiroikuma.md` says which
stages are in.

## Repository

- Own project: branch `main` only, no upstream, no mirror branch, tracking `none`.
- `origin` is `ShiroiKuma0/shiroikuma-sehon` on GitHub, public, made at the first “/c”
  (2026-12-27). Default branch `main`.
- Commit and release are the global skills “c” and “p”, with the sheet
  `~/.claude/skills/up/repos/shiroikuma-sehon.md`; “up” has nothing to do here. No local skills.
- Never commit to be pushed, and never push, unless 白い熊 says so.

## Version and build

- Own numbering: `<APP_VERSION>+<NNN>`, first build `0.0.0+000`, version code 1.
- **Until the first publish (“/p”) the version stays `0.0.0` and every build only raises the
  counter** (白い熊, 2026-12-27: “For 2nd and further builds we keep increasing only the build
  counter. We’ll switch to own-versioning proposal after first publish only.”). No version step
  is proposed until then. **From the first “/p” on, the own-versioning skill applies: the step is
  proposed and confirmed before every build.**
- No stage of the plan moves the version by itself.
- `gradle.properties` holds `APP_VERSION`, `BUILD_NUMBER` (the `+NNN` of the next build, back to 0
  whenever `APP_VERSION` rises) and `FORK_VERSION_CODE` (one higher per build, never reset).
- Build, sign, copy to `~/tmp` and raise the counters:
  `JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 ./gradlew buildFork < /dev/null`
  The artefact is `~/tmp/shiroikuma-sehon_<version>_arm64-v8a.apk`; `buildFork` refuses to
  overwrite one.
- `assembleRelease` alone compiles and signs without copying or counting — use it for checks.
- Unit tests: `./gradlew :core:test` (the book code) and `./gradlew :app:testDebugUnitTest`.
- Signing reads the gitignored `keystore.properties`, which names the keystore
  (`~/.android-keystores/sehon.jks`, alias `sehon`) and holds its password. The password stands
  nowhere else but in the registry of keystores — no password file beside the keystore
  (白い熊, 2026-12-27), and never here, in a commit or in a chat.
- JDK 21, Gradle 9.9.4, AGP 9.5.3, Kotlin 2.5.0, compile SDK 37.2, `targetSdk 37`.

## Where things live

- `core/` — module `:core`, **pure Kotlin/JVM, no Android imports**. Everything that touches a
  book’s bytes: packages `meta`, `pdf`, `epub`, `css`, `xhtml`, `input`, `drm`, `lookup`,
  `report` under `shiroikuma.sehon.core` (plan 3.3). Unit-tested on the PC.
- `app/` — module `:app`, `shiroikuma.sehon`: `sk` (the look, carried from 白い熊 走査), `diag`,
  `ui` (the screens of plan 10.4), `work`, `store`, storage access, the libmobi bridge.
- Tests against real books read the library’s path from the key `library.dir` in the gitignored
  `local.properties` and are skipped without it.

## Rules of this app

- **The look** is the black-yellow-theme skill, applied in full on every surface; the UI page is
  “白い熊 製本 UI”, and the app has a settings screen of its own in the same form.
- **No colour outside the role table.** No colour is written in XML; every item has a role,
  settable on the UI page; `#FFFF00` and `#000000` are written once, in the role table.
- **Complete Japanese.** Every user-visible string exists in `values` and `values-ja` in the same
  change; the key sets (plurals and arrays included) are compared before a build is called done.
- **No file the app writes on the phone ends in “.log”** — diagnostics, work files, reports.
- **“Directory”, never “folder”**, in every language, in code and in strings.
- **No book, title or author of 白い熊’s library in the repository** — fixtures are synthetic.
  **The tags are the exception** (白い熊, 2026-12-27: “We can output the tags in a public
  repository - this isn't secret info.”): `app/src/main/assets/tags.txt` holds the library’s tags
  with their counts and is tracked. It is written on the PC by `./gradlew :core:updateTags` from
  the names under `library.dir` (`local.properties`) — run by hand when the library has new tags,
  never by a build. The form offers them (`store/Library.kt`), together with the tags and authors
  of the books the app itself has made. There are two directories to save into
  (白い熊, 2026-12-27): the Library directory, which the reader reads from, and the Export
  directory. The form lists the names in both when it opens, to warn of a book that is there
  already; no book of the library is opened for that. Tests against the real library and the sample books read
  `library.dir`, `samples.dir` and `pdfs.dir` (PDFs as they were bought) and print counts only.
- **The converter strips; it never writes yellow and never uses `!important`.** The reader
  supplies the colours and the page margins.
- **The source file is never modified or deleted.** A book is written under a temporary name
  (“`.sehon-part`”) and renamed when complete; a library file’s name is final at the first save,
  because renaming it loses the reading position in 白い熊 書籍閲覧.
- **The lookup is the only thing that uses the network**, and only on a tap. No key, no account,
  no contact details in the User-Agent. Whatever permission a library adds beyond `INTERNET`,
  `POST_NOTIFICATIONS` and the batch’s foreground service is removed in the manifest; check with
  `aapt2 dump permissions` after every change of dependencies. AndroidX Core’s own
  `shiroikuma.sehon.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` is no such permission: the app
  declares it for itself, at signature level, and it grants nothing.
- **DRM is detected and refused with an explanation; nothing is circumvented.**
- Nothing is copied from 白い熊 書籍閲覧 (AGPL). Parts taken from 白い熊 読書 (GPL-3.0, libmobi
  LGPL-3+) keep their licence headers and are listed in `licenses/NOTICE.txt`.
