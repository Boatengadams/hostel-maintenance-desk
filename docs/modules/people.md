# people
Responsible for: the role-specific profiles of users (resident room and phone, artisan trades and status, manager-to-hostel scope).
Not responsible for: sign-in, passwords, roles (template auth/user), tickets.
Objects:
- Resident {user, room, phone E.164, noticeAcceptedAt}; one per user; room change allowed (old tickets keep their room)
- Artisan {user, phone, active, categories ≥ 1}
- HostelManager {user, hostel}; a manager may have several hostels
Sign-up (D1, hardened): POST /api/auth/signup takes only email + name and sends a 24 h link; POST /api/auth/verify-email {token, fullName, password} is where the mailbox owner sets name and password. Nothing typed before verification survives; admin-disabled accounts (users.disabled_by_admin) can never be re-enabled by a link.
Public interface: PeopleService.resident(userId), artisan(userId), activeArtisansFor(categoryId), managedHostelIds(userId), canManageHostel(userId, hostelId); REST POST/GET /api/residents/me; manager/admin CRUD /api/admin/artisans; admin /api/admin/managers
Uses: template user (UserService to create artisan/manager accounts), campus (rooms, categories)
Files owned: backend .../people/**, frontend src/pages/onboarding/**, src/pages/admin/people/**
Requirements covered: FR1, FR16 (artisans), R9, NFR8 (notice)
Done when: resident can't register twice; notice must be accepted; manager scope tests (sees only own hostels); inactive artisan never suggested
