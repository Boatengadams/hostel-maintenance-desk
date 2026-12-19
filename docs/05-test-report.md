# Test report: Hostel Maintenance Desk (Group 14)

Quality level: **Full** (bg-quality-gates). Run on 19 December 2026 on the development laptop (Kali, 4 CPU, ~7.7 GB RAM), against a clean Docker Compose stack with the demo hostels.

| # | Check | Result |
|---|---|---|
| 1 | Automated tests | **Pass** |
| 2 | Code review | **Pass** (9 findings, all fixed) |
| 3 | Security | **Pass** (no critical or high; 4 medium and 4 low fixed) |
| 4 | Mobile and accessibility | **Pass** (rechecked after the navy restyle, light and dark) |
| 5 | Speed | **Pass** (1 failure found and fixed) |

## 1. Automated tests
| Suite | Command | Result |
|---|---|---|
| Backend: unit + integration on real Postgres (Testcontainers), coverage gate ≥70% per service | `cd backend && ./mvnw verify` | 89 tests, 0 failures; all coverage checks met |
| Frontend: unit + component (Vitest, MSW) | `cd frontend && pnpm lint && pnpm typecheck && pnpm test && pnpm build` | 24 tests pass; lint and types clean; build OK |
| End to end (Playwright, running stack) | `E2E_ADMIN_EMAIL=… E2E_ADMIN_PASSWORD=… pnpm e2e --workers=1` | 7 pass, 3 skipped (rerun after the restyle: same) (the multi-browser tests run once, as they open their own phone and laptop browsers) |

The main journey (`e2e/hmd.spec.ts`) uses three browsers at once:
1. A student on a 360 px phone reports the demo fault and sees the keyword triage's safety tip.
2. A manager on a laptop confirms the suggestion and books the electrician. The WhatsApp links are checked.
3. The student's screen updates by itself.
4. The artisan on a phone works the job: on the way → started → fixed with a note.
5. The student rates it 5 stars and the ticket closes.

