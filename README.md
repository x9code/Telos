<p align="center">
  <img src="docs/readme/telos.svg" width="100%" alt="Telos — The art of living deliberately">
</p>

<p align="center">
  <strong>A philosophy reader and private journal for Android.</strong><br>
  Start with one question, follow it into a book, and write down what you think.
</p>

<p align="center">
  <a href="https://github.com/x9code/Telos/releases/latest/download/Telos.apk"><img src="docs/readme/download.svg" width="296" alt="Download the latest Telos APK for Android"></a>
  &nbsp;
  <a href="https://x9code.github.io/Telos/"><img src="docs/readme/website.svg" width="204" alt="Visit the Telos website"></a>
</p>

<p align="center">
  Android 8.0+ &nbsp; · &nbsp; Works offline &nbsp; · &nbsp; No account or ads<br>
  <a href="https://github.com/x9code/Telos/releases/latest">Release notes &amp; checksum</a> &nbsp; · &nbsp;
  <a href="#install-on-android">Installation</a> &nbsp; · &nbsp;
  <a href="docs/PRIVACY.md">Privacy</a>
</p>

## A day with Telos

<p align="center">
  <img src="docs/screens/today.png" width="31%" alt="Today in ivory with a question about courage">
  &nbsp;
  <img src="docs/screens/study-shelf.png" width="31%" alt="Learn with philosophy courses and a shelf of offline books">
  &nbsp;
  <img src="docs/screens/book-paragraphs.png" width="31%" alt="The first book of Meditations with numbered passages and reading controls">
</p>

> When have I confused taking a risk with being brave?

That’s one of the questions you might find in **Today**. Read the idea behind it, open Aristotle’s *Nicomachean Ethics* in **Learn**, or take a minute to write about a risk you faced. Your reading position is saved if you want to return tomorrow.

### What you can do

| | |
| --- | --- |
| **Today** | Read a daily paraphrase, check the source passage, and explore one interpretation. Add the Daily Wisdom widget to your home screen. |
| **Explore** | Search by thinker, school, or concept. Compare up to three perspectives on the same screen. |
| **Learn** | Follow a course, read a classic, or try one of 20 Thought Lab dilemmas. Consider a second view before revising your answer. |
| **Journal** | Start with a blank page or one of 15 writing templates. Tag, pin, and revisit entries as your thinking changes. |
| **Library** | Collect favorite ideas, open saved books and course readings, and return to highlighted passages. |

<p align="center">
  <img src="docs/screens/explore.png" width="31%" alt="Explore in charcoal with search filters and philosopher profiles">
  &nbsp;
  <img src="docs/screens/study-thinkers.png" width="31%" alt="Thinker index with questions about Sophie Olúwọlé, Patañjali, and Confucius">
  &nbsp;
  <img src="docs/screens/widget.png" width="31%" alt="Daily Wisdom widget preview with size, paper, and typography settings">
</p>

## Inside the library

**43 books are ready to read offline.** Open *Meditations*, the *Bhagavad Gita*, the *Analects*, or *On Liberty*. Jump to a chapter, find a passage, adjust the type and line spacing, or switch to Focus to hide the controls.

**14 courses bring together 69 readings.** Start with classical Indian or Chinese philosophy, investigate free will, or study how ethical theories apply to technology. Each reading connects to a reflection question, a related lesson, and a companion book.

**65 thinkers and 318 glossary entries** give you other ways into the material. Follow a question from the thinker index into a chapter, or try ten recall cards and review the definitions you missed.

The searchable catalogue includes 3,746 Project Gutenberg records, including translations and alternate editions. Download additional titles when connected or import a matching plain-text edition. Availability and copyright status vary by country.

[Book sources and editions](docs/BOOKS.md) · [Course authors and licences](docs/STUDY.md) · [Daily reading sources](docs/CONTENT_SOURCES.md)

## Install on Android

1. [Download Telos.apk](https://github.com/x9code/Telos/releases/latest/download/Telos.apk) on your phone. You can download it without signing in to GitHub.
2. Open the file from **Downloads**. If Android asks, allow your browser or file manager to install apps from this source.
3. Tap **Install**. You can turn the permission off again afterward.

**Already using a public release?** Install the new APK over the current app. Starting with 0.4.0, open **Settings → App updates** and turn on **Automatic updates** to check daily and download on unmetered networks. Tap the notice on Today and approve the update in Android. Manual checks are available in the same place.

> [!IMPORTANT]
> **Switching from a debug build?** First use **Settings → Encrypted backup** (under **Backup & data** on newer builds) and keep the backup file and password safe. The public APK uses a different signing key. Uninstalling the old app erases your local notebook. Restore your backup after installing the public release.

### Your journal stays on your device

Telos encrypts journal entries locally and offers an optional device credential lock. Your notes stay on your phone unless you export them. Reading history and preferences use ordinary app storage. Use an encrypted backup when changing phones. Journal backups are encrypted. A separate plain settings file contains only display and reader preferences.

<details>
<summary><strong>Add the Daily Wisdom widget</strong></summary>

Long-press an empty area of your home screen, open **Widgets**, and choose **Telos → Daily Wisdom**. Resize it in your launcher. In Telos, open **Today → Settings → Home screen widgets** and choose the installed widget to change its appearance, action, and refresh time.

</details>

<details>
<summary><strong>Build from source</strong></summary>

Telos is a native Android app built with Kotlin, Jetpack Compose, and Room. Open the project in Android Studio with JDK 17, Android SDK Platform 36, Build Tools 35.0.0, and platform-tools. The first build needs an internet connection to fetch dependencies.

```sh
python3 scripts/validate.py
python3 scripts/books.py
./gradlew testDebugUnitTest lintDebug assembleDebug
```

On Windows, use `python` and `.\gradlew.bat`. The debug build is written to `app/build/outputs/apk/debug/app-debug.apk`. Use a disposable emulator for instrumentation tests.

[Architecture](docs/ARCHITECTURE.md) · [Testing](docs/TESTING.md) · [GitHub Actions](https://github.com/x9code/Telos/actions/workflows/check.yml)

</details>

---

[Contributing](CONTRIBUTING.md) · [Known limitations](docs/KNOWN_LIMITATIONS.md) · [Roadmap](ROADMAP.md) · [Security](SECURITY.md)
