# Requirements: Hostel Maintenance Desk (Group 14)

Source: `Group 14 Hostel Maintenance Desk.pdf` (CSM 291 early presentation brief, December 2026). Page numbers below refer to that file.
Prepared by BAGSGRAPHICS TECHNOLOGIES. Status: **approved by BAGS on 17 December 2026**, with the decisions in §9. Items marked **[BG]** are ours, not the students'. They fill gaps in the design and need approval.

## 1. Problem (p.1–2)
Hostel faults are reported by word of mouth or WhatsApp to a porter, and nobody keeps a record. Four results:
1. Reports get lost.
2. Students aren't told when an artisan will come.
3. Artisans arrive at the wrong room or time, or without the right parts.
4. Managers have no data on repeat faults, failing rooms or repair times.

## 2. Goals and measures (Table 1, p.2–3)
| Goal | Measure |
|---|---|
| One place for every student to report a fault | Report submitted, with a ticket number, in under 2 minutes |
| Sort reports by trade and urgency with AI | Every new ticket gets a suggested category and priority |
| Book the right artisan quickly | Review and booking take under 1 minute |
| Tell students and artisans when and where | Both are notified on every booking and status change |
| Clear daily job list for artisans | Day sheet shows time, hall, block, room, spot and tools needed |
| Full history of every ticket | Every status change is logged with time and person |

