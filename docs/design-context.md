# Design context: Hostel Maintenance Desk

BAGSGRAPHICS TECHNOLOGIES · 17 December 2026 · method: bg-design-context

## 1. Business and customers
- **What it is:** a web app that follows a hostel fault from the student's report to the student's confirmation that it's fixed (Group 14 brief, p.1).
- **Users and their one main task:**
  - **Students** (KNUST residents): report a fault in under 2 minutes, then know who is coming and when.
  - **Hostel managers:** clear the queue: confirm the suggestion and book an artisan in under 1 minute.
  - **Artisans:** see today's jobs and tap to update them.
- **Devices and network:**
  - Students use Android phones on mobile data, often in poor signal inside block buildings.
  - Managers use a laptop or desktop in the hall office.
  - Artisans use basic Android phones, often outdoors in sunlight.
- **What makes it different:** it replaces word of mouth and WhatsApp with a record. The AI sorts each report, but a person always decides.
- **The one action:** a student → "Report a fault"; a manager → "Book"; an artisan → the next job's status button.

## 2. References (BAGS asked us to suggest; awaiting approval)
| Reference | What to learn | What not to take | Seen? |
|---|---|---|---|
| GOV.UK Design System, question pages | One question per screen, plain words, big tap targets, errors at the field. Ideal for the 2-minute report form | Their crown, typeface and blue/black look | Seen (screenshot, 17 Dec) |
| Linear (issue tracker) | Dense, calm queue lists; priority shown by a small mark, not a colourful card; quick keyboard actions for the manager | Dark-mode-first look and marketing gradients | Hero seen only; the product list isn't visible on its homepage |
| Ride-hailing trip tracking (Bolt, Uber), as students use daily in Kumasi | "Who is coming, and when" as one clear status line plus a stepped progress bar; the student's ticket page | Maps, brand colours, car imagery | Not viewed in this session (from the apps as commonly used); BAGS to confirm |

## 3. Competitors
| Competitor | What they all do | Where we look different |
|---|---|---|
| WhatsApp groups and the porter's book (what halls use today) | Fast, familiar, free; no record, no status | Keep the speed and the WhatsApp hand-off (FR14); add the record and the status |
| MaintainX (CMMS) | Work orders, work requests, "AI-powered maintenance", built for factories and facility teams | Ours is phone-first for students, with no training needed; three roles, not a full asset system |
| UpKeep (CMMS) | AI-powered maintenance platform, same space as MaintainX | Same as above |

MaintainX and UpKeep were read only as text: their feature lists and navigation. The pages wouldn't render visually here (cookie wall and a hidden browser pane), so we make no claims about their visual design.

## 4. Real material
- **Name:** "Hostel Maintenance Desk" (BAGS kept it). We make a simple wordmark; there's no logo from the students.
- **Text:** from the students' brief: demo report "sparks from the socket beside my bed", ticket number format HMD-0042, statuses, the six-step flow.
- **Photos:** none. Faults are shown with the students' own photos inside the app, so the interface needs no stock images.
- **Hall names:** the demo data uses invented halls (Asante Hall, Volta Hostel). **Still owed:** real hall names and room lists for a pilot, from the hall office.

## 5. Motion
**Small.** Forms, queues and a dashboard on weak networks:
- Status changes fade in.
- The progress bar steps forward.
- Nothing else moves.
- Reduced-motion settings are respected.

## 6. People and place
- Ghana-first, on phones and mobile data: one font family at most, and no images in the interface.
- Phone numbers are stored and shown as +233, displayed as 024 123 4567.
- WhatsApp is the main hand-off between people (it's what users already trust).
- No Adinkra or kente patterns (Act 690 permission rule). Any pattern must be original.
- Students: plain words, clear times ("Thu 18 Dec, 10:00–12:00"), and a visible sign-out for shared phones.

## 7. Directions
Three directions are in [design-directions.html](design-directions.html). **BAGS picks one (parts may be mixed).**
