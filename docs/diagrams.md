# Analysis diagrams: Hostel Maintenance Desk

They're redrawn from the students' figures (pp.10–12) with our additions. Names match [requirements.md](requirements.md) and [03-system-design.md](03-system-design.md).

## Context diagram: what is outside the system?
Five outside parties. Only the AI service and email are other systems; WhatsApp is opened by the user's own phone.
```mermaid
flowchart LR
  ST[Student] -->|fault report, photo, free times, rating| S((0. Hostel Maintenance Desk))
  S -->|ticket number, visit time, status updates| ST
  MG[Hostel manager] -->|triage decision, booking, artisans, hostels| S
  S -->|priority queue, overdue flags, summary figures| MG
  AR[Artisan] -->|job status, fix note, can't-attend reason| S
  S -->|day sheet, job details| AR
  S -->|description and photo| AI[AI service]
  AI -->|category, priority, tip, tools| S
  S -->|email copies| EM[Email provider]
```

## Data flow diagram, level 1: where does data go?
```mermaid
flowchart LR
  ST[Student] -->|fault report| P1((1. Record report))
  P1 -->|ticket| D1[(D1 Tickets and log)]
  P1 -->|ticket number| ST
  D1 -->|new ticket text and photo| P2((2. Triage))
  P2 -->|description and photo| AI[AI service]
  AI -->|suggestion| P2
  D3[(D3 Categories and keywords)] -->|keywords| P2
  P2 -->|suggestion| D4[(D4 Triage)]
  D4 -->|suggestion| P3((3. Review and book))
  D1 -->|open tickets| P3
  D5[(D5 Artisans and bookings)] -->|free windows, workload| P3
  MG[Hostel manager] -->|confirmed triage, artisan, time| P3
  P3 -->|booking| D5
  P3 -->|status BOOKED| D1
  P3 -->|queue| MG
  D5 -->|day sheet| P4((4. Do the job))
  AR[Artisan] -->|job status, note| P4
  P4 -->|day sheet| AR
  P4 -->|status change| D1
  D1 -->|status changes| P5((5. Notify))
  P5 -->|notice, visit time| ST
  P5 -->|new job| AR
  P5 -->|email copy| EM[Email provider]
  ST -->|rating or reopen| P6((6. Close ticket))
  P6 -->|CLOSED or OPEN| D1
  D1 -->|history| P7((7. Summarise))
  D4 -->|agreement| P7
  P7 -->|figures| MG
```
Check: every arrow in the context diagram appears here. The context diagram's "artisans, hostels" from the manager goes to D3/D5 through the admin screens (process 3 in the template's admin module, left out to keep this readable).

## Use cases: who can do what?
```mermaid
flowchart LR
  ST[Student] --- U1([Register room])
  ST --- U2([Report fault])
  ST --- U3([Track my tickets])
  ST --- U4([Confirm and rate fix])
  U5([Reopen ticket]) -. extend .-> U4
  U2 -. include .-> U6([Classify fault])
  U6 --- AI[AI service]
  MG[Hostel manager] --- U7([Review AI suggestion])
  MG --- U8([Book artisan])
  MG --- U9([Cancel ticket])
  MG --- U10([View summary figures])
  MG --- U11([Manage artisans])
  U8 -. include .-> U12([Notify student and artisan])
  AR[Artisan] --- U13([View day sheet])
  AR --- U14([Update job status])
  U15([Can't attend]) -. extend .-> U14
  U14 -. include .-> U12
  AD[Administrator] --- U16([Manage hostels, rooms, categories, overdue times])
```

### Main use case: Report fault
- **Person:** Student with a registered room.
- **Starts when:** the student opens "Report a fault".
- **Steps:**
  1. The student describes the fault and the spot in the room.
  2. They optionally add up to 3 photos, which the browser resizes, and see the photo notice.
  3. They pick 1–5 times they are free.
  4. The system saves the ticket and shows its number, e.g. HMD-0042.
  5. The AI suggestion appears within seconds, along with a safety tip.
- **Other paths:** AI unavailable → the keyword suggestion appears, labelled "sorted by keywords". The photo is the wrong type or too large → the student is told and can submit without it.
- **Ends when:** the ticket is OPEN and appears in the manager's queue.

### Main use case: Book artisan
- **Person:** Hostel manager.
- **Starts when:** the manager opens an OPEN ticket from their hostel.
- **Steps:**
  1. The manager confirms or corrects the category and priority.
  2. The system ranks artisans by trade, then by workload, and shows each one's free windows, marking those that match the student's times.
  3. The manager picks an artisan and a 2-hour window.
  4. The system books the visit, sets the ticket to BOOKED, notifies the student and the artisan, and offers two WhatsApp messages.
- **Other paths:** the slot was taken at that moment → 409, and the free windows are shown again. No skilled artisan is active → the manager is told to add one.
- **Ends when:** the ticket is BOOKED and the visit appears on the artisan's day sheet.
