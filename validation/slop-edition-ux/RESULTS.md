# Favorites and folder UX

- Favorites exposes Create folder and Folders directly. Folder cards show station counts and station artwork when enabled.
- The folder screen exposes Select stations, preserves nested folders, and previews auto-organization before any assignment. Undo restores unfiled assignments. Folder deletion reparents stations, including imports, and child folders in one transaction.
- The emulator uncovered a persistence gap for newly favorited discovery stations. The folder repository now makes missing rows available while preserving the metadata and assignments of existing rows.
- Checks ran with the workspace JDK and Android SDK using the Gradle wrapper tasks :app:assembleFreeDebug :app:testFreeDebugUnitTest :app:lintFreeDebug :app:assemblePlayDebug --continue --console=plain. The build completed successfully.
- The Android screenshots, test log and cross-platform audit are in the outer workspace at validation/slop-edition-ux. Live checks used a fresh API 34 emulator and the check-database marker. No physical device was used.

The follow-up adds a direct Recordings destination and schedule shortcut using the existing recording list and adapter. Both flavors, unit tests and lint passed again. The isolated-device UI recheck did not reach the Recordings screen.
