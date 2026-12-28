<div align="center">

<img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher_foreground.png" width="120" alt="白い熊 製本 icon" />

# 白い熊 製本

**A bookbinder for bought ebooks, on the phone, in black and yellow: the metadata set, the file named by a template, and every book that is not a PDF made into one clean EPUB.**

**📥 Latest release: [`0.0.0+015`](https://github.com/ShiroiKuma0/shiroikuma-sehon/releases/latest)** — [all releases »](https://github.com/ShiroiKuma0/shiroikuma-sehon/releases)

</div>

---

白い熊 製本 (*seihon*, bookbinding) does on the phone what a desktop ebook manager did before a
book went into the library. This is not a fork: the app is written from scratch, in Kotlin and
Jetpack Compose. Everything it does to a book happens on the phone.

## What it is for

- **A PDF** keeps its pages as they are. Its metadata is edited, and it is saved under the
  templated name.
- **Every other ebook** — EPUB, FB2 and FB2.ZIP, MOBI and AZW3, LIT, DOCX, ODT, RTF, DOC, HTML, HTMLZ,
  TXT — gets its metadata edited, is converted to a normalised EPUB, and is saved under the
  templated name. The converter strips what a shop’s file brings along: it writes no colour of its
  own, and the reader supplies the colours and the page margins.
- **The file name** is “Title (Authors) -- Prefix[Number] (Year) Tags”, the number standing for
  the book’s language.
- **The source file is never modified or deleted.**
- **Books protected by DRM are refused, with an explanation.** Nothing is circumvented.

## What works now

**The library is listed and checked** (since `0.0.0+007`). The Library tab shows every book of
the Library directory from its file name, with a search field, the share of PDFs and EPUBs,
and a tap that opens a book for editing. “Read metadata” opens every PDF and EPUB once and
reads the metadata it carries; after it, chips show the books whose file name and metadata disagree,
the books without their tags, authors written in several ways, restricted, locked and unreadable
files, and names that are not in the template. A name is read as far as it can be: a part the
template does not have is passed over (since `0.0.0+010`). “Rename” lists the names with a plain
slip — a language code behind the number, a bracket that was not closed — as “old ⇒ new”, each
with a switch, and passes the chosen ones to 白い熊 書籍閲覧, which renames the files and carries
each book’s place, highlights and notes over (since `0.0.0+011`). The list is kept between
sessions and shown at once; “List the directory again” reads the directory anew (since
`0.0.0+012`). The tab itself changes no file: a book is set right one
by one, in its form. The head of the screen scrolls away with the list; a chip or a pill, held,
says what it is for (since `0.0.0+009`).

**PDFs are saved** (since `0.0.0+004`). A book is opened — from the app, by sharing it, or by
opening it with the app — and its form is filled in from the file and its name. “Save to Library” and
“Save to Export” copy the PDF into the directory named and append its new metadata to it: the Info dictionary and a
block of XMP in the vocabulary Calibre uses. The pages are not rewritten; the saved file starts
with the bytes of the original. A PDF that carries restrictions of its maker — no printing, no copying, no changes — but opens
without a password is written to like any other (since `0.0.0+006`): what is added is encrypted
with the file’s own key, and the encryption and the restrictions stay as they are. A PDF that
needs a password, one locked by DRM and one whose table of objects cannot be read are refused
with the reason.

**EPUBs are converted** (since `0.0.0+013`). “Convert” makes the book into an EPUB that reads
well in 白い熊 書籍閲覧 on a black page: the base text without a font, size, colour, margins or
line height of its own; headings, boxes and a chapter’s first letter with their fonts; no
backgrounds, no justified text, no “`!important`”; the colours the book chose kept and made
readable on black; no text file over the limit (55 kB), each entry of the contents at the start
of a file; notes marked so that the reader shows them where they are called; the package as
version 3 with both tables of contents. The text itself is never rewritten — its letters are
counted before and after. A preview shows a page of the result and the list of what was
changed; only then is the book saved, into the Library or the Export directory. The cover
stands in the form: the book’s own, or a picture from the phone chosen with a tap on it
(since `0.0.0+014`). A written book is read back before it is handed on, and its package is
valid XML to a strict program such as Calibre (since `0.0.0+015`). An EPUB opened again from one of the two
directories gets its metadata alone, and every other byte of it stays. A locked EPUB is
refused with the kind of lock named; nothing is circumvented.

Converting the other kinds and the lookup come with the next builds;
“`CHANGELOG-shiroikuma.md`” says what each build brings.

- **Home** — “Open a book”, and the lists “Books made” and “Library” under the house tab bar.
- **Settings** — the output and backup directories, the file name with its language table, the
  values for converted books, and the lookup’s providers.
- **白い熊 製本 UI** — every colour, font and measure of the app, settable; the app’s language
  (日本語, English); diagnostics, off by default; export and import of the settings.

## Permissions

Notifications, for the notice that shows while a diagnostic recording is on. The lookup, when it
comes, will be the only thing that uses the network, and only on a tap.

## Building

JDK 21 and the Android SDK (compile SDK 37.2).

```
./gradlew :core:test
./gradlew :app:assembleRelease
```

A release is signed with the keystore named in a `keystore.properties` at the repository root
(`storeFile`, `keyAlias`, `storePassword`, `keyPassword`); without that file the release is built
unsigned.

## Licence

GPL-3.0-or-later — see “`LICENSE`”. Third-party parts are listed in “`licenses/NOTICE.txt`”.
