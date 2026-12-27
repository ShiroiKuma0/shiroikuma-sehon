# 白い熊 製本 — changelog

## 0.0.0+006 — 2026-12-27

### 白い熊 製本

- **Restricted PDFs are written to.** A PDF whose maker forbade printing, copying or changes,
  but which opens without a password, was refused until now. Its text strings are encrypted,
  so the title, the authors, the tags and the block of XMP are now encrypted with the file’s
  own key before they are appended — RC4 with 40 to 128 bits, AES with 128 and with 256 bits.
  The form is also filled in from such a file’s own metadata.
- **Nothing is removed from such a file**: it keeps its encryption and its restrictions exactly
  as they were.
- **A PDF that needs a password is still refused**, and the text of the refusal now says so.

## 0.0.0+005 — 2026-12-27

### 白い熊 製本

- **Two directories to save into.** The settings have a “Library directory” — the one the
  reader reads from — and an “Export directory”, any directory of your choice. The directory
  set before is now the Export directory. The section is called “Directories”.
- **Two save pills in the book form**: “Save to Export” and “Save to Library”, each working
  once its directory is set; held while it is not, a pill says so. The form warns of a book of
  the same title and authors in either directory.
- **“Books made” says where a book went**: the directory’s icon and name stand in each line.
- **A tap on a line of “Books made” opens the book again for editing**, from where it was
  saved. If it has been moved or deleted since, the app says so.
- **Editing a book in place.** Saved back under the same name, the file is replaced after a
  question. Saved back under a new name, the app asks whether the old file is removed or both
  are kept — and says, for the library, that the reader takes a new name for a new book.
- A line of “Books made” names the kind of the source (“PDF”), no longer the source’s file name.

## 0.0.0+004 — 2026-12-27

### 白い熊 製本

- **PDFs are saved** — stage 7.2 of the plan. “Save” copies the PDF into the output directory
  under a temporary name, appends the new metadata to it, and gives it its name when it is
  complete. The pages are not rewritten: the saved file starts with the bytes of the original,
  and the source is only read.
- **What is written.** The Info dictionary gets the title, the authors joined with “&”, the tags
  as keywords, and the date of the change; what the file’s maker wrote there stays. The block of
  XMP gets title, authors, tags, publisher, date, language, description, the ISBN, the series
  and the sort forms, in the vocabulary Calibre uses; what the old block holds beyond that — the
  maker, a PDF/A mark — is kept. The title written is the one of the file name, subtitle
  included.
- **Every way a PDF lists its objects is read**: a classic table, a table that is a stream,
  both at once, a file laid out for the web, objects packed into object streams, bytes before
  the header. The update is written in the style of the file’s newest table, and is read back
  by the app before a byte reaches the output directory.
- **Refused, with the reason, and nothing saved**: an encrypted PDF (writing to those comes
  later), a PDF locked to a reader program or an account, and a PDF whose table of objects
  cannot be read.
- **A book that is there already.** The form says so under the name when the output directory
  holds a book of the same title and authors. A file of exactly the same name is replaced only
  after a question.
- **After the save** the book stands in “Books made”, and a dialog offers to bring 白い熊 書籍閲覧
  to the front.
- **The article moves to the end of the title** for English and German books — “The quiet
  harbour” becomes “Quiet harbour, the” — when a book is opened, and when its language is chosen
  in the form. A name already in the library’s form is left alone. The switch is “Article to
  the end” in the settings.
- The form reads a PDF’s title, authors and keywords through its table of objects, so also
  where they are packed away or written in hexadecimal.
- The “Cover” pill is not shown for a PDF, which has no cover of its own to set.

## 0.0.0+003 — 2026-12-27

### 白い熊 製本

- **Chosen and proposed tags are told apart.** What the book carries stands under the word
  “Chosen”, each tag a chip with a thick frame, bold, with its ✕ — or “None yet.”. Below it,
  under a line of their own, stand the proposals: thin, dim chips with a “+”. A tag that is taken
  leaves the proposals and the next one moves up. The dialog of “More tags” is built the same
  way: the chosen tags at the top, the whole list below. Authors are shown in the same two forms.
- Two colour roles for the proposals, “Proposed tag or author: frame” and “… : text”, settable
  on 白い熊 製本 UI.
- **A subtitle after a title that ends with its article follows a semicolon**: “Old lighthouse
  keeper, the; 12 short walks”. Otherwise it follows a comma, as before.

## 0.0.0+002 — 2026-12-27

### 白い熊 製本

- **The tags come with the app.** The library’s 176 tags, each with the number of books that
  carry it, are in the app itself (“`tags.txt`”, written on the PC from the names of the
  library’s books). The form shows them at once, without any directory chosen. The output
  directory is no longer read for tags and authors, and “Read the library’s names again” is gone
  from the settings. The tags and authors of the books the app makes are added to what is offered.
