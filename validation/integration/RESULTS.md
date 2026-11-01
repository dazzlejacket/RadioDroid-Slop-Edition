# The integration of the phases — inside the product

**Date:** 2026-11-01

This phase did **not** change the product. The integration of Phase 20, Phase
21 and Phase 22 was already in the history of this repository, and the phase
proved it on a phone.

| | |
|---|---|
| the branch | `feature/metadata-pipeline-audit` |
| the commit of the code | `d39a2fa4c9452c9e505b40db36016e4f00e778fa` — the commit the package was built from |
| the commits after it | the tracker of the product and the evidence of this phase — **no code** (`git log --oneline d39a2fa4..HEAD`) |
| the package that was on the phone | `RadioDroid-free-debug-DEV-0.86.912-morckx-d39a2fa4.apk` |

The commits of the phases are **ancestors** of that tip, in one straight line:
`e08e4239` (Phase 20) → `5efe5c47` (Phase 21) → `54fdae56` (Phase 22) →
`d39a2fa4`. Every other branch of this repository was strictly behind it, so
no branch held work that the tip was missing. Nothing was reset, cleaned,
discarded, overwritten or cherry-picked, and the working tree was clean.

## What was checked in the code

Only two files are touched by more than one phase, and both keep the work of
every phase:

| File | Phase 20 / Phase 21 | Phase 22 |
|---|---|---|
| `FragmentPlayerFull.java` | the hint of a song that was found but not heard (`:715-724`) | the song, the artist and the state of the stream (`:137-138`, `:259-260`, `:782-806`, `:840-844`) |
| `ActivityMain.java` | the entry of the drawer and the shared address (`:79`, `:179`, `:538`, `:580`, `:584`, `:1040`, `:1869`) | the app bar and the row of the mini player (`:95`, `:403`, `:927`, `:1282-1310`, `:1505`) |

The settings were the third place: `res/xml/preferences.xml` went from
thirteen groups to seven, and **not one key of a setting was lost** — only the
twelve old keys of the groups were replaced by the seven new ones, and
`last_fm_api_key`, which stood twice, stands now once.

There is no conflict marker anywhere in `app/src`.

## The build of the combined tree

```
BUILD SUCCESSFUL in 1m 47s
98 actionable tasks: 98 executed
```

* **1244 tests in 147 suites — 0 failures, 0 errors, 3 skipped.**
* **lint: 921 issues, 0 errors**, under `abortOnError true`.
* Both debug packages built (free and play).

## The walks on the phone

| Walk | Result |
|---|---|
| Phase 21 — Add Station and the modern import | **19 of 19 steps** |
| Phase 22 — the interface, light and dark | **0 checks failed** in both |
| The full player, the notification, the media session | **0 checks failed** |
| Ibero 90.9 | **0 checks failed** |
| The playback with the screen off | **PASS** |

The data of the user was fingerprinted before and after the install and is
**identical**; `firstInstallTime` stayed at the 25th of October, so nothing
was uninstalled.

## Where the evidence is

The full report and the raw logs are in the outer repository of the
workspace:

* [`INTEGRATED_RELEASE_AUDIT.md`](../../../INTEGRATED_RELEASE_AUDIT.md)
* [`validation/integration/RESULTS.md`](../../../validation/integration/RESULTS.md)
