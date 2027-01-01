<div align="center">

<img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher_foreground.png" width="120" alt="白い熊 製本 icon" />

# 白い熊 製本

**A bookbinder for bought ebooks, on the phone, in black and yellow: the metadata set, the file named by a template, and every book that is not a PDF or a DjVu made into one clean EPUB.**

**📥 Latest release: [`0.6.0+000`](https://github.com/ShiroiKuma0/shiroikuma-sehon/releases/latest)** — [all releases »](https://github.com/ShiroiKuma0/shiroikuma-sehon/releases)

</div>

---

白い熊 製本 (*seihon*, bookbinding) does on the phone what a desktop ebook manager did before a
book went into the library. This is not a fork: the app is written from scratch, in Kotlin and
Jetpack Compose. Everything it does to a book happens on the phone.

## What it is for

- **A PDF or a DjVu** keeps its pages as they are. Its metadata is edited, and it is saved
  under the templated name. A PDF’s cover is its first page: a picture from the phone can be
  put in front of it, or in its place. A Kindle print replica (AZW4) is a PDF in a Kindle wrapper: the PDF
  is taken out as it is and treated the same way.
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
`0.0.0+012`). The head of the screen scrolls away with the list; a chip or a pill, held,
says what it is for (since `0.0.0+009`).

**The library is set right in bulk** (since `0.1.0+000`). Every run shows a page first — one
line a book with what changes in bold, all switched on — and does only what is left on.
“Add tags” writes the tags of a name into the PDFs that lack them. “Fix” sets name and
metadata of the books shown or marked right together: a tap on a line edits its proposal,
“Spellings” gives an author written in several ways one form, and a book whose author is
unknown is never proposed. The metadata goes into the file under its old name first; then
白い熊 書籍閲覧 renames it. Marked books can be deleted, after a question that names every
file. “Repair” (since `0.4.0+000`) makes an EPUB that holds a page of more than 500 kB anew —
its text to the letter, its own metadata, its pages cut to size — under its unchanged name;
the original is copied into the backup directory first.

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

**Every other kind is converted** (since `0.2.0+000` and `0.3.0+000`). A book that is no
EPUB is made into a plain one first and then goes the way of every EPUB: FictionBook
(“.fb2”, “.fb2.zip”) with its notes marked, Microsoft Reader (“.lit”), Kindle (“.mobi”,
“.azw3”) through libmobi — built without its decryption —, Word (“.docx”, “.doc”),
OpenDocument (“.odt”), “.rtf”, HTML, zipped HTML and plain text, whose encoding is found
where it is not named. A locked book and a document locked with a password are refused.

**DjVu books get their metadata** (since `0.3.0+000`), as PDFs do: it goes into the
annotations the whole document shares, where DjVuLibre and 白い熊 書籍閲覧 read it. No page
is touched; every part but that one is copied byte for byte.

**“Look up”** (since `0.4.0+000`) asks Open Library, the Deutsche Nationalbibliothek, NDL
Search and openBD for the book — by its ISBN, or by its title and first author — on a tap,
and shows what each knows. A chosen entry is laid beside the form field by field, each with a
switch; only what is switched on is taken. No key, no account.

**Several books at once** (since `0.4.0+000`). Files shared or picked together open as a
list: the file, the name it will get, a switch, a tap to edit, tags and a language for all.
One run saves them; nothing that is there already is written over, and a conversion that
does not keep every letter is not saved. A long run goes on with the window closed, behind a
notice with “Stop”.

**A PDF’s cover** (since `0.5.0+000`). “Book details” shows a PDF’s first page as its
cover, full screen on a tap. A picture from the phone can become the first page — in front
of it, or in its place — when the PDF is saved; it is appended like the metadata, so no byte
of the file changes. A PDF with its maker’s restrictions keeps its pages.

**Kindle print replicas** (since `0.4.2+000`). An AZW4 is a PDF in a Kindle wrapper: the PDF
is taken out unchanged when the book is opened, and is a PDF from then on.

**A file dialog of its own** (since `0.6.0+000`). Every file and every directory is chosen in
the app’s own dialog: five looks, the order, hidden files, the places, a path to be typed, a
grip for a long list, and a search through every directory below the open one — by name, by
tags, codes and years, or by a regular expression. It needs “All files access”; without it,
Android’s picker stands in.

**A share dialog of its own** (since `0.6.0+000`), for the recorded diagnostics: pills that can
be ordered, hidden and edited — name, icon, colours —, and direct targets inside other apps.

“`CHANGELOG-shiroikuma.md`” says what each build brings.

- **Home** — “Open a book”, and the lists “Books made” and “Library” under the house tab bar.
- **Settings** — the output and backup directories, the file name with its language table, the
  values for converted books, and the lookup’s providers.
- **白い熊 製本 UI** — every colour, font and measure of the app, settable; the app’s language
  (日本語, English); diagnostics, off by default; export and import of the settings.

## Permissions

- **All files access** — for the app’s own file dialog and the directories chosen in it. It is
  asked for when the app is started by hand; “Not now” goes on with Android’s picker.
- **Notifications** — the notice of a diagnostic recording, and the notice of a long run.
- **Network** — for “Look up” alone, and only on a tap. Nothing is sent but the ISBN, or the
  title and the first author.
- **Foreground service** and **wake lock** — so that a run over several books goes on while
  the window is closed and the phone sleeps. Held for the length of such a run alone.

## Building

JDK 21 and the Android SDK (compile SDK 37.2), with NDK 25.1.8937393 and CMake 3.22.1 for the
Kindle bridge.

```
./gradlew :core:test
./gradlew :app:assembleRelease
```

A release is signed with the keystore named in a `keystore.properties` at the repository root
(`storeFile`, `keyAlias`, `storePassword`, `keyPassword`); without that file the release is built
unsigned.

## Licence

GPL-3.0-or-later — see “`LICENSE`”. Third-party parts are listed in “`licenses/NOTICE.txt`”.
