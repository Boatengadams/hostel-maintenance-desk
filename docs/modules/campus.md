# campus
Responsible for: the places and the trade list the rest of the system refers to (hostels, rooms, fault categories with keywords, overdue time per priority).
Not responsible for: who lives where (people), tickets.
Objects:
- Hostel {name unique, area}
- Room {hostel, block, roomNo, capacity}; (hostel, block, roomNo) unique
- Category {name unique, keywords[]}; can't be deleted while tickets or artisans use it (deactivate instead)
- PrioritySla {priority LOW|MEDIUM|HIGH|EMERGENCY, hours > 0}
Public interface: CampusService.findRoom(id), roomsOf(hostelId), activeCategories(), slaHours(priority); REST GET /api/hostels, /api/hostels/{id}/rooms; admin CRUD /api/admin/hostels, /rooms, /categories, /sla (catalog:manage)
Uses: nothing
Files owned: backend .../campus/**, frontend src/pages/admin/catalog/**
Requirements covered: FR16 (hostels), FR19, NFR6, R4, R10
Done when: CRUD tests incl. unique and in-use conflicts; SLA change affects due_at of newly confirmed tickets only
