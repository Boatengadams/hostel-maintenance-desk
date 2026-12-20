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

## 2. References
**Restyle (BAGS, 19 Dec 2026): navy + white + coral, replacing the green.** BAGS supplied four new references (all seen as screenshots):
| Reference | What we take | What we don't take |
|---|---|---|
| A navy-and-white mobile app kit with a curved wave header on every screen (a mentoring app's screens) | Deep navy top band whose bottom edge sweeps into the white body; brand mark in the navy band; full-width dark pill buttons | Its screens, logo, illustrations and text |
| A chat app concept (navy + white + coral) | Navy band with a large rounded inner corner where the white content panel starts; a segmented pill control on a navy track; one coral accent for the main action; soft lavender-white canvas | Its chat layouts, avatars and illustrations |
| A "liquid glass" UI kit showcase | Glossy pill controls: a bright top edge, a soft inner glow and a tinted shadow under the main buttons and tab bar | The rainbow refraction colours (one accent only) |
| A property site concept with floating glass panels over a photo | Frosted glass cards floating over a rich background, round icon rail | Its photo, layout and property content |

Earlier lead reference (white + green hotel UI kit, 17 Dec), kept for structure only: pill buttons, pill filter tabs, bottom tab bar, success dialog, star rating.

**Lead reference (chosen by BAGS, 17 Dec 2026):** a screenshot of a white-and-green hotel-booking mobile UI kit that BAGS supplied (seen). What we take: white screens with one confident green; soft rounded cards; pill buttons; pill filter tabs (Ongoing/Completed/Cancelled → Active/Fixed/Closed); a bottom tab bar on phones; full-width primary buttons; a success dialog after an action; a star-rating step; a profile list with a sign-out confirmation sheet. What we don't take: its layouts one-to-one, hotel imagery, payment and QR screens, card art, or any text. Our screens are built around faults, rooms and visits.

Supporting references (suggested by us):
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
- **Hall names (updated 19 Dec 2026):** the demo data now uses the six real KNUST traditional halls of residence: Queen Elizabeth II, Unity, Independence, Republic, University and Africa Halls (names from knust.edu.gh; all six mixed since 2018/19). **Still owed:** the real blocks and room numbers for a pilot, from each hall office (the demo blocks A–C, rooms 01–12, are placeholders), and which private hostels/GUSSS blocks to add.
- **People:** demo people keep invented names. Real staff or student names are personal data and need their consent (CLAUDE.md rule 3).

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
Three directions are in [design-directions.html](design-directions.html). **Decision (BAGS, 17 Dec 2026): build in the style of BAGS's own reference** (white + green, rounded, mobile-app feel), keeping one idea from B · Signal: red and amber marks for Emergency and High priority only.

~~Tokens: green accent `#0d7e43` (darkened from `#119a52` in the accessibility check so white text meets WCAG AA), white surfaces on a `#f4f7f5` canvas, ink `#0f1a14`, radius 16 px for cards and fully rounded buttons, system sans (no web font, for speed). Motion: small.~~ (replaced 19 Dec 2026)

**Current tokens (19 Dec 2026):** navy chrome `#151a3d` (white text 16.8:1), coral action `#c8364f` (white text 5.1:1; on pale coral `#fff0f2` 4.6:1), bright coral `#ff8a9c` only on navy (7.5:1), lavender-white canvas `#eef0f8`, ink `#141a33`. Status colours stay separate from coral (Emergency red `#b3261e` always with its word). **Dark mode** follows the phone setting: canvas `#0b0e22`, surfaces `#151a36`, coral `#ff7b8e` with dark text (7.7:1). Icons: Phosphor (BAGS approved the dependency), regular weight, filled when active. Motion stays small; the glass is a labelled web approximation of Apple's Liquid Glass.

**Update (19 Dec 2026, BAGS):**
- **Backgrounds are cloud blue**, not white: page `#e1edf9`, cards `#f1f7fd`, tracks `#d6e6f5`. Coral deepened to `#b82e48` and green to `#0a6c39` so text still passes AA on every cloud-blue background (checked: 4.7:1 or better).
- **Logo:** an HM monogram. H and M share their middle stem, and the H's crossbar lands at the M's centre point, so one line runs through both letters. White on a glossy coral tile (and bare in white on the navy badge). Used in the app, the sign-in screens and the favicon.
- **Sign-in screens** follow BAGS's floating-glass reference (a rounded frame over a blurred copy of the scene, glass pills and cards floating on it, a round badge on the frame's edge). The scene is an original drawing of a hostel block at dusk whose windows switch on one by one, one flickering before it steadies. No stock photo: nothing to download, and it stays small on mobile data. A real photo of a KNUST hall can replace it once the client supplies one.
- **Pointer motion is a lift**, not a light: buttons and links rise and grow slightly on hover; cards rise and tip toward the pointer; the scene drifts against the pointer for depth.
- **Sign-in photo (19 Dec 2026, BAGS):** the KNUST main entrance (the eagle on the KNUST pillar), supplied by BAGS, replaces the drawn scene. Two web sizes (86 KB, 37 KB). **Rights not yet confirmed:** before the repo goes public or the system is delivered, confirm permission to use this photo (or replace it with one BAGS takes), and confirm KNUST is happy for its name and entrance to appear.
- **Hall colours (19 Dec 2026, BAGS):** students see the app in their own hall's colours; staff keep navy + coral. Colours are data (Hostels & trades → hall colours; admins edit, with a live preview). The app derives readable shades itself (`lib/hallTheme.ts`, unit-tested on awkward picks): chrome is the hall's darker colour (white text 7:1+), highlights its lighter colour (4.5:1+ on the chrome), buttons a colour that reads as text on the page. Seeded: University Hall yellow + black (BAGS), Unity Hall wine and Queen Elizabeth II Hall blue (public write-ups, **to confirm**). Africa, Republic and Independence Halls: **colours owed**, they use the house theme until set.
- **Student cards are glass:** frosted cards over a soft wash of the hall's colours (at least 72% card colour, so text contrast holds); solid in reduced-transparency and more-contrast modes.
- **No white or cream anywhere (19 Dec 2026, BAGS):** cards and fields `#e8f1fb`, page `#e1edf9`, and every soft tint behind notes and badges is a cloud-blue shade (accent `#e6e9f8`, danger `#ebe6f3`, success `#dbecf1`, warning `#e4e9f2`, info `#dae8f8`; text on each 4.9:1 or better). Hall tints mix with cloud blue, not white, and the hall-colour wash behind student pages is only a faint hint over cloud blue. Each note still says what it is through its text colour, icon and words.
- **One look for every portal, light only (20 Dec 2026, BAGS):** dark mode removed; everyone gets the cloud-blue look, glass cards and soft wash. A manager of exactly one hall sees that hall's colours (new `GET /api/manage/my-hostels`); artisans, admins and managers of several halls keep navy + coral. Demo: `scripts/demo-hall-students.py` adds one student per hall to see each hall's colours.

