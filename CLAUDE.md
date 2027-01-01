# 白い熊 製本 — shiroikuma-sehon

## What this is

An own Android app, not a fork: what desktop Calibre did for 白い熊’s bought ebooks, done on the
phone. A PDF or a DjVu gets its metadata edited and is saved under the templated name (so does
the PDF a Kindle print replica, AZW4, wraps). Any other
ebook (EPUB, FB2/FB2.ZIP, MOBI/AZW3, LIT, DOCX/ODT/RTF/DOC, HTML/HTMLZ, TXT) gets its metadata
edited, is converted to a normalised EPUB, and is saved under the templated name — ready for
白い熊 書籍閲覧.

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

- `core/` — module `:core`, **pure Kotlin/JVM, no Android imports** (the LIT reader and
  the office converters, taken from 白い熊 読書, are Java). Everything that touches a
  book’s bytes: packages `meta`, `pdf`, `djvu`, `epub`, `css`, `xhtml`, `input`, `drm`, `lookup`,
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
- **The title of the publication keeps its article in front; only the file name moves it to
  the end** (白い熊, 2026-12-28: “Only the filename should be modified into ‘Art of war, the’,
  the title of the publications must stay ‘The art of war’.”). The form’s title field and
  what is written into the book are `FileName.title(meta)`; the name and the sort entry
  (`calibre:title_sort`) are `FileName.nameTitle(meta)`. A title that comes in the name’s form
  — from a library name, or from metadata an earlier build wrote — is set upright when the
  book is opened (`TitleForm.articleFirst`, `Prefill`).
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
  carries in the app’s own file `library-index.tsv`. **Edits and renames in bulk are done where they make sense** (白い熊, 2026-12-28:
  “There is no no-bulk-edit rule. We need bulk-edits and renames where they make sense - all
  through Shosekietsuran.”): a rename goes through the reader, always; what is written into a
  file leaves its name and everything the reader keeps for it alone. Each bulk run shows a page
  first — one line a book with what changes in bold, all switched on — and writes only what is
  left on. So far: “Rename”, “Add tags” (PDFs; the tags alone, `PdfWriter.update(tagsOnly)`),
  “Fix” and the deletion of marked books (`LibraryIndex.delete`), which asks with every name.
  **“Fix”** (白い熊, 2026-12-28: “a bulk rename dialog where we can also click individual lines
  and fix the metadata”) sets name and metadata of the books shown or marked right together:
  `core/…/library/BookFix.kt` proposes, a tap on a line edits the proposal, and the run
  (`LibraryIndex.fix`) writes the metadata under the old name first, then asks the reader to
  rename. The chip “Author unknown” (`Finding.NOBODY`) finds the names with a stand-in author.
  **A book whose author is still unknown is never proposed** (白い熊, 2026-12-28: “definitely
  never propose to ‘Fix’ with author ‘Unknown’”): its line is off until 白い熊 edits it, sets an
  author for all lines (“Set for all”), or switches it on to fix the rest alone; a stand-in is
  never written into a file (`BookFix.merged`). The app proposes no series or publisher as an
  author (白い熊: “Leave to me.”). “Spellings — N” on that page sets one form for an author
  written in several ways (`LibraryCheck.spellings`): forms with the same words in another
  order are joined by themselves, forms that differ by a word or an initial — two people,
  perhaps — only where 白い熊 picks one. What 白い熊 書籍閲覧 would refuse to rename
  (`core/…/library/ReaderNames.kt`; plan 4.5.10.2) is off on both pages and says why, but can
  be switched on: the reader is the judge. The check goes by the reader’s build as it is
  installed (`LibraryIndex.readerBuild`): from `1.0.62+024` on (version code 660054) it reads
  DjVu and takes “#” and “?” in a name (plan 4.5.10.4).
  A run over many PDFs appends to each file where it lies (`core/…/pdf/PdfAppend.kt`): no
  listing of the directory, no copy, the file cut back to its old length where the writing
  fails. A listing of the Library directory takes seconds — nothing done per book may list it;
  an address comes from the kept list (`LibraryIndex.uri`).
  What a file carries is called its **metadata**, never “inside”.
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
  Only what is plainly a slip is proposed (`core/…/meta/NameFix.kt`): a bracket not closed, a
  language’s code behind the number, and a title that begins with its article (白い熊,
  2026-12-28: “I thought we'll have a mass rename tool (through Shoseki...) to fix these names
  first.”). The question is a page, one line a book, all switched on (白い熊, 2026-12-28). The dialog “The name has changed” also offers
  “Keep the old name”: the metadata goes into the file, and nothing is renamed.
- **A book’s name is never gone from the Library directory.** A book is written under a
  temporary name that begins with a dot and ends in “`.sehon-part`”, and gets its name when
  complete. A book that is there already under that name is never deleted to make room: the new
  bytes are written into the file where it lies (`store/Output.kt`). A reader scan that found
  the name missing would delete everything it keeps for the book.
