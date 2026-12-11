# Audit readiness — v2.0

Status: candidate for audit; not verified release. Java baseline: fde98e8. No claim of successful Android compile or physical test until CI/device evidence is recorded.

## Evidence
Local Python SQLite in-memory test passed: v1 schema migration and row preservation, auto-increment, group and record newest-first order (including update with same original post time), search and exact date window, favorite retention and picture FK cascade. This tests SQL semantics, not Room generation or Android runtime.
Android instrumentation tests written in HistoryDatabaseTest.kt; not yet executed. Build/compile, lint, installation, screenshots and runtime behavior require verification.

## Audit gates
| Area | Acceptance | Status |
| --- | --- | --- |
| Compile | debug APK + test APK + lint pass | pending CI |
| Migration | install v1, seed, update with same signing key, data + access remain | SQL passed; device pending |
| Capture | foreground/background, reboot, lock screen, revocation, rapid events, grouped messages, ongoing toggle | pending device |
| Chronology | two apps, update older app, same timestamp, date filtering, imported older data | SQL passed; UI pending |
| Original action | two chats/email, tap corresponding history link; cancellation, token reuse, reboot, no wrong fallback | pending device; Android-dependent |
| Privacy | no autonomous network transfer, permission controls, biometric/PIN, relock, screenshot protection, backup warning | pending device and merged manifest |
| Data | search, favorites, cascade delete, retention, pause, app exclusion, backup bounds/import | SQL partial; device pending |
| Performance | 10k/100k records, scroll, burst recording, battery and storage | pending measurement |
| UI | compact phone, dark theme, large font, accessibility, empty and error states | pending screenshots and device |
| HyperOS | real Redmi/Xiaomi background behavior and restart | pending physical test |

## Known limitations / risks
System-owned PendingIntent cannot be serialized durably; only in-memory tokens and exact matching active notifications can be restored. A source app may change/cancel the underlying action at any time. Synchronous token invalidation and sequence tickets reject stale queued actions. Tests must still check wrong-target risk under concurrent updates; no fabricated deep links. Notification access restrictions, sensitive content, killed processes, queue overflow and aggressive battery management can cause gaps. Capture is text snapshot plus small accessible bitmap, not arbitrary attachments. Export is plain JSON text-only; repeated import can duplicate records. Biometric gate does not separately encrypt the database. SQL search uses SQLite lower() (not full multilingual FTS); large data performance is unbenchmarked. No release signing or Play Store distribution yet.

Before audit completion, attach CI run evidence and device test results to this file. Preserve main branch and previous Git history.
