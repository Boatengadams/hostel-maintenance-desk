# Hostel Maintenance Desk (Group 14)

Follow `../../CLAUDE.md` (projects_system rules) for everything. This file only records what is specific to this system.

- **Quality level: Full** (client system with real users and personal data: names, phones, rooms, photos). All five bg-quality-gates checks; results in `docs/05-test-report.md`.
- Design direction: BAGS's own reference (white + green), see `docs/design-context.md`.
- Requirements and decisions: `docs/requirements.md` (D1 sign-up by KNUST email, D2 manager hostel scope).
- Demo data: `FLYWAY_LOCATIONS` with `classpath:db/demo` and `scripts/demo-seed.py`. Never in production.
