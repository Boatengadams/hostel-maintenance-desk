# triage
Responsible for: suggesting a category, priority, safety tip and tools for each new ticket, and recording the manager's confirmation or correction.
Not responsible for: saving tickets, booking.
Objects:
- Triage {ticket, source AI|KEYWORDS, suggestedCategory, suggestedPriority, confidence 0–1, reason ≤ 300, safetyTip ≤ 300, tools ≤ 300, finalCategory?, finalPriority?, confirmedBy?, confirmedAt?}
  Rule: AI output must name an active category and a valid priority, otherwise keywords decide. Confirmation is required before booking (R2).
Public interface: listens to TicketReported (after commit, async); TriageService.confirm(ticketId, categoryId, priority, manager) → calls TicketService.applyTriage; agreementRate(from, to) for insights
Uses: template ai (AiService with image input; structured JSON answer, validated), campus (categories + keywords), ticket (events, applyTriage)
Files owned: backend .../triage/**, frontend triage panel in src/pages/manage/ticket/**
Requirements covered: FR3, FR4, FR8, R2, NFR7
Done when: tests for a valid AI answer, an unknown category, malformed JSON, a refusal, a thrown error and no key (all → keywords); demo case "sparks from the socket" → Electrical/Emergency by keywords; a correction is stored and counted in the agreement rate
