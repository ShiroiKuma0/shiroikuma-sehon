# 白い熊 製本 — changelog

## 0.0.0+015 — 2026-12-28

### 白い熊 製本

- **Fixed: a book of version 3 came out with a package file that was no XML.** Its entries of
  the form `<meta property="…">value</meta>` lost their value and their end tag, and the
  author the book named stayed beside the one of the form. A strict program could not read
  the package at all: Calibre showed such a book without a cover and without its text files,
  although every file was in it. The package file and the NCX are now read as XML, where a
  `meta` has content; a page is read as HTML as before. This held for a converted book and
  for one whose metadata alone was written.
- **Fixed: `<hr> </hr>` and `<br> </br>`** — an end tag that stood behind some space was left
  alone when the element was written closed, and the page was no XML any more.
- A link with space around it (a tab before the file’s name) is taken without the space.
- The new contents no longer name a picture as a landmark; a page it is, or nothing.
- A sheet of which nothing was kept is no longer an empty file.
- **The tests read every result as a strict program does**: the package file, both tables of
  contents and — where the book’s pages were XML before — every page must be XML after. The
  results were also put through Calibre’s own book checker: it reports nothing in a converted
  sample that it does not report in the source.

## 0.0.0+014 — 2026-12-28

### 白い熊 製本

- **Fixed: “The conversion failed — invalid block type”.** In `0.0.0+013` the pictures of a book
  were packed quickly and its texts tightly. On Android the change of the packing level between
  two files gave packed data that could not be unpacked again — one picture of a book was
  enough; the PC’s compression library does not show it. Every file is now packed at one and
  the same level.
- **A written book is read back before it is handed on.** Every file of it is unpacked again
  and compared with what was put in — for a converted book and for one whose metadata alone
  is written. A book that does not read back is not saved, and the app says so.
- **The cover stands in the form**, under “File”, for an EPUB: the book’s own, or the picture
  chosen in its place. A tap on it opens the phone’s pictures, as the pill “Choose a picture”
  beneath it does; “Book’s own” takes the choice back. The pill “Cover” at the bottom and its
  dialog are gone.

## 0.0.0+013 — 2026-12-28

### 白い熊 製本

- **EPUBs are converted.** An EPUB that is opened, shared to the app or opened with it gets the
  main pill “Convert”. The book is made into an EPUB that reads well in 白い熊 書籍閲覧 on a black
  page, shown in a preview, and saved from there into the Library or the Export directory.
  Nothing is saved before one of the two pills is tapped, and the source is only read.
- **What the conversion does.** The base text loses its font, size, colour, margins, indent and
  line height; headings, boxes, quotations and a chapter’s first letter keep their fonts — the
  first letter loses only its float. Backgrounds, fixed line heights, justified text,
  “`!important`” and fixed layout go everywhere. A black or grey colour is removed; a colour
  the book chose keeps its hue and is lightened until it reads on black; a box that lost its
  background gets a thin frame. Fixed sizes become shares of the base text’s size. Font files
  that nothing names any more are dropped.
- **No text file larger than the limit** (55 kB unless set otherwise). A file is cut first where
  the contents lead to, so that every entry opens a file at its start, then by size between
  blocks — inside wrappers, between the rows of a table, and behind line breaks where a text
  has no paragraphs. A single paragraph larger than the limit stays whole, and the report
  says so. Every link is led to the file its place came out in.
- **Notes are marked for the reader**: a note’s call and the note get `epub:type="noteref"` and
  `footnote`, so that 白い熊 書籍閲覧 shows the note where it is called.
- **The contents.** The book gets a new “`nav.xhtml`” and “`toc.ncx`”, as version 3. A book
  without contents gets them from its headings; a long flat list gets a second level where the
  headings show one.
- **The text is never rewritten.** The letters of the book are counted before and after, and
  the links that lead nowhere too; the preview warns where either differs.
- **The preview** shows a page of the converted book on the app’s ground and in its text
  colour, with a step to the file before and after, and under “Changes” the list of what was
  changed: files before and after, the largest file, fonts, colours, backgrounds, notes,
  contents, cover, size, and the two checks.
- **The cover** of an EPUB can be set: “Cover” shows the one the book carries and takes a
  picture from the phone in its place. The picture is turned upright, made no larger than a
  cover needs, and goes into the book as a JPEG.
- **An EPUB opened again from the Library or the Export directory gets its metadata alone.**
  Only the package file is written anew — and the cover, where one was chosen; every other
  byte of the book stays, so that the reader’s place in it holds. Converting such a book anew
  is not offered yet.
- **A locked EPUB is refused** with the kind of lock named — Adobe DRM, Readium LCP, Apple’s
  FairPlay, other encryption — and nothing is done about the lock. Fonts that are merely
  obfuscated are no lock.
- **The title of an EPUB is proposed in sentence case** where the setting is on: the book’s
  own text says which words are names and keep their capital.
- **“Books made”** shows for a conversion what it changed, in a line.
- The metadata written into an EPUB is what the form holds, in the vocabulary Calibre uses:
  one title, each author with role and sort form, each tag a subject, the language, the date,
  the publisher, the ISBN, the series both ways, the description; everything else the book
  says of itself is kept as it was.
- Converting FB2, MOBI, AZW3, LIT and the other kinds, and the lookup, come with later builds.

## 0.0.0+012 — 2026-12-27

### 白い熊 製本

- **The library’s list is kept and shown at once.** The directory is no longer listed every
  time the Library tab opens: the list and the files’ addresses are kept between sessions, and
  a book the app saves or has renamed is entered as it happens. The directory is listed by
  itself only where no list is kept yet, or after another directory was chosen; otherwise on
  the new pill “List the directory again”, which says, held, when the list shown was made.
