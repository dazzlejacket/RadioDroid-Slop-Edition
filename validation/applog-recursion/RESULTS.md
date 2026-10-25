# Results — the infinite recursion of the logger (modern workspace)

**Date:** 2026-10-24
**Workspace:** `radiodroid-modern/` (separate Git repository, see
[`PROJECT_STATUS.md`](../../PROJECT_STATUS.md))
**Package:** `net.programmierecke.radiodroid2` — unchanged
**`versionCode`:** 103 → **104** (so that the build installs over the broken one)
**`versionName`:** `0.86.907-morckx` → `0.86.908-morckx`
**Report of the crash:** Android 17, Pixel 10 Pro, SDK 37
**Branch of the fix:** `fix/applog-startup-recursion`
**Priority:** P0 — the app could not start at all

---

## 1. The crash

```
java.lang.StackOverflowError: stack size 8188KB
    at net.programmierecke.radiodroid2.logging.AppLog.log(AppLog.java:251)
    at net.programmierecke.radiodroid2.logging.AppLog.i(AppLog.java:219)
    at net.programmierecke.radiodroid2.logging.AppLog.log(AppLog.java:283)
    at net.programmierecke.radiodroid2.logging.AppLog.i(AppLog.java:219)
    ... (the same two frames, thousands of times)
    at net.programmierecke.radiodroid2.GoogleProviderHelper.use(GoogleProviderHelper.java:8)
    at net.programmierecke.radiodroid2.RadioDroidApp.onCreate(RadioDroidApp.java:97)
```

The app died in `Application.onCreate()`, before the first activity was created.
Every start of the app was fatal, on every device and every Android version.

## 2. The root cause

`AppLog` is the logger of the app. It is a drop-in for `android.util.Log`, so
it has the same methods: `v`, `d`, `i`, `w` and `e`, each with and without a
`Throwable`. All of them handed the line over to **one** private method:

```java
public static int i(String tag, String msg) {          // AppLog.java:218
    return log(LogLevel.INFO, tag, msg, null);          // AppLog.java:219
}
```

That private method was supposed to write the line into logcat. Instead it
called the public methods of its own class again:

```java
private static int log(LogLevel level, String tag, String msg, Throwable tr) {
    switch (level) {                                    // AppLog.java:251
        ...
        case INFO:
        default:
            if (tr == null) {
                AppLog.i(tag, msg);                    // AppLog.java:283  <-- the cycle
            } else {
                AppLog.i(tag, msg, tr);                // AppLog.java:285
            }
            break;
    }
    capture(level, tag, msg, tr);                       // AppLog.java:289  (never reached)
    return 0;
}
```

`AppLog.i()` → `AppLog.log()` → `AppLog.i()` → … — a cycle with no end. The
stack of the thread ran out, and the app died with a `StackOverflowError`.

The same class held two more cycles of the same kind:

| Line | Code | What it did |
|------|------|-------------|
| `AppLog.java:243` | `return AppLog.isLoggable(tag, level);` | called itself |
| `AppLog.java:247` | `return AppLog.getStackTraceString(tr);` | called itself |
| `AppLog.java:298` | `AppLog.getStackTraceString(tr)` | called the cycle above, for every line with an error |

The cause of all three is the same: the logger was written as a **wrapper
around `android.util.Log`**, and the calls to `android.util.Log` inside it
were rewritten to calls of `AppLog` itself. The leftover
`import net.programmierecke.radiodroid2.logging.AppLog;` on line 5 of the
file — a class importing itself — is the fingerprint of that rewrite.

The rewrite is visible in the whole app, because `android.util.Log` was
replaced by `AppLog` everywhere in the phase that added the in-app log:

```diff
--- a/app/src/free/java/net/programmierecke/radiodroid2/GoogleProviderHelper.java
+++ b/app/src/free/java/net/programmierecke/radiodroid2/GoogleProviderHelper.java
-import android.util.Log;
+import net.programmierecke.radiodroid2.logging.AppLog;
...
-        Log.i("HLP","Google helper not installed because compiled as FREE version.");
+        AppLog.i("HLP","Google helper not installed because compiled as FREE version.");
```

The same replacement was applied **inside** `AppLog.java` as well — and there
it destroyed the logger, because the calls it made were the ones to
`android.util.Log` that the logger itself has to make.

**What the crash did besides killing the app:** `capture()` on line 289 was
behind the cycle and was never reached, so the in-app log (the ring buffer
and the log file) stayed empty. The feature was dead in the same way the app
was.

### What triggered it

Nothing special. The app writes its first line during the start:

