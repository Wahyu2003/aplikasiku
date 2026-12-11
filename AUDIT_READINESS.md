# Audit — Riwayat Notifikasi v2.1

Status: audit in progress; v2.0 compiled and lint passed, v2.1 fixes awaiting CI/emulator results. Not a verified production release.

## Verified baseline v2.0
- Commit c05b560f5a2476d5f8db6112709d3c0b8b592737, run 48709804787, success.
- Debug APK and instrumentation APK compiled; lint passed. Unit task NO-SOURCE; device tests not executed in that run.
- Debug APK archive artifact 16485491206, 10,579,150 bytes. https://github.com/Wahyu2003/aplikasiku/actions/runs/48709804787
- Previous Java baseline fde98e8 remains in history.

## Findings and fixes in v2.1
| ID | Severity | Finding | Fix / verification status |
|---|---|---|---|
| A01 | High | Queued events may survive pause, exclusion, or clear | Serialize policy changes with capture and invalidate previous generation. Regression unit test added. |
| A02 | High | Dependency could introduce INTERNET permission | Explicit manifest removal + APK permission inspection + device test. |
| A03 | Medium | Stale results from previous filter can display after navigation | Key result to filter and show only matching records. |
| A04 | Medium | Date and displayed timestamps did not reflect newest update order | Use capture time consistently for display, filtering, group sorting and retention. |
| A05 | Medium | Growing list loads all previous entries | SQL LIMIT/OFFSET, 100 rows per page, next/previous. Deep offsets still need device performance test; incoming events can shift page contents. |
| A06 | Medium | Oversized notification bitmap may fill capture queue | Reject bitmap >1 MiB; preview still limited to 384px/64KiB. |
| A07 | Medium | Capture callback exceptions and concurrent loss counts | Catch exceptions; update count atomically; use BundleCompat for typed retrieval. |
| A08 | Medium | Lock screen/content could overlap system UI or keyboard | Add safe drawing padding to lock screen and IME padding to lists. |
| A09 | High (residual) | Source PendingIntent can be canceled or changed; no durable exact target | Existing immediate invalidation, sequence tickets and no fake fallback. Add regression test for reused tokens; real target navigation still needs verification. |
| A10 | Medium | Build previously had no actual device tests | CI adds API 30 and 35 emulator matrix; migration, SQL, original token reuse, manifest and external notification smoke tests. |
| A11 | Medium (residual) | Debug signing key may change across CI runners | Do not uninstall a working copy with personal data without backup; use consistent private signing key for production updates. No key committed. |

## Actual isolated SQL evidence for v2.1
Python SQLite in-memory regression: 6 assertions passed (latest group, date based on update, paging, search, retention, image cascade). 100,000 synthetic rows / 100 groups: group query about 4.7ms; 100-row page at offset 99,000 about 5.7ms in container. These are host-specific measurements, NOT Android benchmarks. Android Room migration and device runtime are independent tests.

## Remaining gates
- Compile/lint/unit + emulator results for v2.1; test build and actual execution must both pass.
- Redmi/HyperOS physical test: access permission, background, locked screen, reboot, force stop, notification updates, battery, RAM, storage.
- Real original destination tests: separate WhatsApp chats, Gmail, canceled or reused token, no fallback. No guarantee after reboot or app changes action.
- UI/UX review of actual screen: small/large display, large font, accessibility, dark mode, settings navigation, biometric relock.
- Capture limitations: Android restrictions, inaccessible sensitive content, group summaries excluded, no backfill of unseen notifications; 256-event queue, oversized images ignored. Pausing/clearing/changing exclusion intentionally discards queued events from prior generation, possibly unrelated apps.
- Backup JSON is plain text only; repeat imports may duplicate entries. No image/token backup. Android SAF destination may be cloud if user selects it.
- Biometric screen lock is not independent database encryption. No stable release signing yet. No release claim until device evidence is recorded.

See APP_README.md for usage. Do not overwrite main or delete Git history.
