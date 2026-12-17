# alerts
Responsible for: telling the right people that something changed: in-app notifications, optional email, WhatsApp message text, and live SSE pushes to open screens.
Not responsible for: deciding what changed (ticket and booking publish events).
Objects:
- LiveHub: per-user SseEmitter registry; pushes {type: ticket-changed, ticketId, status}; 25 s heartbeat; only to users allowed to see that ticket
- WhatsAppLink: builds https://wa.me/<E.164 digits>?text=<url-encoded message>
Public interface: listens to TicketReported, TicketStatusChanged, BookingMade (after commit); GET /api/live; AlertService.whatsAppLinks(booking)
Uses: template notification (NotificationService.notify), people (phones), ticket (viewers of a ticket)
Files owned: backend .../alerts/**, frontend src/lib/live.ts (EventSource + query invalidation)
Requirements covered: FR13, FR14, NFR2
Done when: each event notifies the right users (table-driven test); SSE test receives an event in under 5 s; a user never receives another hostel's events; WhatsApp text escaped and under 1,000 chars
