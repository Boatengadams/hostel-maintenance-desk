# ticket
Responsible for: a fault report's whole life: number, status machine, status log, photos, student confirm/rate/reopen, manager cancel, auto-close, photo retention.
Not responsible for: classification (triage), scheduling (booking), sending messages (alerts).
Objects:
- Ticket {number seq → "HMD-0042", reporter, room (from the reporter's profile at report time), description 10–1000 chars, spot ≤ 120, preferredWindows 1–5 future 2h windows, status, categoryId?, priority?, triageConfirmed, dueAt?, rating 1–5?, closedAt?}
  Rule: status changes only through transition(to, actor, note), which enforces the state table in 03-system-design §6.2, writes TicketStatusLog and publishes TicketStatusChanged.
- TicketStatusLog {from, to, actor, note, at}; append-only (trigger)
- TicketPhoto {ticket, file, position}; max 3; files must belong to the reporter
Public interface: TicketService.report(cmd), get(id, viewer), mine(page), queue(managerId, filters), transition(id, to, actor, note), applyTriage(id, categoryId, priority, confirmedBy), confirm(id, rating), reopen(id, comment), cancel(id, reason); events TicketReported, TicketStatusChanged
Uses: campus (rooms, SLA), people (resident profile, manager scope), template file (photo ownership)
Files owned: backend .../ticket/**, frontend src/pages/report/**, src/pages/tickets/**, src/pages/manage/queue/**
Requirements covered: FR2, FR5, FR6, FR7, FR15, FR17, FR18, R1, R5, R7, NFR3, NFR5, NFR8 (photo deletion)
Done when: every allowed and forbidden transition tested; IDOR tests (other student, other hostel's manager, unbooked artisan get 404); report saved when listeners throw; 10/day report limit; auto-close and photo-retention jobs tested with a fixed clock
