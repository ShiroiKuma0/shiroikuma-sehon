# 白い熊 製本 — changelog

## 0.6.0+000 — 2026-12-31

### 白い熊 製本

- **Our own file dialog for every place on the disk** (白い熊, 2026-12-31: “the only one and
  mandatory for all our sister apps”): opening one book or several, a cover’s picture, a
  font, a backup and the tag list; the Library, Export and Backup directories, the backup’s
  directory and the export of the diagnostics. Five looks, the order, hidden files, the
  places, a path to be typed, and the grip of a long list.
  - Its search looks into every directory below the open one: by name, by tags, codes and
    years behind “ -- ”, or by a regular expression, with the filters over what is found.
  - Section “File dialog” on the UI page: the access, the tag list all apps share, the colours.
- **“All files access” is asked for when the app is started by hand and does not have it**
  (白い熊: “this should be checked on app's start”). “Not now” goes on with Android’s picker, and
  the next start asks again. A start with a book from another app does not ask.
- **The directories may be real paths** (`store/Docs.kt`). Directories chosen in an earlier build
  go on working as they are.
- **Our own share dialog** for the recorded diagnostics, the one thing the app shares: pills to
  be ordered, hidden and edited (name, icon, colours), and direct targets inside other apps.
  Section “Share dialog” on the UI page. The arrangement travels in Export / Import.
  A pill’s icon can be any app’s icon or any picture; its colour picker has RGB sliders and shows
  the pill as it will look.
- **The colour picker** has a field for the colour’s number and keeps its preview in sight.
- A filter chip held with a still finger says what it does and no longer switches its filter
  (found by the 空中線 chat).

## 0.5.0+000 — 2026-12-29

### 白い熊 製本

- **A PDF shows its cover — its first page — in “Book details”** (白い熊, 2026-12-29: “PDFs
  should also show the cover-the first page, and enable fullscreen view.”). The phone draws
  the page (`Convert.firstPage`, Android’s `PdfRenderer`); a tap shows it full screen, as for
  every other kind.
- **A picture can become a PDF’s cover** (白い熊: “importing an image and either replacing
  the first page with it, or putting the new image in front”). “Choose a picture” takes one
  from the phone; two pills say where it goes — “In front of the first page” (the default) or
  “In place of the first page” — and the save writes it together with the metadata
  (`core/…/pdf/PdfCover.kt`, `PdfWriter.update(cover = …)`). The picture goes in as the JPEG
  it is, on a page as wide as the first page shows and as high as the picture’s shape asks,
  which says its box and its turn itself. Like the metadata, the cover is appended: no byte
  of the file is changed.
  - In front: the root of the page tree lists the new page first and counts one more. Where
    the book labels its pages, every label stays with its page and the cover gets the label
    “Cover”. Every page stands one further back, which the form says: a place, highlights or
    notes 白い熊 書籍閲覧 keeps for the PDF then point one page early.
  - In place: the first page’s own object is written anew as the cover, so whatever names
    that page — the outline, a link — still finds the first page. The old page stays in the
    file, shown no longer.
  - The update is read back before it is handed out: the first page must be the new one, the
    picture must lie there byte for byte, and the pages must count as expected.
  - “Look up” offers a catalogue’s cover for a PDF as well.
- **A PDF with its maker’s restrictions gets no cover**: changing the pages is what such
  restrictions forbid. The pill is off, the note says why, the writer refuses
  (`PdfTrouble.RESTRICTED`); its metadata is written as before.
- Tests: `PdfCoverTest` on made-up files (classic, stream and hybrid tables, a nested tree
  with a turned first page and labels, a cover twice over); Poppler, MuPDF and Ghostscript
  open every result. `RealBooksTest.theLibrarysPdfsTakeACover`: of 2584 real PDFs, 2510 take
  a cover both ways, the 64 restricted ones are refused, and the 10 the metadata writer
  refuses as damaged are refused here too.

## 0.4.2+000 — 2026-12-29

### 白い熊 製本

- **A Kindle print replica (AZW4) is taken** (白い熊, 2026-12-29, on a file the app refused as
  “Not a book this app takes”). Such a book is a PDF in a Kindle wrapper: when it is opened
  the PDF is taken out as it lies there, no byte changed, and the book is a PDF from then on
  — its metadata is written and it is saved under the templated name, alone or among several
  books at once. The Kindle file is only read, and one opened from the Library directory is
  neither written into nor renamed. A locked book is refused like every locked Kindle book;
  a replica of several documents is left alone. `core/…/input/KindleReplica.kt`,
  `Convert.unwrapped`, kind `AZW4`; `KindleReplicaTest` on made-up files, and
  `RealBooksTest.theLibrarysPrintReplicas` on the real ones (both taken out and written).
- **A tap on the cover in “Book details” shows it full screen** (白い熊, 2026-12-29: “tap on
  the cover should let us view it fullscreen.”); a tap or “back” closes it. A picture of the
  phone is put in its place with the pill “Choose a picture” beneath it, as before; the
  field’s note says so.

## 0.4.1+001 — 2026-12-29

### 白い熊 製本

- **After a run of several books, “Open 白い熊 書籍閲覧”** stands beside “Close” where a book
  was saved, as it does after a save from the form. It brings 白い熊 書籍閲覧 to the front and
  sends it no file. With this, stage 7.8 of the plan is complete.

## 0.4.1+000 — 2026-12-28

### 白い熊 製本

- **openBD is a fourth catalogue of “Look up”** — what Japan’s publishers say of their own
  books (openbd.jp; no key, no account). It finds a book by its ISBN alone: asked without
  one, its line says so. It has a switch of its own in Settings → Lookup, on like the others.
  Where a record has the publisher’s description or a cover, both can be taken.
- **A long run no longer stands still while the phone sleeps.** The batch and the repair
  hold a wake lock for as long as they run, and give it back when they end or are stopped.
  The app now asks for the permission `WAKE_LOCK`, for this alone.
- **A catalogue’s “Title : subtitle” is taken apart** into title and subtitle (NDL Search,
  openBD).
- **NDL Search**: a translator, an illustrator or a supervisor is no longer taken for an
  author where an author is named; “[著]” and “著” written onto a name are read; a given name
  that ends in 作, 文, 絵 or 画 keeps it. The feed’s own summary of a record is no longer
  taken for the book’s description.
  - NDL’s search interface answered “503 Service Unavailable” on the day of this build,
    from two networks, so this part is still untried against the live service. The lookup
    shows that answer on NDL’s line as the error the service gave.

## 0.4.0+000 — 2026-12-28

### 白い熊 製本

- **“Look up” works** — stage 7.5 of the plan. The pill in the form asks the catalogues that
  are switched on in the settings — Open Library, the Deutsche Nationalbibliothek, NDL Search —
  for the book: by its ISBN (the form’s, or one an EPUB names on its first or last pages),
  and otherwise by its title and first author. Nothing else is sent, and nothing is asked
  before the tap.
  - Each catalogue answers on its own line: its books, or why there are none (“Nothing
    found”, no network, no answer in time, the error the service gave).
  - A tap on a book shows what it would change, field by field — “what the form has ⇒ what
    the catalogue says” — each with a switch. What the form lacks is switched on; what the
    form says otherwise is off until it is switched on. “Take” puts the chosen fields into
    the form; nothing is saved by it.
  - Open Library’s cover can be taken for a book that is being converted; it is fetched on
    that tap.
  - The app now asks for the permission `INTERNET`, for this alone. No key, no account, and a
    User-Agent that names the app and nothing else.
- **Several books at once** — the batch of stage 7.5. Several files shared to the app
  together, or picked together with “Open a book”, open as a list: one line a book with the
  file, the name it will be saved under, and its kind and size. A tap on a line sets its
  title, authors, year, tags and language right; its switch leaves it out; “Set for all” adds
  tags to every book and gives them a language. “Save all to Library” / “Save all to Export”
  then saves them one after another — a PDF or a DjVu with its metadata, every other kind
  converted.
  - Nothing that is there already is written over: such a book is marked and left.
  - A book whose conversion does not keep every letter, or breaks a link, is not saved; a
    locked book is refused. Each line says how its book fared.
  - Every saved book is entered in “Books made” with its report.
- **A long run goes on with the window closed.** The batch and the repair run behind a
  notice that says how far they are, with “Stop” — a foreground service of the app’s own
  (permissions `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_DATA_SYNC`). While such a run is
  under way, the form waits with “Convert” and the save pills.
- **Library repair** — stage 7.7. “Read metadata” now also notes, for every EPUB, the size of
  its largest page and whether this app made the book; the EPUBs an earlier build read are
  read once more for that. The chip “Oversized pages” shows the books with a page of more
  than 500 KB, and “Repair” — there, or for marked books — opens a page with one line a book,
  all switched on but those the app has made already.
  - A repair makes the book anew as a converted book is made — its text to the letter, its
    own metadata, its pages cut to size — and writes it into the file where it lies, under
    its unchanged name.
  - **The original is copied into the backup directory first**, where nothing is written
    over. Without a backup directory outside the library nothing is repaired; a book whose
    copy does not get there, or whose new form would not keep every letter, is left as it
    is. The report names each book with what it gained, or why it was left.
  - The page warns that the place 白い熊 書籍閲覧 keeps for a repaired book may shift.
  - Checked on the PC over all 7516 EPUBs of the library: 108 hold a page over 500 KB; all
    108 are made anew with every letter kept and no problem, and two of them still hold one
    page that cannot be cut.

## 0.3.0+000 — 2026-12-28

### 白い熊 製本

- **DjVu books get their metadata edited**, as PDFs do — the pages stay as they are. A DjVu
  (“.djvu”, “.djv”) opens in the form with what it says of itself, and “Save to Library” /
  “Save to Export” write title, authors, tags, year and publisher into it under the templated
  name. In the Library tab DjVu books have their own filter and icon, “Read metadata” reads
  them, and “Fix” and “Add tags” write into them; “Books made” lists them as DjVu. The colour
  of the DjVu icon is a role of its own on the UI page.
  - The metadata goes where DjVuLibre and 白い熊 書籍閲覧 read it: into the annotations the
    whole document shares (“`shared_anno.iff`”), as `(metadata …)` and as XMP. A document
    that has no such part gets one; **no page is touched** — every page is in the result
    byte for byte, and only the document’s directory is written anew.
  - What another program wrote there — its own keys, the other annotations — stays.
  - A document whose pages lie in files of their own (“indirect”) is refused with an
    explanation.
  - Checked over all 61 DjVu books of the library on the PC, with DjVuLibre as the second
    opinion (every result opens, shows the metadata, and decodes the same pages), and on the
    phone’s own runtime, where the results are the same byte for byte.
- **Office documents, pages and texts are converted** — stage 7.6 of the plan. “Convert” now
  works for Word (“.docx”, “.doc”), OpenDocument (“.odt”), “.rtf”, HTML (“.html”, “.htm”,
  “.xhtml”), zipped HTML (“.htmlz”) and plain text (“.txt”). Each is made into a plain EPUB
  and then goes the way of every EPUB. With this, every kind the app accepts is handled; the
  note about kinds to come is gone.
  - **Word, OpenDocument, RTF**: with the converters taken from 白い熊 読書 — headings,
    lists, tables, pictures and notes. A file is taken for what it is, not for what its name
    says (many a “.doc” is RTF).
  - **A document locked with a password is refused** with an explanation; the app opens no
    lock.
  - **HTML**: read as it is — tags left open, attributes without quotes — and written anew
    as sound XML with its text as it stands. Scripts, forms and frames are left out, and so
    is a picture that is not in the file itself; a “.htmlz” brings its pictures, its sheet,
    its metadata and its cover. Headings become the contents.
  - **Plain text**: the paragraphs are found as the text marks them — a line a paragraph
    where lines are long, an empty line or a line set in where they are cut short; lines of
    Japanese are joined without a space. Lines such as “Chapter 3”, “Kapitola 3” or “第三章”
    become headings and the contents.
  - **The encoding** of a text or a page that does not name it is found: a mark at its
    start, UTF-8, UTF-16, or a guess among Shift_JIS, EUC-JP, windows-1251, KOI8-R,
    windows-1250 and windows-1252. The preview shows the book before anything is saved.
  - Tried on the PC and on the phone’s own runtime with one book made into every kind by
    Calibre and LibreOffice, and with the library’s one “.doc”: every letter kept.

## 0.2.0+000 — 2026-12-28

### 白い熊 製本

- **FB2, Kindle and LIT books are converted** — stage 7.4 of the plan. The form’s “Convert”
  now works for FictionBook (“.fb2”, “.fb2.zip”), Kindle (“.mobi”, “.prc”, “.azw3”, “.azw”)
  and Microsoft Reader (“.lit”) books: each is made into a plain EPUB first and then goes
  the way of every EPUB — cut into files, cleaned, given its metadata and contents, shown in
  the preview before anything is saved. The form shows the book’s own cover for these kinds
  too.
  - **FictionBook**: a file for every section, titles as headings by their depth, epigraphs,
    cites, poems and tables in their shape, the pictures as files, the body of notes as notes
    that 白い熊 書籍閲覧 shows where they are called. Read in the encoding the file names
    (UTF-8, windows-1251, UTF-16 …). No letter is changed: where Calibre’s conversion of the
    same book has curled the quotes and made dashes, this one keeps what the book says.
  - **Kindle**: through libmobi (LGPL-3.0-or-later), built into the app as its one native
    library. It is built without its decryption; **a locked book is refused** with an
    explanation.
  - **Microsoft Reader**: with the reader taken from 白い熊 読書. A book keyed to its owner is
    refused; the sealed kind, whose key lies in the file itself, is opened.
  - Tried on the phone’s own runtime before the build: the samples and the library’s two
    AZW3 books convert with every letter kept and no dead link.
- **“Spellings — N” on the page of fixes**: where an author is written in several ways
  among the books shown — “Family, Given” beside “Given Family”, another spacing, accents
  left out — one form is set for all of them. Forms that have the same words in another order
  are joined by themselves; forms that differ by a word or an initial, which may be two
  people, only where 白い熊 picks one. “Plain cases only” goes back to the first.
- **The rename check knows 白い熊 書籍閲覧 `1.0.62+024`** (version code 660054): from that
  build on it reads DjVu and takes “#” and “?” in a name. Its answer “not a book” for a file
  of a kind it does not read is said in words.

## 0.1.0+002 — 2026-12-28

### 白い熊 製本

- **The check before a rename goes by the build of 白い熊 書籍閲覧 that is installed**: from
  its `1.0.62+023` on (version code 660053) it reads DjVu and takes “#” and “?” in a name, so
  such a line is on like every other. With an older build, or none, the line stays off and
  says why.

## 0.1.0+001 — 2026-12-28

### 白い熊 製本

- **“Fix” never proposes a book whose author is still unknown** (白い熊: “definitely never
  propose to ‘Fix’ with author ‘Unknown’”): such a line is off and says that no author was
  found. A tap enters one; the switch, set by hand, fixes the rest alone — and a stand-in is
  never written into a file’s metadata.
- **“Set for all”** on the page of fixes: authors, year and tags, entered once, go into every
  line; what is left empty changes nothing. For the books that name no person anywhere — the
  issues of a periodical, a series — where 白い熊 says who stands as the author (白い熊: “Leave
  to me.”).
- **The proposals find more**: several people behind the last comma (“…, 山田花子 & 鈴木一郎”,
  “…, Ann Example, Bořek Vzorný”); names in Chinese characters; initials (“A. E. Example”);
  “et al.” behind a name is dropped; a year or a span of years that stands before the title
  in the name itself (“1933.Title”, “2010-2011 Title”) leaves the title and — where the
  name’s own year is the stand-in 1999 — becomes the year, of a span the last (白い熊:
  “Last.”); a date in front (“2019-03 …”) stays, since it says which issue this is. Where the
  name is known to have been made from “Year Title, Author”, one word behind the last comma
  is the author too (“Faidón, Platón”), as is a name of two Chinese characters, and two
  names in Chinese characters with a space between are two people. The people are looked for
  before a subtitle is split off.
- **“Anonymous” is no stand-in**: such a book is no longer under “Author unknown”.
- **What 白い熊 書籍閲覧 would refuse is said before a run** (`core/…/library/ReaderNames.kt`,
  from the answer of its chat on `bad_name`): on the pages “Rename” and “Fix”, a line whose
  file is of a kind 書籍閲覧 does not read (DjVu), whose new name has “#” or “?”, or is longer
  than 255 bytes, is off and says why. It can be switched on by hand, to try all the same: a
  later build of 書籍閲覧 may take it.

## 0.1.0+000 — 2026-12-28

### 白い熊 製本

- **“Fix” on the Library tab — names and metadata of many books at once** (白い熊: “We should
  have a bulk rename dialog where we can also click individual lines and fix the metadata.”).
  The pill “Fix — N” appears where the list is narrowed (search, kind, chip) and in the line
  of marked books; it opens a page, one line a book: “old name ⇒ new name” with what changes
  in bold, or — where the name stays — the name and the metadata that goes into the file.
  Every line that changes something is on. **A tap on a line edits it**: title with subtitle,
  authors, year, tags, with the name they give shown as they change, and three pills that
  fill the fields from the app’s proposal, the file name or the metadata. On “Fix” the
  metadata is written into the file under its old name (a PDF where it lies, an EPUB with
  every other entry as it was; everything else the file says stays), then 白い熊 書籍閲覧
  renames it. A page takes 600 books at most.
- **What is proposed** (`core/…/library/BookFix.kt`): the name’s title, authors, year and
  tags; the file’s wording of the title where it says the same; and, from metadata whose
  title reads “2002 Title, Author” — as most of the books under “File name differs” have it —
  the year before the title, and the author behind the title’s last comma where the name
  names nobody and what stands there is a name.
- **A new chip, “Author unknown”** (白い熊: “For ‘Unknown’ and such we need a separate
  filter, so we edit the authors etc. there.”): the books whose file name names nobody.
- A report at the end names every book where something was not done, with the reason, and
  says how long the run took.

## 0.0.0+022 — 2026-12-28

### 白い熊 製本

- **A block of metadata with a name that is not ASCII is kept on the phone too.** Android’s
  reader of XML takes names of ASCII letters only and refused a block for a name XML allows
  (a property a program named after a company, with the sign the standard uses for a comma);
  the PC’s reader takes it, so no test on the PC showed it. Such signs inside tags now go
  through the reader as stand-ins of plain letters and come out as they were (`Xmp.ascii`,
  `Xmp.named`). “Add tags” refused such a file in `+021`; a save from the form dropped its
  block. Tried on the phone’s own runtime with the fixtures and with an append to a copy of
  the book that showed it.

## 0.0.0+021 — 2026-12-28

### 白い熊 製本

- **A PDF’s block of metadata that is no XML is set right and kept** (`Xmp.mended`), where its
  fault is one of those found in the library’s files: bytes behind its end — padding that is
  no white space, or the rest of something longer; a well-known prefix (“`xmp:`”, “`stEvt:`” …)
  used without being declared; references to signs XML does not have (“`&#0;`”), which are
  taken out; and bytes that are no UTF-8, each read as the letter Latin-1 gives it. Every
  element and every letter of the block stays.
- So **“Add tags” now writes into such files** — in `+020` it refused them — and **a save from
  the form no longer drops such a block** and with it what the form does not own (the program
  that made the file, its history, its PDF/A mark). A block that still cannot be read is
  refused for the tags alone and written anew by the form, as before.
- Tests: the faults as fixtures; the run over every PDF of the library, where all blocks that
  were refused now come through; the same fixtures on the phone’s own runtime.

## 0.0.0+020 — 2026-12-28

### 白い熊 製本

- **Adding tags to many PDFs is fast** (白い熊: “the renames in this directory are super slow -
  3 in one minute”; it was the run “Adding tags”, about 20 s a file). Each file is now read
  where it lies, and the update — a few kilobytes — is appended to it (`core/…/pdf/PdfAppend.kt`,
  `Output.appendPdf`): the directory of thousands of files is not listed, the PDF is not copied
  into the cache, and it is not written anew twice. The file’s length is noted first; what was
  appended is read back; where anything fails, the file is cut back to that length and is to
  the byte what it was. Where the directory does not hand a file out for reading and writing
  at once, the run takes the long way of a save.
- **A save from the form no longer lists the directory**: the names of the Library directory
  come from the kept list, and the file to write into is the one that was opened, or the one
  the kept list names.
- **The reports of “Rename” and “Add tags” say how long the run took**, and how long a file
  took on average — for renames that is the time 白い熊 書籍閲覧 took to answer.
- **A PDF whose block of metadata cannot be taken over as it is does not get the tags alone**:
  the report says so and points to the form, which writes all metadata anew.
- Tests: tags appended in place to every kind of fixture, the restricted ones included; a
  file that cannot be written and a writing that breaks off halfway leave the file as it was;
  the tags-only update over every PDF of the library, read back, leaves the rest unchanged.

## 0.0.0+019 — 2026-12-28

### 白い熊 製本

- **Fixed: after a book was edited and saved, the home screen came back on “Books made”.**
  Home is now as it was left — the tab, the search, the kind, the chip, the place in the list
  and how far its head was pushed away — when the form, the settings or the UI page give way
  to it again.
- **The question before a run of renames is the size of the page, one line a book**: “old ⇒
  new” with what changes in bold — letter by letter — and the long stretches that stay the
  same cut short. A long hold on a line shows both names whole. “All” and “None” stand with
  the buttons at the foot.
- **“Add tags” on the Library tab**: the PDFs whose file name carries tags that their
  metadata lacks are listed on a page, one line a book — title and authors, the tags the
  metadata has, and after “⇒ +” the tags that are added, in bold — all switched on. The app
  writes into each file the tags alone (`PdfWriter.update(tagsOnly)`): title, authors and
  everything else the file says stay to the letter, the pages are not touched and the name
  does not change. What a file says now is read from the file itself before it is written.
  A window shows the run and can stop it; a report names what was not written, and why.
- **Every proposed rename is switched on at first**, the titles that begin with “A” or “An”
  included; their line of doubt is gone.

## 0.0.0+018 — 2026-12-28

### 白い熊 製本

- **Books of the Library tab can be selected and deleted.** “Select”, or a long hold on a
  book, starts choosing; a tap then marks a book, shown by a switch in front of it. A line
  that stays in place above the list says how many are marked and holds “Delete”, “All
  shown” — every book the search, the kind and the chip leave — and “End selection”; the
  back key ends it too.
- **Nothing is deleted before a question that names every file.** It says that the files go
  for good, that copies elsewhere are not touched, and that 白い熊 書籍閲覧 drops what it keeps
  for these books at its next scan. “Cancel” is the thick pill; the files go on the red one
  alone. Afterwards the books leave the list, the kept addresses and “Books made”; a file the
  directory did not delete is named in a window of its own.
- New colour role “Library: “Select” icon”.
- **A subtitle follows the title after a semicolon, always**: “Title; Subtitle”, in the file
  name and in the title the book carries. Until now the semicolon stood only behind a title
  that ends with its article, and a comma everywhere else — a misreading of “mind the
  semicolon”. A title in this form comes apart into title and subtitle again when the book is
  opened. A name of the library that has a comma there is left as it is, until its book is
  edited and its subtitle is known.

## 0.0.0+017 — 2026-12-28

### 白い熊 製本

- **A save that writes into the file that was opened asks first.** A book opened again — from
  “Books made” or from the Library tab — is the file the app saved, in the Library or the
  Export directory. Saving it there under its own name writes the new metadata into that very
  file; until `0.0.0+016` this happened without a word. Now a dialog names the file and the
  directory, says what stays as it is, and writes only on “Write into it”.
- **“Rename” on the Library tab finds names that begin with their article.** A name of the
  library carries the article at the title’s end — “Quiet harbour, the” — and a name that has
  it in front is now proposed for correction beside the two slips in the numbers, by the
  language the name’s number says (English and German). Each is shown as “old ⇒ new” with its
  switch, and 白い熊 書籍閲覧 does the renaming. A title that begins with “A” or “An” is
  switched off at first, with a line saying why: it may be a letter or a word of the title.
  Nothing is proposed while “Article at the end” is off in the settings.
- **“Keep the old name”** is a new choice in the dialog “The name has changed”: the new
  metadata is written into the file, and the file keeps the name it has. Until now a book
  whose proposed name differed could only be renamed or saved as a second copy.
- **The form says what it is about to do**: the File block names the directory the book was
  opened from, and the pill of that directory reads “Save into this file” for as long as the
  name has not changed.

## 0.0.0+016 — 2026-12-28

### 白い熊 製本

- **The title of a book keeps its article in front; the file name alone moves it to the end.**
  The form shows “The art of war”, and that is what is written into the book — an EPUB’s
  title, a PDF’s title in both of its places. The file name carries “Art of war, the”, and so
  does the sort entry of the metadata (`calibre:title_sort`). Until `0.0.0+015` the form’s
  title itself was turned round, and the turned form went into the book.
- A book opened again from the library gets its title back upright: where the file says the
  same title as its name, the file’s wording is taken; otherwise the name’s, with the article
  set in front again (“Old lighthouse keeper, the; 12 short walks” gives the title “The old
  lighthouse keeper” and the subtitle “12 short walks”, and the same name again). Metadata
  that was written in the name’s form by an earlier build is set upright in the same way.
- Choosing the language no longer changes the title field; the name below follows it.
- Under “Title” a line says so where the name carries the title otherwise than the book does.
- The setting “Article to the end” says that it is about the file name alone.
- **Fixed: an end tag of an element without content that stood far behind it** — a `</col>`
  after the rows of its table — stayed when the element was written closed. Every such end
  tag goes now. Found in one book when every EPUB of the library was run through.
- **Large books take less memory**: what was written is read back one file at a time, not
  all at once. The library’s largest book (217 MB of text in 8 967 files) converts on the PC
  with this; on the phone the app now asks for the large heap, and a book that still does not
  fit is refused in plain words instead of with a fault’s name.
- **Fixed: stray end tags on a rewritten cover page.** Where a book’s cover page held empty
  anchors, their end tags stayed behind when the page was rewritten, and the page was no XML.
  Found by the strict check in one book of the library’s sample.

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