```java
// RadioDroidApp.java:97
GoogleProviderHelper.use(getBaseContext());
```

```java
// GoogleProviderHelper.java:8
AppLog.i("HLP", "Google helper not installed because compiled as FREE version.");
```

`GoogleProviderHelper` and `RadioDroidApp` are **not** defective. They do
exactly what they should: one line of log at the start of the app. The first
line of the app was the first line of the logger, and the logger could not
survive it.

## 3. The fix

The logger now has **one way in and one way out**: every line goes into
`log()`, and `log()` hands it to the **sink** — the place where the line
really goes. The sink never calls back into the logger.

```
AppLog.i(tag, msg)
        │
        ▼
AppLog.log(level, tag, msg, tr)          ← the only way in
        │
        ├──► dispatch() ──► LogSink.write()  ──► AndroidLogSink ──► android.util.Log
        │                   (the end of the road)
        └──► capture()    ──► ring buffer + log file
```

### The files

| File | What it is |
|------|------------|
| `logging/AppLog.java` | the logger; the dispatch now goes to the sink |
| `logging/LogSink.java` | **new** — the interface of the end of the road |
| `logging/AndroidLogSink.java` | **new** — writes the line into logcat, via `android.util.Log` |
| `logging/LogStackTrace.java` | **new** — the stack trace of an error as a text |

### What changed in `AppLog`

1. **`log()` writes to the sink** instead of calling its own public methods.
   The line goes to logcat exactly as before, and the in-app log is filled
   again (`capture()` is reached now).
2. **`isLoggable()`** asks `android.util.Log`, and **`getStackTraceString()`**
   uses `LogStackTrace` — the same text that
   `android.util.Log.getStackTraceString()` produces, only without the
   dependency on Android, so it can be checked in a unit test.
3. **The self-import is gone.**
4. **`init()` survives a context without a cache directory** and without
   preferences. On the phone nothing changes; in a unit test the start of the
   app can now be exercised.

### The reentrancy guard

The cycle is gone. The guard is only a **safety net** for a sink that logs
while it logs — it does not hide the cycle, it breaks the one that is left:

* The logger counts how deep it stands in itself on the running thread.
* After **8** levels the line goes **straight to logcat** (through
  `AndroidLogSink`, which never calls back) and the number of such lines is
  counted in `AppLog.getReentrancyCount()`.

The line is **not** swallowed and the log is **not** switched off: the line
reaches logcat and is kept in the in-app log as well. The count is the
visible sign that something in the app logs inside the logger.

A sink that throws an exception is handled the same way: the failure is
counted (`AppLog.getSinkFailureCount()`), the line goes to logcat anyway, and
the app keeps running.

### What was **not** changed

* The levels, the format of a line, the ring buffer and the log file.
* `AppLog` stays a drop-in for `android.util.Log` — the same methods, the
  same signatures, the same return values.
* The privacy of the user: the logger has no redaction step today and none
  was added. Nothing that was hidden before is written now.
* `GoogleProviderHelper` and `RadioDroidApp` were **not** touched — they
  were not the cause.

## 4. The regression tests

All of them are unit tests, they need no phone, and they run in
`app/src/test/java/net/programmierecke/radiodroid2/logging/`:

| Test class | Tests | What it checks |
|------------|-------|----------------|
| `AppLogRecursionTest` | 6 | the logger never calls itself |
| `AppLogDispatchTest` | 11 | every level, every overload, the errors, the broken sink |
| `AppLogInitTest` | 9 | the preparation of the log at the start of the app |
| `LogFileStoreTest` | 6 | the log file is written, read and removed |

**The recursion is found without a crash.** Every test of
`AppLogRecursionTest` runs the logger on a thread with a **256 KB stack**.
A cycle runs out of that stack in a moment, so the test fails with a readable
message instead of taking the machine with it:

```
the logger called itself: java.lang.StackOverflowError ==> expected: <null> but was: <java.lang.StackOverflowError>
```

`theStartOfTheAppDoesNotRunOutOfStack()` walks the exact chain of the crash
report — `AppLog.init(context)` and `GoogleProviderHelper.use(context)` — on
that small stack.

### The proof that the tests catch the bug

The recursive dispatch was put back into `AppLog` (the `switch` of `log()`
calling `AppLog.v/d/i/w/e` again, `isLoggable` and `getStackTraceString`
calling themselves) and the tests were run:

