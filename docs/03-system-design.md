# System design: Hostel Maintenance Desk (Group 14)

BAGSGRAPHICS TECHNOLOGIES · draft v0.1 · 17 December 2026 · built on `bg-system-template`
Requirement IDs refer to [requirements.md](requirements.md).

## 1. Requirements in numbers
- **Speed:** API answers in under 300 ms (95th percentile) for queue, day-sheet and ticket screens. Live updates reach open screens in under 5 s (NFR2). Reporting a fault takes under 2 minutes on a phone (NFR1).
- **Uptime:** 99% a month for the API. Reporting works when the AI, email or internet to Anthropic is down (NFR3, NFR9).
- **Security:** sign-in for everyone. Every endpoint checks role and hostel scope on the server. Photos are only readable by the reporter, the hostel's manager and the booked artisan.
- **Privacy:** Act 843 notice at sign-up; photos deleted 12 months after close (NFR8).
- **Budget:** runs on one small VPS (2 vCPU, 4 GB) for under GHS 400 a month, AI included.

## 2. Estimates
Pilot: 2 halls, then up to 10 halls.

| Item | Sum | Result |
|---|---|---|
| Users | 10 halls × ~800 residents + 10 managers + ~30 artisans | ~8,000 accounts |
| Tickets a year | 8,000 residents × ~1.5 faults a year | ~12,000 tickets/year (~35 a day; peaks of ~150 a day at semester start) |
| Busiest hour | 150 tickets × 1 report + ~20 views each ÷ 3 busy hours | ~1,000 requests an hour, about 0.3 a second |
| Live connections | Open screens at peak: ~200 | 200 server-sent event streams; virtual threads handle this easily |
| Database growth | 12,000 tickets × ~5 KB (ticket, log, AI, booking, notifications) | ~60 MB a year |
| Photo storage | 12,000 × 1.5 photos × ~400 KB (resized in the browser to 1600 px, JPEG/WebP) | ~7 GB a year; deleted 12 months after close, so steady at ~7–8 GB |
| AI cost | 12,000 × (~2,000 input tokens with photo + ~300 output) on Claude Opus 5.5 ($4 / $20 per MTok) | ~$96 input + ~$72 output = ~$170 a year (~GHS 180 a month). Claude Haiku 5.5 would be ~$5 a year |

**Conclusion:** the numbers are small. One API, one Postgres and local disk are enough. No queue, cache or extra services.

## 3. Data model
New tables beyond the template's users, roles, audit, notifications, files and AI log.

```mermaid
erDiagram
  HOSTEL ||--|{ ROOM : contains
  HOSTEL ||--o{ HOSTEL_MANAGER : "managed by"
  USERS ||--o{ HOSTEL_MANAGER : manages
  USERS ||--o| RESIDENT : "is a"
  RESIDENT }o--|| ROOM : "lives in"
  USERS ||--o| ARTISAN : "is a"
  ARTISAN }o--o{ CATEGORY : "skilled in"
  RESIDENT ||--o{ TICKET : reports
  ROOM ||--o{ TICKET : "located in"
  CATEGORY |o--o{ TICKET : categorises
  TICKET ||--|{ TICKET_STATUS_LOG : has
  TICKET ||--o{ TICKET_PHOTO : has
  TICKET ||--o| TRIAGE : "classified by"
  TICKET ||--o{ BOOKING : "booked in"
  ARTISAN ||--o{ BOOKING : attends
  HOSTEL {
    uuid id PK
    string name UK
    string area
  }
  ROOM {
    uuid id PK
    uuid hostel_id FK
    string block
    string room_no
    int capacity
  }
  RESIDENT {
    uuid user_id PK
    uuid room_id FK
    string phone
    timestamptz notice_accepted_at
  }
  ARTISAN {
    uuid user_id PK
    string phone
    boolean active
  }
  CATEGORY {
    uuid id PK
    string name UK
    string_array keywords
  }
  TICKET {
    uuid id PK
    bigint number UK
    uuid reporter_id FK
    uuid room_id FK
    uuid category_id FK
    string priority
    string status
    string description
    string spot
    jsonb preferred_windows
    boolean triage_confirmed
    int rating
    timestamptz due_at
    timestamptz closed_at
  }
  TICKET_STATUS_LOG {
    uuid id PK
    uuid ticket_id FK
    string from_status
    string to_status
    uuid actor_id
    string note
    timestamptz at
  }
  TICKET_PHOTO {
    uuid ticket_id FK
    uuid file_id FK
    int position
  }
  TRIAGE {
    uuid ticket_id PK
    string source
    uuid suggested_category_id
    string suggested_priority
    numeric confidence
    string reason
    string safety_tip
    string tools
    uuid final_category_id
    string final_priority
    uuid confirmed_by
  }
  BOOKING {
    uuid id PK
    uuid ticket_id FK
    uuid artisan_id FK
    uuid booked_by
    tstzrange visit
    boolean current
  }
```