- **Home.** “Settings” is back as a pill, always there, and “白い熊 製本 UI” stands beside it. The ⋮
  menu and its long press stay.

## 0.0.0+001 — 2026-12-27

### 白い熊 製本

- **The form opens filled in.** A book is copied into the app’s own cache and read there: an
  EPUB’s package file, an FB2’s description, a Kindle book’s header, a PDF’s XMP block or its
  Info dictionary. Title, subtitle, authors, language, year, publisher, series, ISBN and
  description come from the file; a manuscript’s file name for a title, a program’s name for an
  author and a shop’s placeholder ISBN are passed over. “Last, First” is turned round, and a
  title is divided at “: ” or a dash into title and subtitle.
- **A name of the library’s own form is taken at its word.** A file already named “Title
  (Authors) -- [06][607][Number] (Year) Tags” gives title, authors, tags, language and year from
  its name, and the file adds the rest. Any other name — “Title (Author, Author) (site)” —
  only fills what the file leaves empty.
- **Subtitle**, a field of its own under the title. In the file name it follows the title after
  “, ” with a capital first letter, so that the name carries no “_” for a colon.
- **Tags from the library.** The app reads the names of the files in the output directory — one
  level of directories below it included — and learns the tags and the authors with the number of
  books that carry each. The form shows the most used tags as two lines of pills; “More tags”
  opens the whole list with a search field and its count, where a new tag can be typed too. A
  subject a book brings along becomes a tag only when it is one of the library’s. The list is in
  no file of the app: it is read again at every start, when the directory is chosen, and by “Read
  the library’s names again” in the settings.
- **Authors from the library.** While an author is typed, the library’s authors that match are
  offered as pills.
- **Home.** The “Settings” pill under the note about the output directory is gone; the note names
  the menu. A long press on the ⋮ button opens 白い熊 製本 UI. While a book is read in, the home
  screen says so.
- **Line height** of converted books is 1.00 by default, not 1.20.
- **LIT** (Microsoft Reader) is among the kinds the app opens.

## 0.0.0+000 — 2026-12-27

### 白い熊 製本

The first build: the skeleton. A book can be opened and its form filled in; nothing is saved yet.

- **The repository.** Two modules — “`:core`”, pure Kotlin/JVM, for everything that touches a
  book’s bytes, and “`:app`” — the signed release through `buildFork`, own numbering from
  `0.0.0+000`.
- **Opening a book.** By “Open a book” on the home screen, by sharing a file to the app, or by
  opening a file with it: PDF, EPUB, FB2 and FB2.ZIP, MOBI and AZW3, DOCX, ODT, RTF, DOC, HTML,
  HTMLZ and TXT. A file’s kind is told by its name first, then by its type; anything else is
  refused with a dialog that names the kinds the app takes.
- **The book form.** What the file is, then title, authors and tags as chips, the language as
  pills, the year, publisher, series with its number, ISBN and description — every field an
  explained row with its icon. The name the book will be saved under stands at the foot and
  follows the fields as they are filled in. “Save” (a PDF) or “Convert” (every other kind),
  “Look up” and “Cover” are there and do nothing yet; held, each says so.
- **The file name.** “Title (Authors) -- Prefix[Number] (Year) Tags”: authors joined with “&”,
  tags sorted and joined with commas, the characters a file system refuses replaced by “_”, and a
  name over 254 bytes shortened in its middle. The language’s number comes from a
  table of eleven languages, with a number for all others.
- **Home.** The main pill “Open a book”, a ⋮ menu with “Settings” and “白い熊 製本 UI”, and the
  house tab bar with two tabs: “Books made” and “Library”. Both lists have their search field
  with its count; they are empty in this build.
- **Settings.** Four folding sections. “Output”: the output directory and the backup directory,
  each through the system’s picker. “File name”: the prefix, sentence case, the article moved to
  the end, and the language table — a number changed, a language added or removed, the table set
  back. “Converted books”: line height, paragraph gap, indent, split limit and the contrast of
  colours. “Lookup”: Open Library, Deutsche Nationalbibliothek and NDL Search, each a switch.
  The settings are kept; nothing uses them yet but the file name.
- **白い熊 製本 UI.** The black-and-yellow look in full, carried from 白い熊 走査: the link to the
  app’s settings, the search field, the chip index, “About this app”, the folding sections with
  “App language” first (日本語 and English), every colour and measure a role that can be set and
  reset, “Export / Import” and “Maintenance”. Own sections: “Tabs”, “Book form” and “Library”.
- **Diagnostics.** Three recordings — “Conversion”, “PDF writing”, “Lookup” — each behind its own
  switch and off by default; files “`sehon-<kind>_<yyyy-MM-dd>.txt`”; stored, kept for a number of
  days, exported, shared and purged from the UI page; a notification while one is on.
- **Japanese.** Every text of the app, in English and in Japanese.
- **Permissions.** Notifications only. The app does not use the network in this build.