## 3. Actors (Table 8, p.8; Figure 1, p.10)
| Actor | Does |
|---|---|
| Student (resident) | Registers their room, reports faults with a photo, tracks tickets, confirms the fix and rates it, or reopens the ticket |
| Hostel manager | Works a priority queue, checks the AI suggestion, books an artisan for a day and a 2-hour window, sees summary figures, manages artisans and hostels |
| Artisan | Sees a day sheet, updates each job (on the way, started, fixed, can't attend) |
| AI service (external) | Suggests category, priority, safety tip and tools |
| **[BG]** Administrator | Manages hostels, managers, categories and system settings across all hostels (built into the template) |

## 4. Functional requirements (Table 6, p.6–7)
| ID | Who | The system must | Source | Notes |
|---|---|---|---|---|
| FR1 | Student | Let a student sign up with an `@st.knust.edu.gh` email, verified by an emailed link, then register a profile with name, phone, hostel, block and room | p.6 | **[BG]** Decision D1 |
| FR2 | Student | Accept a fault report: description, exact spot, optional photo (up to 3), and up to 5 preferred visit windows | p.6; class `Ticket.timeWindows[1..5]`, `Photo` p.13 | |
| FR3 | System | Classify each new ticket with AI: category, priority, confidence, short reason, safety tip, tools needed | p.6, §8.2 p.8 | Reads text and photo |
| FR4 | System | Fall back to a keyword classifier when the AI is unavailable | p.6 | Keywords are stored per category (`Category.keywords`, p.13) |
| FR5 | System | Give each ticket a readable number (HMD-0042) and log every status change with time and person | p.6 | |
| FR6 | Student | View own tickets: status, artisan, visit date, time window and location | p.6 | |
| FR7 | Manager | See all open tickets sorted by priority, then age, with overdue tickets flagged | p.6 | **[BG]** The design doesn't define "overdue". See R4 |
| FR8 | Manager | Confirm or change the AI's category and priority | p.6 | Each correction is recorded so AI accuracy can be measured (§8.2) |
| FR9 | Manager | Assign an artisan from suggestions ranked by matching trade, then lowest current workload | p.6 | |
| FR10 | Manager | Schedule a visit date and 2-hour window with no double booking for the artisan | p.6, §8.3 | |
| FR11 | Artisan | See assigned jobs by day: hall, block, room, spot, problem, photo, student contact, tools | p.7, Table 1 | |
| FR12 | Artisan | Update a job to on the way, started, fixed (with a note), or can't attend (with a reason) | p.7 | Can't attend sends the ticket back to the manager |
| FR13 | System | Notify the people affected, in the app, on every assignment, schedule change and status change | p.7 | |
| FR14 | System | Prepare a ready-to-send WhatsApp message for each assignment | p.7 | wa.me link with prefilled text, no WhatsApp API (out of scope, p.17) |
| FR15 | Student | Confirm the fix and rate it 1–5, or reopen the ticket with a comment if the fault remains | p.7 | Reopen sends the ticket back to the manager |
| FR16 | Manager | Manage artisans and hostels (with blocks and rooms), and view summary figures | p.7 | **[BG]** Figures defined in R6 |
| **[BG]** FR17 | System | Auto-close a fixed ticket if the student hasn't confirmed within 5 days | gap | The design has no path for a student who never confirms |
| **[BG]** FR18 | Manager | Cancel a ticket with a reason (duplicate, not a fault, out of hall's responsibility) | gap | The design has no way to reject a report |
| **[BG]** FR19 | Admin | Manage fault categories, their keywords and the overdue time per priority | NFR6 | NFR6 says these are data, not code |

## 5. Quality requirements (Table 7, p.7)
| ID | Category | Requirement | How we check |
|---|---|---|---|
| NFR1 | Usability | Reporting takes under 2 minutes on a phone; every screen works at 360 px wide | Playwright at 360 px; timed run of the report journey |
| NFR2 | Performance | Updates reach every open screen within 5 seconds | Server-sent events; e2e test measures the delay |
| NFR3 | Reliability | No ticket is lost if AI fails: the ticket is saved before AI is called | Test with AI throwing an error |
| NFR4 | Security | User text is never rendered as HTML; the server checks every request | React escaping; permission tests on every endpoint |
| NFR5 | Accountability | Every change records who and when | Status log + audit log |
| NFR6 | Maintainability | Hostels, categories and artisans are data, not code | Admin screens; no hard-coded lists |
| NFR7 | Ethics | AI suggestions are labelled as AI and always confirmed by a person | UI label; a ticket can't be booked until the manager confirms category and priority |
| **[BG]** NFR8 | Privacy | Meets Ghana's Data Protection Act 2012 (Act 843): notice at sign-up, data used only for maintenance, photos deleted 12 months after the ticket closes, users told that photos go to an AI service | p.4 feasibility (legal) |
| **[BG]** NFR9 | Availability | Works when the AI or email is down; target 99% monthly uptime for the API | Health checks; fallback tests |

## 6. Business rules
| ID | Rule | Source |
|---|---|---|
| R1 | A ticket is saved first, then classified. A classification failure never blocks the report | §8.2 |
| R2 | The AI only suggests. A manager must confirm category and priority before booking | §8.2, NFR7 |
| R3 | An artisan can't have two visits whose time windows overlap. Windows are 2 hours | §8.3 |
| R4 **[BG]** | Overdue if not booked or fixed within: Emergency 4 h, High 24 h, Medium 72 h, Low 7 days (editable by admin) | gap |
| R5 | A ticket returns to the manager's queue when the artisan can't attend or the student reopens it | §8.3 |
| R6 **[BG]** | Summary figures: open tickets by priority, tickets per category, average time to book and to fix, repeat-fault rooms (3+ in 90 days), AI agreement rate (suggestion = manager's final choice), average rating | FR16, §8.2 |
| R7 | Only the student who reported a ticket can confirm, rate or reopen it | FR15 |
| R8 | Only the assigned artisan can update a booked job | FR12 |
| R9 **[BG]** | A manager sees and acts only on tickets from the hostels assigned to them; an admin sees all | class `Staff manages 0..1 Hostel`, p.13 |
| R10 | Priority levels: Low, Medium, High, Emergency | §8.2 |

## 7. Data (class diagram, p.13)
Hostel, Room (block, room no., capacity), User → Student, Staff, Artisan, Category (name, keywords), Ticket (number, description, spot, time windows, status, priority, created/closed, rating), Photo, StatusLogEntry, AIClassification (suggested priority, confidence, reason, safety tip, tools, source), Booking (visit date, window, assigned at, is current), Notification.

**[BG]** We drop the student's KNUST index number (`Student.indexNo`). Maintenance doesn't need it, and Act 843 asks for the least personal data.

## 8. Out of scope (Table 9, p.17)
Payments to artisans · spare-parts stock and costs · SMS gateway (WhatsApp links instead) · link to university student records · reports for Hall administration and Estates.
**[BG]** The students also list "real logins with one role per person" as out of scope. We include it, because the template provides it and the brief itself calls the lack of logins a privacy risk (p.4, p.19).

## 9. Decisions by BAGS (17 December 2026)
- **D1 Sign-up:** anyone with an `@st.knust.edu.gh` email may create a student account. The account works only after they click a link sent to that address (valid 24 hours). Manager, artisan and admin accounts are created by an admin.
- **D2 Manager scope:** a manager is linked to one or more hostels and sees and acts only on those (R9). An admin sees everything.
- **D3 Scope:** approved as written, including every [BG] addition.

## 10. Decisions by BAGS (19 December 2026): fault catalogue
Added after the build, on BAGS's request. Not in the group's design; recorded here so the client can see what changed.

| # | Decision | What it means |
|---|---|---|
| D3 | **Students pick faults from a list** instead of describing from scratch (search by everyday words, e.g. "no current", "choked") | `fault_types` catalogue (43 faults drafted by BAGSGRAPHICS, BAGS to approve). Each fault sets the trade and usual urgency |
| D4 | **AI role: check + search** | The AI reads the student's extra details and photos and can only **raise** the urgency (never lower it); it writes the safety tip and tools. When typed words match nothing, it suggests the closest listed faults (it cannot invent one). Fallback without a key: keywords |
| D5 | **"Something else"** stays | Free description (10+ characters), sorted by the AI or keywords as before |
| D6 | **Several faults in one report** | Sent together, saved as one ticket each (own trade, artisan, booking); the 10-a-day limit counts each fault |
| D7 | **Photos**: free-licence only (Unsplash, Pexels, Wikimedia Commons via Openverse), credited in `docs/photo-credits.md`; no photos from Google, Pinterest, Instagram or other social media (copyright). Faults without a good free photo show an icon tile until the hall uploads its own | Admins upload or replace photos in Hostels & trades → Faults |
| D8 | **Same-fault warning + "Me too"** | Open report of the same fault in the same hostel block in the last 7 days → the student can join it instead of filing a duplicate; joined students can follow it (without the reporter's name or phone) |
| D9 | **Common in your hall** | The picker lists the faults most reported in the student's hall in the last 60 days first |
| D10 | **Room history** | Managers and the booked artisan see earlier faults in the same room on the ticket page |
| D11 | **Step-by-step report** | Faults → details → photos (optional) → when you're in, with a progress bar |
| D12 | **Students' own photos stay; the fault list has no photos** (BAGS, 19 Dec 2026, replaces D7) | Students can take or attach up to 3 photos per fault in the report (optional step), as before; the AI may look at them. The fault list shows icon tiles only (no catalogue photos, no admin photo upload). "Me too" followers can't see the reporter's photos |
| D13 | **Original report form is back** (BAGS, 19 Dec 2026, replaces D3, D9 and D11 for students) | One screen: describe the fault, where, up to 3 photos, when you're in. "Add another fault" adds more to the same report (one ticket each, D6 kept). No fault list for students and no admin Faults tab; the catalogue data stays on the server (unused) so it can be switched back on. "Me too" (D8) now matches open reports in the student's block by trade and shared words as they type; only the other report's trade is shown. Room history (D10) kept |