**Constraints that enforce rules:**
- `ROOM (hostel_id, block, room_no)` is unique.
- `TICKET.number` comes from a Postgres sequence. Shown as `HMD-0042`.
- `TICKET.rating` is between 1 and 5 and is set only when the ticket is closed.
- **No double booking (R3)** is enforced by the database, not just the code: `EXCLUDE USING gist (artisan_id WITH =, visit WITH &&) WHERE (current)` on `BOOKING`. Two managers booking the same slot at the same moment can't both succeed.
- `BOOKING`: at most one current booking per ticket (partial unique index on `ticket_id WHERE current`).
- `TICKET_STATUS_LOG` is append-only, protected by a trigger like the audit log's.
- `due_at` is set from the priority's overdue time (R4) when the priority is confirmed.
- Settings table `PRIORITY_SLA(priority PK, hours)`.

**Main queries and indexes:**
| Query | Index |
|---|---|
| Manager queue: open tickets in my hostels, by priority, then age | `ticket (status, priority, created_at)` + `room (hostel_id)` |
| Overdue flags | `ticket (due_at) WHERE status NOT IN ('FIXED','CLOSED','CANCELLED')` |
| My tickets (student) | `ticket (reporter_id, created_at desc)` |
| Day sheet (artisan, date) | GiST on `booking (artisan_id, visit) WHERE current` (the same index serves the exclusion constraint) |
| Workload for suggestions | count of current bookings per artisan in the next 7 days, using the same index |
| Repeat-fault rooms | `ticket (room_id, created_at)` |

The tables are in third normal form. `preferred_windows` is JSONB (1–5 small date/time ranges, only ever read with the ticket), so it doesn't get a table of its own.

## 4. API and contracts
Template endpoints (auth, admin users and roles, audit, notifications, files, AI log) stay as they are. New endpoints:

| Method + path | Who | Input | Output | Errors |
|---|---|---|---|---|
| POST `/api/residents/me` | signed-in user with no profile | `{roomId, phone, noticeAccepted}` | Resident | 400 validation, 409 already registered |
| GET `/api/hostels` (+ `/{id}/rooms`) | any signed-in user | — | hostels, rooms | — |
| POST `/api/tickets` | resident | `{description, spot, photoFileIds[0..3], preferredWindows[1..5]}` | Ticket 201 (AI fills in later) | 400 validation |
| GET `/api/tickets/mine` | resident | page | Page<Ticket> | — |
| GET `/api/tickets/{id}` | reporter, hostel manager, booked artisan, admin | — | Ticket with log, triage, booking | 404 if not allowed |
| POST `/api/tickets/{id}/confirm` | reporter, when FIXED | `{rating 1..5, comment?}` | Ticket | 409 wrong status |
| POST `/api/tickets/{id}/reopen` | reporter, when FIXED | `{comment}` | Ticket | 409 |
| GET `/api/manage/queue` | manager (own hostels), admin | filters, page | Page<QueueItem> with overdue flag | — |
| PUT `/api/manage/tickets/{id}/triage` | manager | `{categoryId, priority}` | Triage | 409 closed |
| POST `/api/manage/tickets/{id}/cancel` | manager | `{reason}` | Ticket | 409 |
| GET `/api/manage/tickets/{id}/artisan-suggestions` | manager | `?date` | ranked artisans with free windows | 409 triage not confirmed |
| POST `/api/manage/tickets/{id}/booking` | manager | `{artisanId, date, windowStart}` | Booking + WhatsApp links | 409 slot taken, 409 triage not confirmed |
| GET `/api/jobs/day?date=` | artisan | — | DaySheet | — |
| POST `/api/jobs/{bookingId}/status` | the booked artisan | `{status: ON_THE_WAY, STARTED, FIXED, CANNOT_ATTEND; note}` | Job | 409 bad transition, 400 note required for FIXED and CANNOT_ATTEND |
| GET `/api/live` | any signed-in user | — | SSE stream of `ticket-changed {id, status}` events for tickets the user may see | 401 |
| GET `/api/manage/insights` | manager, admin | `?from&to&hostelId` | figures from R6 | — |
| CRUD `/api/admin/hostels`, `/rooms`, `/categories`, `/artisans`, `/sla` | admin (managers for artisans) | — | — | 409 in use |

