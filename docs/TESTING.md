# Verification
Run python scripts/validate.py, gradlew.bat testDebugUnitTest lintDebug assembleDebug and ktlint 1.7.1 on app/src/**/*.kt. Detekt CLI 1.23.8 evaluates app/src/main/java. Review the full report periodically, including findings tracked by the baseline.

Use a clean, disposable emulator. Tests create synthetic journal data and modify preferences and reading progress. Disconnect personal devices before gradlew.bat connectedDebugAndroidTest. With multiple devices, use assembleDebugAndroidTest, install both APKs via adb -s emulator-5554 install -r and run adb -s emulator-5554 shell am instrument -w site.hellodeepak.telos.test/androidx.test.runner.AndroidJUnitRunner.

## Manual acceptance checklist
- Complete and skip setup. Navigate all five tabs, drill down, switch tabs, rotate and go back. Test large text, landscape, tablet, RTL and TalkBack. Confirm reduced motion.
- Save today's thought, find it in Library, open the source, create a collection and share a PNG to a local file. Verify exact attribution. Complete lessons, resume checkpoints, reset a path and reopen highlights.
- Create a private entry, force a process restart after save, edit and tag, archive, trash and restore. Verify lock on return, screenshot protection, denial of notifications and offline operation. Use only test text.
- Export Markdown and encrypted JSON. Check a wrong passphrase, truncation, altered ciphertext, duplicate merge and a deliberate replacement on a disposable device. Recheck unrelated records. Simulate storage failure.
- Pin two widgets. Resize each horizontally and vertically across 2×2, 3×2, 4×1, 4×2, 4×3, 4×4, 5×2, 5×3 and 5×4. Verify same default thought, theme independence, long names, excerpts, large text, author and action targets. Change filters and compare after restarting the app and launcher. Tap a stale widget to confirm the original thought. Delete one instance and verify preference cleanup.
- Check midnight, custom times, DST, device reboot, delayed work, timezone and locale changes, application upgrade and recovery from offline mode. Record actual update latency. Transparent paper requires visual contrast checks over different wallpapers.
- Launchers pending individual verification include Pixel, Samsung One UI, Xiaomi HyperOS, Nothing and Nova. On HyperOS check resizing, launcher margins and background restrictions with the screen off overnight. Do not infer support from the AOSP emulator.
- Capture cold/warm start, content initialization, reading, journal save, scroll and search frame timings on a representative midrange device. Review compact, large, empty, error and loading states in each theme.

## Widget editor checks
- In Settings → Home screen widgets, choose Design a new widget. Change the paper, content and clock. Cancel the Android pin prompt and verify the draft remains editable. Add it again and accept. Compare the new preview with the launcher and make sure other copies kept their settings.
- Open a pinned copy from Telos and from its launcher edit shortcut. Try another preview size, rotate, undo and discard. Confirm no change on the launcher. Save from the editor and reopen it. The initial size should follow the launcher, including after a resize.
- With one installed copy, save a new design to that copy and confirm no duplicate appears. Also test Add another widget. If the launcher requires manual placement, add a single new copy within 15 minutes and verify that only the new copy receives the design.
- Check Liquid Glass with zero paper opacity and automatic contrast over dark red and white wallpaper. Compare the preview and launcher. Check both compact sizes across glass, solid and system paper at normal and 200% text. The strip should put time beside attribution when two rows fit. The square should place the time above the passage. Ensure only one clock is visible and it never covers the quote.
- Move both glass sliders repeatedly. Verify the preview stays visible, including at 200% text and in landscape. Check a narrow strip with seconds turned on. The quote should retain space, with a warning in Time when the clock cannot fit.
- Choose Apply appearance to all widgets on copies with different content, tap actions, clocks and refresh times. Verify only the appearance was copied. Switch System paper between light and dark from the home screen with Telos in the background.

## Course checks
- Open Learn and search Nyaya in the philosophy courses. Open the chapter, jump to the beginning through Outline, change size, then use the reflection link. Return to the reader without writing anything.
- Open Thinkers, choose Patañjali, save the highlighted paragraph, switch to Library and open the saved reading. Confirm that it resumes at the Yoga discussion. Test 200 percent system text and return to the original setting.
- Check a glossary definition in its chapter. In Recall cards, choose Review at the end for one card. Complete the round and verify that only missed definitions appear.
- Check the twenty Thought Lab cases without creating a note. Verify the alternative view and course links.
