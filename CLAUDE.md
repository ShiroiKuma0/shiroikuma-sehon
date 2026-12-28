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
- **The first “/p” was `0.0.0+015` on 2026-12-28.** So from now on no build starts before the
  version step is proposed in the form of the own-versioning skill and 白い熊 has answered.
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
  supplies the colours and the page margins. (The preview lays the theme’s colours over a
  copy of a page, as the reader does; that copy is no part of the book.)
- **The text of a book is never rewritten** — no letter, no punctuation, no soft hyphen. The
  normaliser counts the letters and the dead links before and after (`ChangeReport.textKept`,
  `brokenBefore`/`brokenAfter`); a change that makes them differ on a real book is a bug.
- **The normaliser** is `core/…/epub/Normaliser.kt` with `css/DeclarationFilter.kt`,
  `xhtml/Splitter.kt`, `xhtml/TextStats.kt`; no DOM, tolerant scanners that copy everything
  and change what a rule names. Its sheet `shiroikuma-sehon.css` stands **first** — in every
  head and among the sheets of the package — with the weakest selectors, so that what the book
  still says wins; the paragraph class is `skp`, without a hyphen (the reader’s paged view
  counts a hyphen in a class as one selector more). Only the base text loses its font.
  `./gradlew :core:test` runs it over the EPUBs of `samples.dir` and a sample of `library.dir`
  (`SEHON_EPUB_COUNT` sets how many; `SEHON_EPUB_OUT` keeps the results) and prints counts only.
- **What the app writes must be XML to a strict reader.** The scanners are tolerant and take
  the app’s own broken output back without a word, so a test that reads a result with them
  proves nothing about it: `EpubFixtures.wellFormed` (the JDK’s parser) is run over the package
  file, the NCX, the nav and the pages, on the fixtures and on the real books. `Doc(text, xml =
  true)` is for a package file or an NCX — there a `meta` has content; a page is HTML. After a
  change to the normaliser, Calibre’s checker is a second opinion (plan 11.2.13).
- **A book’s archive is packed at one level and read back** (`epub/EpubWriter.kt`): the level
  is never changed between two files — on Android that gave packed data that could not be
  unpacked (`0.0.0+013`; the PC does not show it) — and `close()` unpacks every file again and
  compares it with what was put in. Book code that must hold on the phone is tried on the
  phone’s own runtime, without an app: the core as a dex, run with `app_process` (plan 11.2.12).
- **An EPUB opened again from one of the two directories gets its metadata alone**
  (`epub/EpubMetaWriter.kt`): every other entry keeps its bytes, so that the reader’s place
  holds. Converting a library book anew is stage 7.7 of the plan.
- **The Library tab** lists the Library directory from its file names (`store/LibraryIndex.kt`,
  `core/…/library`); “Read metadata” opens each PDF and EPUB once and keeps the metadata it
  carries in the app’s own file `library-index.tsv`. **The tab changes no file, and there is no
  bulk edit** (白い熊, 2026-12-27: “if it's wrong we'll fix it individually.”): a book is set
  right one by one, in the form. What a file carries is called its **metadata**, never “inside”.
- **A pill or a chip is never cut** (白い熊, 2026-12-27: “All pills must show their full text, or
  be given a shorter name that fits - or flash the full text on long-hold.”): its name fits, or
  wraps onto a second line inside it; a long hold flashes what it is for.
- **A file of the library is renamed by 白い熊 書籍閲覧 alone** — never by this app. The reader
  knows a book by its file name, and a rename by another app deletes its position, highlights,
  notes, shelves and tags there. The app asks the reader (`rename_book` of the provider
  `shiroikuma.shosekietsuran.automation`; the contract is in the plan, 4.5.10) and changes
  nothing without its “OK”; it never touches the reader’s `renames.jsonl`. **A run of renames
  shows “old ⇒ new” for every file first**, each with a switch (白い熊, 2026-12-27: “I want to see
  an xxxxx => XXXXXXX confirmation screen … before these are passed on to Shosekietsuran.”).
  Only what is plainly a slip is proposed (`core/…/meta/NameFix.kt`).
- **A book’s name is never gone from the Library directory.** A book is written under a
  temporary name that begins with a dot and ends in “`.sehon-part`”, and gets its name when
  complete. A book that is there already under that name is never deleted to make room: the new
  bytes are written into the file where it lies (`store/Output.kt`). A reader scan that found
  the name missing would delete everything it keeps for the book.
- **An edit that changes a library book’s name** writes the metadata into the file under its
  old name first, then asks the reader to rename it (白い熊, 2026-12-27: “first save the metadata
  into the old file, then rename, there should be no loss.”).
- **The Library directory is listed once and again only on 白い熊’s word** (白い熊, 2026-12-27:
  “can't we keep old data, and have a re-read button?”): the list and the files’ addresses are
  kept (`library-index.tsv`, `library-addresses.tsv`); what the app saves or has renamed is
  entered as it happens.
- **The lookup is the only thing that uses the network**, and only on a tap. No key, no account,
  no contact details in the User-Agent. Whatever permission a library adds beyond `INTERNET`,
  `POST_NOTIFICATIONS` and the batch’s foreground service is removed in the manifest; check with
  `aapt2 dump permissions` after every change of dependencies. AndroidX Core’s own
  `shiroikuma.sehon.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` is no such permission: the app
  declares it for itself, at signature level, and it grants nothing.
- **DRM is detected and refused with an explanation; nothing is circumvented.**
- Nothing is copied from 白い熊 書籍閲覧 (AGPL). Parts taken from 白い熊 読書 (GPL-3.0, libmobi
  LGPL-3+) keep their licence headers and are listed in `licenses/NOTICE.txt`.