```
$ gradlew :app:testFreeDebugUnitTest --tests net.programmierecke.radiodroid2.logging.AppLogRecursionTest

AppLogRecursionTest > aLineDoesNotCallTheLoggerAgain() FAILED
    org.opentest4j.AssertionFailedError: the logger called itself: java.lang.StackOverflowError
AppLogRecursionTest > everyLevelDoesNotCallTheLoggerAgain() FAILED
    org.opentest4j.AssertionFailedError: the logger called itself: java.lang.StackOverflowError
AppLogRecursionTest > theStackTraceOfAnErrorDoesNotCallTheLoggerAgain() FAILED
    org.opentest4j.AssertionFailedError: the logger called itself: java.lang.StackOverflowError
AppLogRecursionTest > theAnswerAboutALineDoesNotCallTheLoggerAgain() FAILED
    org.opentest4j.AssertionFailedError: the logger called itself: java.lang.StackOverflowError
AppLogRecursionTest > aSinkThatLogsWhileItLogsDoesNotRunOutOfStack() FAILED
    org.opentest4j.AssertionFailedError: the logger called itself: java.lang.StackOverflowError
AppLogRecursionTest > theStartOfTheAppDoesNotRunOutOfStack() FAILED
    org.opentest4j.AssertionFailedError: the start of the app ran out of stack: java.lang.StackOverflowError

6 tests, 6 failures
```

The whole class fails with the bug and is green without it. The proof is in
`build-logs/applog-regression-proof.log`.

## 5. The results

| Check | Before the fix | After the fix |
|-------|-----------------|---------------|
| Unit tests (`free`) | 358 tests, 0 failures | **390 tests, 0 failures** |
| Unit tests (`play`) | not run | **390 tests, 0 failures** |
| Lint (`:app:lintFreeDebug`) | — | **0 errors** (`abortOnError true`) |
| Debug APK (`free`) | — | `app/build/outputs/apk/free/debug/RadioDroid-free-debug-DEV-0.86.908-morckx-27d223b.apk` |
| Debug APK (`play`) | — | `app/build/outputs/apk/play/debug/RadioDroid-play-debug-DEV-0.86.908-morckx-27d223b.apk` |

The 32 new tests are the ones of the table above.

Both APKs carry `versionCode 104`, `versionName 0.86.908-morckx`,
`targetSdk 37` and the hash of the commit they were built from (`27d223b`,
which contains the fix `09e9b3d`). They are signed with the debug key of the
machine — see [`docs/BUILD.md`](../../docs/BUILD.md) § Signing.

## 6. What is **not** verified

* **No device verification.** There is no Android 17 device and no emulator in
  this environment (`adb devices` lists nothing). The crash was reproduced in
  a unit test on a thread with a small stack, and the fix was verified there
  and in the build — **not** on a phone. The start of the app on a Pixel 10
  Pro with Android 17 is **still to be checked**.
* **No instrumented test was executed.** Everything under
  `app/src/androidTest/` is still unexecuted.
* The playback, the background audio, the notification controls and the
  Android Auto integration were **not** exercised on a device. They were not
  touched by the fix — the logger is used by the whole app, so the first
  start of the app on a phone exercises them — but they are **not** claimed
  as verified.

## 7. How to check it on a phone

```powershell
adb install -r app\build\outputs\apk\free\debug\RadioDroid-free-debug-DEV-0.86.908-morckx-27d223b.apk
adb shell am start -n net.programmierecke.radiodroid2/.ActivityMain
adb logcat -s HLP RadioDroid
```

The app has to open, and the line of the google helper has to show up in the
logcat. The log can also be read inside the app: **Settings → Diagnostics**.

## 8. How the fix gets into the line of the work

The branch of the fix is `fix/applog-startup-recursion`, based on
`feature/next-phase-wiring` at `c3cc233`. The logger is **new to the
repository** — it was never committed before, so this branch brings the whole
package of the in-app log with it:

| Commit | What it holds |
|--------|---------------|
| `09e9b3d` | the logger with the fixed dispatch, the three new classes around it, the screen of the log, the 32 new tests, `versionCode` 103 → 104 |
| `9a8e2aa` | `PROJECT_STATUS.md` (phase 3.3) and this report |
| `4fe8d04` | the names of the built APKs in this report |
| `27d223b` | the rewrite that made the logger call itself, shown in this report — **the build of the APKs** |

The wiring of the log into the app (the `AppLog.init()` in
`RadioDroidApp`, the entry in `FragmentSettings`) belongs to the work in
flight and is **not** part of these commits.

**The fix has to be merged into `feature/next-phase-wiring` before the phase
work goes on.** Checking that branch out without the merge removes the
package of the log from the working tree, because it is not part of that
branch.