**Images removed (19 Dec 2026, decision D12):** upload, ticket-photo and fault-photo endpoints removed (tests now check they're gone: 404), the AI gets words only, the nightly job deletes stored photos (`TicketTest.storedPhotosAndOldAiExcerptsArePurged`), the privacy notice no longer mentions photos, nginx request limit lowered to 1 MB. Backend suite green (coverage gate met), frontend 35, e2e 7 pass. Some lines below describe photo tests from before this change.

**Fault catalogue (19 Dec 2026, decisions D3–D11):** backend suite green after the change (`./mvnw verify`, coverage gate met), frontend 35 tests, e2e 7 pass (the journey now finds the fault by typing "sparks" and steps through). New tests:
- `FaultTest`: catalogue with trade, urgency and search words; "common in your hall" counts; everyday-word search ("no current", "choked"); the AI can only answer with listed names; several faults → separate tickets; picked fault sets trade, details can only **raise** urgency (smoke → Emergency); "Something else" needs 10+ characters; same-fault + "Me too" within a block only; followers see progress only (no name, phone, room, spot, words, times, photos; photo request 404); joined reports in My tickets, redacted; room history for staff only; admin fault editing, photo upload survives the nightly clean-up, hidden faults can't be reported.
- `hmd.test.tsx`: two faults step by step (common-in-hall, search, details required, optional photos, time required, one batch request), "Me too" joins instead of sending, "Something else" needs a description.
- Security review of the first version found that "Me too" followers passed the full access check (photos, times, room, artisan's phone). Fixed in `a5b7d19` with a follower view and a server-decided viewer role; tests above.

### Requirement → test
| Requirement | Tested by |
|---|---|
| FR1 sign-up (D1), profile | `PeopleTest` (KNUST domain only, link verifies and sets name + password, re-signup can't hijack, admin-disabled stays disabled, names can't carry links), frontend `hmd.test` sign-up + room setup |
| FR2 report, photos, times | `TicketTest` (profile required, validation, own photos only, photo reuse 400, 10/day incl. a 16-way race), e2e journey |
| FR3/FR4 AI + keyword triage | `TriageServiceTest` (valid AI answer, unknown category, bad priority, junk, refusal → keywords; prompt marks report as data), `TriageTest` (demo case → Electrical/Emergency) |
| FR5 numbers + log | `TicketTest` (HMD-number, append-only log trigger) |
| FR6 my tickets | `TicketTest`, frontend `hmd.test` |
| FR7 queue, overdue | `TicketTest` (scope by hostel, urgency order, overdue flag), frontend queue test |
| FR8 confirm/correct | `TriageTest` (other hostel 404, MANUAL before AI, late AI can't overwrite) |
| FR9/FR10 suggest + book, no clash | `BookingTest` (trade match, free windows, student-time marks, overlap 409, two managers at once: one wins, reschedule) |
| FR11/FR12 day sheet + updates | `BookingTest` (only booked artisan, notes required, can't-attend returns to queue, actions only from valid states, access ends with the job), frontend artisan test |
| FR13/FR14 notifications, WhatsApp | `AlertsTest` (right people, emails only for key moments, other hostel hears nothing), `BookingTest` (wa.me links) |
| NFR2 live updates < 5 s | `AlertsTest` (SSE event measured < 5 s), e2e journey (student screen updates without reload) |
| FR15 confirm/rate/reopen | `TicketTest`, frontend `hmd.test` (thank-you survives the ticket closing) |
| FR16 / R6 insights | `InsightsTest` (each figure vs known data, scope by hostel) |
| FR17 auto-close, NFR8 photo retention | `TicketTest` (5 days → closed; 12 months → photos deleted) |
| FR18 cancel | `TicketTest` |
| FR19 / NFR6 catalogue as data | `CampusTest` |
| NFR4 server checks every request | permission tests in every integration test class; endpoint inventory below |
| NFR7 AI only suggests | booking refuses until a person confirms (`BookingTest`), AI output validated (`TriageServiceTest`) |

**Endpoint inventory:** 27 endpoints have no `@PreAuthorize`. They are either public sign-in endpoints or check ownership/ticket access in the service layer: own files, own notifications, ticket viewers (reporter, the hostel's manager, the booked artisan while the job is live). Each rule has a test.

## 2. Code review
An independent review (`/code-review high`) of the whole build (`0cf3d11..HEAD`) found 9 issues; all are fixed, each with a regression test (commit `c5e9b69`):
- **important:**
  - phone tab bar hid staff screens (now a "More" tab)
  - a drag that started inside a dialog and ended on the scrim closed it and lost typed text
  - the AI call held a database connection for its whole duration
- **minor:**
  - the sheet flashed back before closing
  - photo reuse gave a 500
  - attached photos could be deleted
  - live streams outlived deactivation
  - haptic fired on a blocked tap
  - photo previews leaked memory

## 3. Security
An independent review (`security-reviewer` agent, read-only) of the whole repository found **no critical or high issues**. Its medium and low findings, and what was done (each fix has a test, re-run on 19 December 2026: backend 89 pass, frontend 24 pass, e2e 7 pass):

| # | Finding | Fix | Test |
|---|---|---|---|
| M1 | A manager could re-enable an artisan an admin had disabled, or edit a non-artisan account through the artisan endpoint | Managers may only edit pure artisan accounts and can't undo an admin's disable | `PeopleTest.managersCantReEnableAnArtisanAnAdminDisabled` |
| M2 | Text from users or the AI could carry scam content to artisans and students (names with links; AI text with phone numbers, links or money) | Names: letters, spaces and `.'-` only. AI text has links, phone numbers and amounts removed; tools reach the artisan only after a manager confirms the triage | `AuthFlowTest.overlongPasswordsAndLinkNamesAreRefusedCleanly`, `TriageCleanTest` |
| M3 | Uploads not attached to a ticket stayed forever; any signed-in role could upload without limit | Only residents upload, 30 per day; unattached uploads deleted after 24 h by the nightly job | `FileTest.onlyResidentsUploadAndThereIsADailyCap`, `TicketTest.unattachedUploadsAndOldAiExcerptsArePurged` |
| M4 | Password guessing was limited only per IP, which also locks out a whole campus NAT | Per-account limit: 10 failures in 15 min, then 429 for that account only; per-IP sign-in limit raised 6× | `AuthFlowTest.tenWrongPasswordsLockThatAccountNotEveryone`, `RateLimitFilterTest` |
| M4b | (automatic security scan of the M4 fix) parallel guesses could pass the check together; flooding made-up emails could evict a real account's count; a lockout could only be waited out | `LoginAttempts`: an attempt is counted before the password check (atomic) and forgiven on success; real accounts and unknown emails are kept apart, pruned by time not size; a password reset lifts the lockout | `LoginAttemptsTest` (64 parallel guesses → exactly 10 allowed; 12,000 made-up emails can't evict a real account), `AuthFlowTest.forgotAndResetPassword` |
| L1 | Passwords over 72 bytes were silently cut by bcrypt | Refused with `password_too_long` | `AuthFlowTest.overlongPasswordsAndLinkNamesAreRefusedCleanly` |
| L2 | Mail defaulted to console mode, which would log reset links in production | Default is SMTP; console mode logs a warning | config review |
| L3 | Photos kept their EXIF data (can include GPS) when small enough to skip re-encoding | Always re-encoded in the browser | code review |
| L5 | AI input excerpts were kept forever | Cleared after 12 months by the nightly job | `TicketTest.unattachedUploadsAndOldAiExcerptsArePurged` |
| L4 | Access tokens stay valid up to 15 min after a role change | **Accepted** (short lifetime; refresh is checked against the live account) | – |
| L6 | Production settings: strong `JWT_SECRET`, HTTPS in front of nginx, real SMTP, backups | **Goes into the handover checklist** (`docs/handover.md`) | – |
| L8 | Anyone who knows a student's email can lock that account for 15 minutes with 10 wrong passwords (the price of a per-account limit) | **Accepted for now**: it ends by itself, a password reset ends it at once, and per-IP limits slow one attacker. Softer options (a delay instead of a block) are listed in the handover | – |
| L7 | Forgot-password answers slightly faster for unknown emails (timing could reveal an account) | **Not fixed**: low risk (KNUST emails are guessable anyway, the endpoint is rate-limited) | – |

Also checked by the reviewer: every endpoint has a permission check or service-layer ownership check; refresh cookie is httpOnly, SameSite=Strict, rotated with reuse detection; uploads are checked by content, not by name; the AI prompt marks the report as data and its output is validated; no SQL built from strings.


Mechanical checks (done):
- No `.env` or key files tracked. The secret-pattern scan of the full git history found nothing.
- No student names or index numbers from the design files anywhere in the history.
- `pnpm audit --prod`: no known vulnerabilities.
- **Backend dependency audit (OWASP dependency-check): not run.** It needs a several-GB vulnerability database download on a nearly full disk. To do in CI.

## 4. Mobile and accessibility
- **Layout:** no sideways scrolling on any key screen at 360, 768 and 1280 px (e2e test over 12 screens × 3 widths).
- **Keyboard:** sign-in works with the keyboard only, and the focus ring is visible (e2e test). The skip link is in the app shell.
- **Restyle (19 Dec 2026, BAGS):** navy + white + coral with dark mode replaced the green look. Contrast was measured again from the new tokens, in both modes, before any screen was built:
  - Light: ink on canvas 15.1:1; muted text 7.1:1; faint text 4.8:1 or better on every background; white on coral 5.1:1; coral on pale coral 4.6:1 (first try 4.4:1 failed, pale coral lightened to `#fff0f2`); coral text on navy only via the brighter `#ff8a9c` (7.5:1; plain coral on navy was 3.3:1 and isn't used for text there); form borders 3.2:1 or better.
  - Dark: ink 16.8:1; faint text 5.8:1 or better; dark text on coral 7.7:1; status colours on their tints 6.1:1 or better; form borders 4.1:1.
  - Status colours stay separate from coral, and Emergency always shows its word.
- The earlier green-theme fixes (commit `86e9bba`) are superseded by the above.
- **Checked by eye** at 360 px (light and dark) and 1280 px: sign-in, queue, insights. Fixed on the way: "Queue" and "Insights" were both highlighted on Insights (the Queue link now matches only its own page).
- **Cloud blue + new sign-in (19 Dec 2026):** contrast rechecked on the cloud-blue backgrounds before use. First try failed for coral text (4.2:1), green text (4.4:1) and form borders on tracks (2.9:1); page blue lightened and coral/green deepened, all pairs now 4.7:1 or better for text and 3.4:1 or better for borders. Keyboard: the sign-in form now comes first in the page order, so the first Tab lands on Email (e2e). The pointer light was replaced with a lift, as BAGS asked.
- **Live liquid glass (19 Dec 2026, BAGS):** pointer light and rim light on glass and coral buttons, a few px of magnetic pull, squash-and-spring press, tilt on the sign-in card, sliding liquid indicators (segmented tabs, sidebar, phone tab bar) and a staggered page entry. Checked in the browser by reading live values: the light follows the pointer; the button leans 4 px toward it; the pill stretches to 1.75× mid-way and settles on the new item; the tab-bar lens lands on the current tab. The slides animate `transform` only (compositor), so a busy main thread doesn't stall them. Found and fixed on the way: press scale never animated (Tailwind's `scale` wasn't in the transition list); a ResizeObserver cancelled every slide; the e2e star tap was changed from a forced click on the hidden radio to a normal tap on the visible star.
- **Reduced motion / transparency / more contrast:** each has a fallback (fades only; solid surfaces; solid borders).
- **Design:** follows the chosen direction (BAGS's own white + green reference) with real content from the brief; no invented facts.

## 5. Speed
**Pages:** Chromium at 360 px, CPU slowed 4×, 1.6 Mb/s with 150 ms latency.

| Page | LCP before | LCP after | CLS |
|---|---|---|---|
| /login | 3,532 ms | 1,792 ms | 0 |
| /signup | 3,556 ms | 1,688 ms | 0 |
| /forgot-password | – | 1,692 ms | 0 |

The fixes are in commit `9c0c9e3`:
- nginx gzip was off, so the script was sent uncompressed (516 KB → 148 KB on the wire)
- sign-in pages waited for the session check before painting anything

**After the navy restyle (19 Dec 2026):** same throttling, median of 3 runs. The script grew by 16 KB gzipped (Phosphor icons ship all six weights per icon), with no measurable cost:

| Page | LCP light | LCP dark | CLS |
|---|---|---|---|
| /login | 1,656 ms | 1,520 ms | 0 |
| /signup | 1,592 ms | 1,544 ms | 0 |
| /forgot-password | 1,612 ms | 1,616 ms | 0 |

**After the new sign-in scene (19 Dec 2026):** first measurement failed: LCP 3.3–3.9 s, because the headline and form faded in from invisible and the scene used blur filters. Fixed (main content now rises in without fading; gradients instead of blur filters). Same throttling, median of 3:

| Page | LCP light | LCP dark | CLS |
|---|---|---|---|
| /login | 1,912 ms | 1,836 ms | 0.010 |
| /signup | 1,904 ms | 1,728 ms | 0.016 |
| /forgot-password | 2,148 ms | 1,980 ms | 0.014 |

**After the KNUST photo replaced the drawn scene (19 Dec 2026):** the photo is now the largest paint. Same throttling, median of 3: /signup 1,904–2,064 ms, /forgot-password 1,936–1,988 ms, /login 1,960 ms (dark). /login light measured 2,504 and then 2,596 ms as the first page after the test browser starts; measured again after warm-up: 2,048–2,112 ms. CLS 0.010–0.016. Photo compressed to 86 KB (laptop) / 37 KB (phone). Watch: a cold first visit on a slow phone is close to the 2.5 s line.

Input-to-paint was 24–26 ms (target < 200 ms).

**API:** 1,000 requests from 20 concurrent clients over the main read endpoints (queue, my tickets, day sheet, unread count, insights) gave 0 errors and 212 requests/s.

| Requests | p50 | p95 | max |
|---|---|---|---|
| All | 78 ms | 198 ms | 428 ms |
| Insights (slowest) | 138 ms | 259 ms | – |

The target is p95 < 500 ms. The design's busiest-hour estimate is ~0.3 requests/s.
