# Telos development
Read PROGRESS.md and ROADMAP.md first. Keep the app usable without a network or account. Build in Kotlin with Compose and treat the widget as a separate Android host. Use the same provider for daily content. Avoid business logic inside Composables. Preserve user data across upgrades. Keep system actions and I/O out of recomposition.

Use the ivory, charcoal and terracotta tokens in core/Design.kt. Reuse typography and accessible controls. Check text at 200 percent. Never expose a journal entry in a widget, log, test artifact, unprotected export or saved navigation argument. Do not commit secrets, keys, personal data, captures of real users, build output or local tool paths.

Edit content/book.json and cite the passage behind each paraphrase. Validate with python scripts/validate.py. Run gradlew.bat testDebugUnitTest lintDebug assembleDebug and run instrumentation only on a disposable emulator. Recheck launcher pin, resize, tap, theme, timezone and restart. See docs/TESTING.md. Record commands, failures and open work in PROGRESS.md. Do not sign, push or publish without authorization.
