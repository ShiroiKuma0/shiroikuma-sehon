<div align="center">

<img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher_foreground.png" width="120" alt="白い熊 製本 icon" />

# 白い熊 製本

**A bookbinder for bought ebooks, on the phone, in black and yellow: the metadata set, the file named by a template, and every book that is not a PDF made into one clean EPUB.**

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

## What the first build does

`0.0.0+000` is the skeleton. A book is opened — from the app, by sharing it, or by opening it
with the app — and its form is filled in, with the file name following the fields. Saving,
converting, the cover and the lookup come with the next builds; “`CHANGELOG-shiroikuma.md`” says
what each build brings.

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