- **A book saved again under its own name is written into the file where it lies.** Until now
  the old file was deleted and the new one then given its name, so that the name was gone from
  the directory for a moment — in which a scan of 白い熊 書籍閲覧 would have deleted what it keeps
  for the book. The complete book is still written beside it first, under a name that begins
  with a dot; should the writing fail halfway, that copy is kept and named in the message.
- **A library book saved again under its own name is no longer asked about**: it is the file
  that was opened.
- **An edit that changes a library book’s name goes through the reader.** “Save and rename”
  writes the metadata into the file under its old name and then has 白い熊 書籍閲覧 rename it,
  which carries the book’s place, highlights and notes over. “Remove the old file” is gone
  from the Library; “Keep both” stays. Where the reader does not rename the file, the message
  says why, and the book keeps its old name with its new metadata.
- **A note in the form of a library book**: close it in the reader before saving.

## 0.0.0+011 — 2026-12-27

### 白い熊 製本

- **“Rename” in the Library tab.** The app proposes a new name where a file name has a plain
  slip: a language code behind the number gives that language’s number (“`[007],jpn`” becomes
  “`[227]`”), and a bracket that was not closed is closed (“`[06[607]`” becomes “`[06][607]`”).
  Nothing else of a name is changed.
- **Every change is shown first, as “old ⇒ new”**, with the part that changes set off and a
  switch on each line; “All” and “None” set them together. A new name that is taken cannot be
  chosen. Only what is left switched on is passed on.
- **白い熊 書籍閲覧 does the renaming** (from its build `1.0.62+021`), so that a book keeps its
  reading position, bookmarks, highlights, notes, shelves and tags. This app renames no file
  itself: without the reader’s “OK” a name stays as it is.
- **A report after the run**: per file, whether it was renamed and what the reader carried
  over — or why not: the book is open in the reader, the name is taken, the reader does not
  answer, and so on. The run has the progress window with “Cancel” and “Hide”.

## 0.0.0+010 — 2026-12-27

### 白い熊 製本

- **A file name is read as far as it can be.** A part the template does not have — a second
  language behind the number, as “`[007],jpn`” — is passed over, and a name without its title
  still gives its authors, year and tags. Such a book now shows in the Library list with what
  its name says, its tags and authors are offered in the form, and its form is filled in from
  the name.
- **The chip is “File name differs from the metadata”**: it holds the books whose title or
  authors are not those of the file’s metadata, and — before any book has been read — the
  names of which a part was passed over. “File name not in the template” is left for names
  that have nothing of the template.
- **The warning before a library book is saved under a new name** now says what the reader
  does once the old file is gone: it deletes the book’s position, bookmarks, highlights,
  notes, shelves and tags.

## 0.0.0+009 — 2026-12-27

### 白い熊 製本

- **The list has the screen.** “Open a book”, its note and the two pills above the tabs scroll
  away with the list, and so do the chips and the pills of the Library tab; the title, the tabs
  and the search field stay in place. Pulled down past its top, the list brings them back.
- **No chip and no pill is cut any more.** A name too long for the row goes on in a second
  line inside the chip or pill; the chip’s fixed width is gone.
- **Clearer names in the Library tab**: “Metadata differs from the name”, “Tags missing in the
  metadata”, “Author: several spellings”, “File name not in the template”, and “Read metadata —
  8859 unread”. What a file carries is called its metadata throughout, no longer “inside”.
- **A long hold says what a chip or a pill is for.**
- **“Read metadata” asks before it starts** and says there what it does; the note under the
  pills is gone.
- **Listing the directory shows as a line in the tab**, no longer as a window: the window, with
  the count, the book’s name and the time, is for “Read metadata” alone.
- **“Write the names’ data” is removed**, with everything behind it: the app changes no book
  of the library in bulk. A book is set right one by one, in its form. The stored list of an
  earlier build is not taken over; the directory is listed again.

## 0.0.0+008 — 2026-12-27

### 白い熊 製本

- **A progress window for the library’s long runs** — listing the directory, “Read metadata”
  and “Write the names’ data”: what is being done, the count “done / all” with a bar, the name
  of the book it is at, and the time so far. “Cancel” stops the run; “Hide” closes the window
  and lets the run go on, and “Show progress” in the tab brings the window back.
- **Listing the directory can be called off**, also while the system has not yet handed out
  its list; until it has, the window says that it is waiting and counts the seconds. A listing
  that was called off or failed is started again with “List the directory”.
- The diagnostics record how long the system took for its list.

## 0.0.0+007 — 2026-12-27

### 白い熊 製本

- **The Library tab lists the library.** Every book of the Library directory is shown from its
  file name — title, authors, year, tags — as soon as the tab opens; no book is opened for
  that. The search field narrows by words, the share bar by PDF, EPUB and other kinds, and the
  tab shows the number of books. A tap opens a book for editing.
- **The form’s tags and authors come from the library itself** once it has been listed; the
  list that comes with the app stands in until then.
- **“Read metadata”** opens every PDF and EPUB and reads what the file says inside — a few
  places of each file, not the book. It can be stopped and goes on where it left off; a file
  that has not changed is not read twice.
- **What is worth a look**, as chips with counts: title or authors differ inside, tags missing
  inside, an author written in several ways, restricted by its maker, password or DRM, cannot
  be read, name not in the library’s form. A book’s line shows what the file says inside where
  that is not what the name says.
- **“Write the names’ data”** writes the title, authors, tags, language and year of the name
  into the PDFs shown in which they are missing or different, after a question. No file is
  renamed; the update is appended to the file where it lies, and a file whose update does not
  read back is cut back to what it was. EPUBs are not written to yet.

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
