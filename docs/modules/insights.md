# insights
Responsible for: the summary figures managers use for planning (R6). Read-only.
Not responsible for: changing any data.
Objects: InsightsReport {openByPriority, ticketsByCategory, avgHoursToBook, avgHoursToFix, overdueNow, repeatRooms (3+ in 90 days), aiAgreementRate, avgRating} for a date range and hostel scope
Public interface: GET /api/manage/insights?from&to&hostelId (insights:read; managers limited to their hostels)
Uses: read-only SQL over ticket, triage and booking tables (a documented exception to encapsulation: reporting queries only)
Files owned: backend .../insights/**, frontend src/pages/manage/insights/**
Requirements covered: FR16 (figures), R6
Done when: each figure tested against seeded data with known answers; scope test (manager can't read another hostel's figures)