- **No file is written into without a word** (白い熊, 2026-12-28: “So it overwrites the file
  without warning? Wrong.”). A book opened again from one of the two directories and saved
  there under its own name is that very file: the form says so (the File block, the pill “Save
  into this file”), and the save asks first (`into` in `ui/BookFormScreen.kt`).
- **An edit that changes a library book’s name** writes the metadata into the file under its
  old name first, then asks the reader to rename it (白い熊, 2026-12-27: “first save the metadata
  into the old file, then rename, there should be no loss.”).
- **The Library directory is listed once and again only on 白い熊’s word** (白い熊, 2026-12-27:
  “can't we keep old data, and have a re-read button?”): the list and the files’ addresses are
  kept (`library-index.tsv`, `library-addresses.tsv`); what the app saves or has renamed is
  entered as it happens.
- **The lookup** is `core/…/lookup` (`Isbn`, `Json`, `Lookup`: Open Library, the Deutsche
  Nationalbibliothek over SRU with MARC21, NDL Search over OpenSearch, openBD by ISBN alone) and
  `ui/LookupDialog.kt`. It sends the ISBN, or the title and the first author, and nothing
  else; what comes back is shown field by field and goes into the form only where 白い熊
  switches it on. Live trials are made with well-known public books alone, never with a book
  of the library. `LookupTest` runs on made-up answers, without the network.
- **Several books at once** are `store/Batch.kt` and `ui/BatchScreen.kt`: files shared
  together (`SEND_MULTIPLE`) or picked together. The run saves each book as the form would —
  a kept kind with its metadata, the others through `Convert.make` — never over a name that
  is there, and never a conversion that loses a letter or breaks a link.
- **A long run** — the batch, the repair — stands behind `work/RunService.kt` (`Runs`): a
  foreground service of the app’s own, type `dataSync`, with a notice and “Stop”, and a wake lock
  held for the length of the run (白い熊, 2026-12-28: “Do 3.1.-3.3.”). No WorkManager (it would
  bring a database, a boot receiver and permissions to strip). The work is done by the run itself; the service only holds the app in the
  foreground. While `Runs.on`, the form does not convert or save: both work in the same
  place of the cache.
- **Library repair** (`LibraryIndex.repair`, “Repair” in `ui/LibraryList.kt`): the index
  keeps, for an EPUB, the size of its largest page and whether the app made it
  (`LibraryBook.largest`, `made`; a line of an earlier build has neither and the book is read
  once more). `Finding.OVERSIZED` is a page over `LibraryCheck.OVERSIZE` (500 KB). A repair
  copies the original into the backup directory first — which must lie outside the library,
  and where nothing is written over —, makes the book anew with the metadata it carries, and
  writes it into the file where it lies, only where every letter is kept and no link broken.
  `RealEpubsTest.theLibrarysOversizedBooksAreRepaired` does the same on the PC
  (`SEHON_REPAIR_COUNT` says how many).
- **The lookup is the only thing that uses the network**, and only on a tap. No key, no account,
  no contact details in the User-Agent. Whatever permission a library adds beyond `INTERNET`,
  `POST_NOTIFICATIONS`, the batch’s foreground service (`FOREGROUND_SERVICE`,
  `FOREGROUND_SERVICE_DATA_SYNC`), `WAKE_LOCK` and
  `MANAGE_EXTERNAL_STORAGE` (the file dialog) is removed in the manifest; check with
  `aapt2 dump permissions` after every change of dependencies. AndroidX Core’s own
  `shiroikuma.sehon.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` is no such permission: the app
  declares it for itself, at signature level, and it grants nothing.
- **Every place on the disk is asked for in the app’s own file dialog, every share goes through its
  own share dialog** (白い熊, 2026-12-31; the black-yellow-theme skill, “File dialog” and “Share
  dialog”). `sk/SkFileChoice.kt` is the one way in: `rememberDirectoryChoice`,
  `rememberSaveChoice`, `rememberFileChoice`, `rememberFilesChoice`; `SkShare.open` the one way
  out. Nothing else opens a picker or a chooser. Without “All files access”, which is asked for
  at every start by hand (`SkAccessAtStart`), Android’s picker stands in. The `sk/SkFile*`,
  `sk/SkShare*` and `sk/SkTag*` files come from 白い熊 走査; the rules of names and searches
  (`SkTagNames.kt`) are those of 書類管理 and are never changed here.
- **A directory’s address has two forms**: a real path (`file://`), from the app’s own dialog, and
  a tree address, from Android’s picker or an earlier build. Whatever touches a book’s file goes
  through `store/Docs.kt`, which takes both; `DocumentsContract` stands nowhere else but in
  `sk/SkFiles.kt`.
- **DRM is detected and refused with an explanation; nothing is circumvented.**
- **A book that is no EPUB is made into a plain one first, then normalised like any EPUB**
  (`store/Convert.kt`; the kinds are `Convert.KINDS`): a FictionBook by
  `core/…/input/Fb2ToEpub.kt` — a file per section, the notes body as `epub:type="footnote"`,
  no letter changed —, a Microsoft Reader book by `input/LitToEpub.kt` over the Java reader in
  `core/src/main/java/…/input/lit`, a Kindle book by libmobi (`app/src/main/cpp`,
  `mobi/LibMobi.kt`; NDK 25.1.8937393, CMake 3.22.1). **libmobi is built without its
  decryption** — no `USE_ENCRYPTION`, no `encryption.c` — and a locked book is refused before
  it is read; a LIT keyed to its owner is refused, the sealed kind, whose key lies in the file,
  is opened (plan 6.17). `:core:test` converts the samples’ FB2 and LIT;
  `SEHON_KINDLE_EPUBS` names a directory of EPUBs the bridge made on the PC (the command
  stands at the head of `sehon_mobi.c`), which the same test then normalises.
- **Office documents, pages and texts** go the same way (`Convert.KINDS` now holds every kind
  that is not kept): DOCX, ODT, RTF and DOC by `input/OfficeToEpub.kt` over the Java
  converters in `core/src/main/java/…/input/office` (from 白い熊 読書; `Office.java` stands
  for what they needed of that app), HTML and HTMLZ by `input/HtmlToEpub.kt`, TXT by
  `input/TextToEpub.kt`; the last two write through `input/PlainEpub.kt` and find an
  encoding that is not named with `input/TextCharset.kt`. **A document locked with a password
  is refused** (`EpubTrouble.PASSWORD`). The converters read XML with `org.xmlpull.v1`: on
  the phone that is Android’s own parser, so `:core` has kXML as `compileOnly` and for its
  tests alone — **the app carries no XML parser**. `SEHON_DOCUMENTS` names a directory of
  documents for `:core:test` to convert (one book made into every kind with Calibre and
  LibreOffice; the library holds one DOC and nothing else of these kinds).
- **A DjVu is kept, like a PDF** (`BookKind.keeps`): its metadata alone is written
  (`core/…/djvu`: `DjvuDoc`, `DjvuAnno`, and the coder `Bzz`/`Zp` after DjVuLibre). The
  metadata goes into the annotations the whole document shares — `(metadata …)` and XMP in
  the part “`shared_anno.iff`”, where DjVuLibre and 白い熊 書籍閲覧 read it; a document without
  that part gets one, at the second place of the directory. **No page is touched and no
  `INCL` is added to one**: every part but that one is copied byte for byte, and only the
  directory is written anew. A result is read back before it takes the book’s place
  (`Output.saveDjvu`). An indirect document is refused. `SEHON_DJVU_CHECK` names a program
  that opens a result with DjVuLibre as a second opinion (its source is
  `.scratch/djvu-check.c`); `RealBooksTest.theLibrarysDjvus` runs every DjVu of
  `library.dir` through the writer.
- **A Kindle print replica (AZW4) is the PDF it wraps** (`core/…/input/KindleReplica.kt`,
  `Convert.unwrapped`; 白い熊, 2026-12-29): the PDF is taken out when the book is opened — in
  the form and in a batch alike —, no byte of it changed, and from then on the book is a PDF
  (`Opened.replica`). It is always a new book where it is saved: the Kindle file is only read,
  and its origin in one of the two directories is dropped, so that it is never written into or
  renamed. Only a book that is stored plain and not locked is told as a replica; a locked one
  stays a Kindle book and is refused when converted. A replica with more than one table is
  left alone. `RealBooksTest.theLibrarysPrintReplicas` runs the real ones.
- **A PDF’s cover is its first page** (白い熊, 2026-12-29): the form shows it
  (`Convert.firstPage`), and a picture chosen for it becomes the first page at the save —
  in front of the first page, or in its place (`core/…/pdf/PdfCover.kt`,
  `PdfWriter.update(cover = …)`). This is the one thing that changes what a PDF’s pages are,
  and it is done as the metadata is: appended, no byte of the file changed. In front, the
  root of the page tree is written anew and the page labels are moved one on; in place, the
  first page’s own object number is written anew, so that what names the first page still
  finds it. **A PDF with its maker’s restrictions gets no cover** (`PdfTrouble.RESTRICTED`).
  The update is read back — first page, picture, count — before it is handed out.
  `RealBooksTest.theLibrarysPdfsTakeACover` runs every real PDF both ways; `SEHON_PDF_OUT`
  keeps results for Poppler, MuPDF and Ghostscript to open.
- **A tap on the cover in the form shows it full screen** (`CoverView` in
  `ui/BookFormScreen.kt`; 白い熊, 2026-12-29); the pill beneath it chooses another picture.
- Nothing is copied from 白い熊 書籍閲覧 (AGPL). Parts taken from 白い熊 読書 (GPL-3.0, libmobi
  LGPL-3+) keep their licence headers and are listed in `licenses/NOTICE.txt`.
