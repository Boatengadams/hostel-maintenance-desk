# booking
Responsible for: getting the right artisan to the right room at a time with no clash, and the artisan's side of the job.
Not responsible for: ticket status rules (asks ticket), notifications (alerts listens).
Objects:
- Booking {ticket, artisan, bookedBy, visit tstzrange of 2 h, current}
  Rules: no overlap per artisan (DB exclusion constraint); one current booking per ticket; rescheduling makes the old one not current; artisan must be active and skilled in the ticket's final category.
- ArtisanSuggestion {artisan, skilled, bookingsNext7Days, freeWindows(date)} ranked skilled first, then fewest bookings
Public interface: BookingService.suggest(ticketId, date), book(ticketId, artisanId, start, manager) → WhatsApp links, daySheet(artisanId, date), updateJob(bookingId, artisan, status, note); REST per 03-system-design §4
Uses: ticket (TicketService.transition / get), people (artisans), campus (rooms for day sheet)
Files owned: backend .../booking/**, frontend src/pages/manage/booking/**, src/pages/jobs/**
Requirements covered: FR9, FR10, FR11, FR12, R3, R8
Done when: concurrent double-booking test (two threads, one wins, other gets 409); reschedule test; only the booked artisan can update; can't-attend returns the ticket to OPEN; the day sheet shows the student phone only for that artisan's jobs
