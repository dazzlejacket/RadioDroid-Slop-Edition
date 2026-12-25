# Favorites and folder UX



- Favorites exposes Create folder and Folders directly. Folder cards show station counts and station artwork when enabled.

- The folder screen exposes Select stations, preserves nested folders, and previews auto-organization before any assignment. Undo restores unfiled assignments. Folder deletion reparents stations, including imports, and child folders in one transaction.

- The emulator uncovered a persistence gap for newly favorited discovery stations. The folder repository now makes missing rows available while preserving the metadata and assignments of existing rows.

- Checks ran with the workspace JDK and Android SDK using the Gradle wrapper tasks :app:assembleFreeDebug :app:testFreeDebugUnitTest :app:lintFreeDebug :app:assemblePlayDebug --continue --console=plain. The build completed successfully.

- The Android screenshots, test log and cross-platform audit are in the outer workspace at validation/slop-edition-ux. Live checks used a fresh API 34 emulator and the check-database marker. No physical device was used.



The follow-up adds a direct Recordings destination and schedule shortcut using the existing recording list and adapter. Both flavors, unit tests and lint passed again. The isolated-device UI recheck did not reach the Recordings screen.

## Consumer verification addendum — 2026-12-25

The physical-phone runtime pass exposed and fixed defects that the emulator and
unit tests had missed:

- Android RSS parsing now tolerates platform DOM implementations that reject
  optional XInclude/entity hardening calls, so The Current and KVRX podcast
  feeds enumerate on the phone rather than reporting that the archive could not
  be read.
- Podcast episodes use episode-specific wording and media-style durations; they
  are not represented as full broadcast recordings with invented track times.
- Folder organization uses correct singular/plural copy and keeps Undo visible
  long enough to use.
- Favorites reordering now has a dedicated drag handle. The handle consumes its
  gesture, pull-to-refresh is disabled only while dragging, and row long-press
  still opens the existing station actions. The final QA build reordered
  `QA Legacy Deleted Fixture` above `QA Custom Metadata` on `ZD222N4S4K`, kept
  the order after restart, and still showed `Visit Website`/`Share` after a row
  long press.
- The optional icon-only Favorites layout also exposes the handle; a horizontal
  drag of the red QA Local Stream tile moved it from the third visible tile to
  the second in the post-commit QA package and the order survived restart.
- Archive episode detail received correct edge-to-edge insets and explicit back
  navigation.

Final Android verification: `:app:testFreeDebugUnitTest :app:lintFreeDebug
:app:assembleQaDebug :app:assembleFreeDebug :app:assemblePlayDebug` completed successfully; 223
suites / 1,693 tests / 0 failures / 0 errors / 4 skipped; lint 0 errors. The
physical screenshots and the full audit are in the outer workspace at
`validation/slop-edition-consumer-verification/RESULTS.md`.