Permissions added to `Permissions.java`: `tickets:report`, `tickets:manage`, `jobs:work`, `catalog:manage`, `insights:read`. Roles: RESIDENT, MANAGER, ARTISAN (plus the template's ADMIN).

## 5. Architecture
One Spring Boot application with one Postgres, as the template has it. The only additions are server-sent events and image input to the AI.

```mermaid
flowchart LR
  P[Phone or laptop browser] -->|HTTPS| N[nginx: web files + /api proxy]
  subgraph VPS [VPS: Docker Compose]
    N --> A[Spring Boot API]
    A --> D[(PostgreSQL 18)]
    A --> F[/Uploads volume/]
  end
  A -->|HTTPS, optional| C[Claude API]
  A -->|SMTP| M[Email provider]
  P -.->|"wa.me link"| W["WhatsApp on the user's phone"]
  D -.->|"nightly encrypted backup"| B[("Off-site backup")]
```
nginx needs `proxy_buffering off` on `/api/live` so events aren't held back.

## 6. Detailed design
### 6.1 Module map
Each module is a package under `com.bagsgraphics.hmd` and a folder under `frontend/src/pages`. The full cards are in [modules/](modules/).

| Module | Responsible for | Uses |
|---|---|---|
| `campus` | Hostels, rooms, categories (with keywords), overdue times | — |
| `people` | Resident profiles (room, phone, privacy notice), artisan profiles (trades, active), manager-to-hostel links | template `user`, `campus` |
| `ticket` | Reporting, ticket numbers, the status machine, the status log, photos, confirm, rate, reopen, cancel, auto-close | `campus`, `people`, template `file` |
| `triage` | AI and keyword classification after a report, and the manager's confirmation or correction | template `ai`, `ticket` (events + `TicketService.applyTriage`) |
| `booking` | Artisan suggestions, clash-free scheduling, day sheets, artisan job updates | `ticket` (`TicketService.transition`), `people`, `campus` |
| `alerts` | Turning ticket events into in-app notifications, emails, WhatsApp links and live SSE pushes | template `notification`, events from `ticket` and `booking` |
| `insights` | Summary figures (R6), read-only | read-only queries over `ticket`, `triage` and `booking` tables |

There are no cycles: `ticket` publishes Spring application events (`TicketReported`, `TicketStatusChanged`). `triage` and `alerts` listen to them **after the transaction commits**, so a failing listener can never undo a saved ticket (R1, NFR3).

### 6.2 Ticket states
```mermaid
stateDiagram-v2
  [*] --> OPEN : student reports (saved before AI)
  OPEN --> BOOKED : manager confirms triage and books
  BOOKED --> BOOKED : manager reschedules
  BOOKED --> ON_THE_WAY : artisan
  ON_THE_WAY --> IN_PROGRESS : artisan
  BOOKED --> IN_PROGRESS : artisan
  IN_PROGRESS --> FIXED : artisan, with note
  BOOKED --> OPEN : artisan can't attend, with reason
  ON_THE_WAY --> OPEN : artisan can't attend, with reason
  FIXED --> CLOSED : student confirms and rates, or 5 days pass
  FIXED --> OPEN : student reopens, with comment
  OPEN --> CANCELLED : manager, with reason
  CLOSED --> [*]
  CANCELLED --> [*]
```
`Ticket.transition(to, actor, note)` is the only way to change status. It checks this table, writes the log row and publishes the event.

### 6.3 Report a fault (risky: must never lose a ticket)
```mermaid
sequenceDiagram
  actor S as Student
  participant W as Web app
  participant A as API (ticket)
  participant D as Database
  participant T as triage (after commit)
  participant C as Claude
  S->>W: Fill in form, pick photo
  W->>W: Resize photo to 1600 px
  W->>A: POST /api/files (photo)
  A-->>W: fileId
  W->>A: POST /api/tickets
  A->>D: Save ticket OPEN + log + photo links (one transaction)
  A-->>W: 201 HMD-0042
  A--)T: TicketReported (after commit)
  T->>C: classify(text + photo)
  alt Claude answers with a valid category
    C-->>T: category, priority, reason, tip, tools
  else error, refusal, or no key
    T->>T: keyword classifier
  end
  T->>D: Save triage (source = AI or KEYWORDS)
  T--)W: SSE ticket-changed (student and managers)
```

### 6.4 Book an artisan (risky: double booking)
```mermaid
sequenceDiagram
  actor M as Manager
  participant A as API (booking)
  participant D as Database
  M->>A: POST /booking {artisan, date, 10:00}
  A->>A: Triage confirmed? Artisan active and skilled in category?
  A->>D: Mark old booking not current, then insert booking 10:00 to 12:00
  alt no overlap
    D-->>A: ok
    A->>D: ticket OPEN to BOOKED, log
    A-->>M: 201 + WhatsApp links for student and artisan
  else exclusion constraint violated
    D-->>A: 23P01
    A-->>M: 409 slot taken, with the artisan's free windows
  end
```

## 7. Scaling, failures, risks, cost
| Topic | Plan |
|---|---|
| What breaks first | Photo disk (~7 GB a year) → keep the 12-month delete job and a disk alert at 80%. Next, open SSE streams past a few thousand → still fine on virtual threads. Then move to a second instance with Postgres `LISTEN/NOTIFY` for events. |
| Claude down or no key | Keyword classifier answers; the ticket shows "sorted by keywords"; the manager confirms as usual. |
| Email down | In-app notifications and WhatsApp links still work; email failures are logged only. |
| Database down | API health turns DOWN; nginx shows an error; nothing is half-saved (transactions). |
| Security risks | IDOR on tickets and photos → every read checks reporter, hostel scope or booking. A student reporting for another room → room is taken from the profile, not the form. Spam reports → 10 reports per student per day. Fake student accounts → see question Q1. Prompt injection through the description → AI output is checked against allowed categories and priorities, and only suggests. |
| Privacy | Photo notice in the form ("don't include people"); photos deleted after 12 months; contact phone shown only to the booked artisan for that job. |
| Backups | Nightly `pg_dump` plus the uploads volume, encrypted and copied off the server, kept 30 days; a restore is tested once before launch. |
| Cost a month | VPS 2 vCPU / 4 GB: about GHS 150–250. Claude Opus 5.5: about GHS 180 at 10 halls, about GHS 40 in the 2-hall pilot. Domain and email: about GHS 30. **Total about GHS 250–460.** Switching the AI to Haiku 5.5 brings it to about GHS 200–280. |

## Requirement → module
| Requirement | Module |
|---|---|
| FR1 | people (+ template auth) |
| FR2, FR5, FR6, FR15, FR17, FR18 | ticket |
| FR3, FR4, FR8 | triage |
| FR7 | ticket (queue query) + campus (SLA) |
| FR9, FR10, FR11, FR12 | booking |
| FR13, FR14, NFR2 | alerts |
| FR16, R6 | campus + people (manage), insights (figures) |
| FR19 | campus |
| NFR3 | ticket + triage (after-commit events) |
| NFR4, NFR5 | all (template security, status log, audit) |
| NFR7 | triage + booking (booking requires confirmed triage) |
| NFR8 | people (notice), ticket (photo retention job) |

## Decisions
| Choice | Reason | Not chosen |
|---|---|---|
| Postgres with a GiST exclusion constraint for bookings | The database itself rules out double booking, even under races | Checking in code only (races); a document database (the students' choice, but no constraints) |
| Server-sent events for live updates | Meets the 5 s target; one-way is all we need; the students already proved it | Polling every 5 s (wasteful); WebSockets (two-way isn't needed) |
| AI runs after the ticket is committed, from an event | A report can never be lost or slowed by the AI (R1, NFR3) | Calling the AI inside the request |
| Photos resized in the browser | 5–10× less data on student phones and disk | Storing originals |
| Template's `AiService` gets image input | The students' AI reads photos; other systems will need it too | Text-only triage |
| WhatsApp via `wa.me` links | Free, no API approval, matches the students' scope | WhatsApp Business API, SMS gateway |
| Drop the student index number | Not needed for maintenance (Act 843: minimum data) | Keeping it |

## Build order
1. **Shared:** copy the template, rename, set the visual identity tokens, add the `AiService` image input, and write migration V2 (all new tables and constraints, seed categories, SLA, demo hostels).
2. **In parallel:** `campus`, `people`.
3. **Then:** `ticket`.
4. **Then in parallel:** `triage`, `booking`, `alerts`.
5. **Last:** `insights`, then quality checks and handover.
