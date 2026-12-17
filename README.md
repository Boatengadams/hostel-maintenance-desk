# BAGSGRAPHICS system starter

The starting point for every system in `projects_system`. Copy it, rename it, then build the group's own modules on top.

It already does:

| Area | What you get |
|---|---|
| Sign-in | Email + password, 15-minute access tokens kept in memory, refresh tokens in an httpOnly `SameSite=Strict` cookie that **rotate on every use** (a reused token ends the whole session), sign-out, forgot/reset password by email, change password |
| Access control | Users, roles and permissions; every endpoint checks permissions **on the server** (`@PreAuthorize`); the UI hides what a user can't use |
| Audit | Append-only audit log (a database trigger blocks edits and deletes), searchable by action and person |
| Notifications | In-app notifications with unread count, optional email copy (console in dev, SMTP in production, Mailpit to catch test mail) |
| Files | Uploads with size limit, file type detected from the bytes (not the name), allow-list, cleaned names, server-made storage keys, owner-only access, always downloaded as attachments |
| AI | One `AiService` (Claude via the official Java SDK, with server-side refusal fallbacks) plus a rule-based fallback that works with no key and no internet; every call logged; AI only suggests |
| Safety | Rate limit on sign-in endpoints, security headers + CSP, problem-JSON errors that never leak internals, no secrets in git |
| UI | React + Tailwind kit built only from tokens: button, field, input, select, checkbox, table, dialog, toast, badge, card, empty/error/loading states, pagination; app shell with role-aware menu; works at 360 px |

Stack: Java 25 · Spring Boot 4.2 · PostgreSQL 18 · Flyway · React 19 · Vite 8 · TypeScript · Tailwind 4 · TanStack Query · Docker.

## Run it

You need Docker. Then:

```bash
cp .env.example .env        # then edit the values marked change-me
docker compose up -d --build
```

Open http://localhost:8088 and sign in with `BOOTSTRAP_ADMIN_EMAIL` / `BOOTSTRAP_ADMIN_PASSWORD`.
Test emails: http://localhost:8025 (Mailpit, `COMPOSE_PROFILES=dev`). API docs: http://localhost:8088/api/docs.

Stop it with `docker compose down` (add `-v` to also delete the database).

## Develop without Docker for the app

```bash
cd backend && ./mvnw spring-boot:test-run     # API on :8080 with a throwaway Postgres container
cd frontend && pnpm install && pnpm dev       # web on :5173, /api proxied to :8080
```

For `spring-boot:test-run`, set at least `JWT_SECRET`, `BOOTSTRAP_ADMIN_EMAIL` and `BOOTSTRAP_ADMIN_PASSWORD` in your shell.

## Checks (all must pass, CI runs them)

```bash
cd backend && ./mvnw verify                                   # tests + 70% coverage on every *Service
cd frontend && pnpm lint && pnpm typecheck && pnpm test && pnpm build
cd frontend && pnpm e2e                                       # needs the stack running
```

## Start a new system from this template

1. Copy: `cp -r systems/_template systems/gNN-short-name && cd systems/gNN-short-name && rm -rf .git backend/target frontend/node_modules frontend/dist && git init -b main`
2. Rename the Java package `com.bagsgraphics.template` → `com.bagsgraphics.<shortname>` (folders under `backend/src/*/java/` and every `package`/`import` line), and in `backend/pom.xml` set `artifactId`, `name` and `description`.
3. Rename the app: `frontend/package.json` `name`, `frontend/index.html` `<title>`, `appName` in `frontend/src/layout/nav.ts`, `COMPOSE_PROJECT_NAME` in `.env.example`, `spring.application.name`.
4. Give it its own look: change only the tokens in `frontend/src/styles/app.css` (CLAUDE.md §9).
5. Add the system's permissions to `backend/.../user/Permissions.java` **and** grant them to ADMIN in a new migration `V2__<name>.sql`.
6. Build each module as its own package (`entity`, `repository`, `service`, `controller`, DTO records) and its own `frontend/src/pages/<module>/` screens; add menu items in `nav.ts`.
7. Use `AiService` for any AI feature; never let AI take a final action.

## Folder map

```
backend/
  src/main/java/com/bagsgraphics/template/
    common/        settings, base entity, errors, paging, current user
    auth/          login, tokens, refresh rotation, password reset, rate limit, security config
    user/          users, roles, permissions, first-admin bootstrap
    audit/         append-only audit log
    notification/  in-app notifications + email
    file/          uploads and storage
    ai/            AiService, Claude client, rule fallback, AI log
  src/main/resources/db/migration/   Flyway SQL (never edit a released migration; add a new one)
frontend/
  src/ui/          design-token UI kit (the only place for base components)
  src/lib/         API client, form helpers
  src/auth/        session state and route guards
  src/layout/      app shell, menu
  src/pages/       screens
  e2e/             Playwright journeys
docker-compose.yml  .env.example  .github/workflows/ci.yml
```

## Notes for production

- Put HTTPS in front (Caddy, Traefik or the host's proxy) and keep `COOKIE_SECURE=true`.
- Use real SMTP settings and turn off the `dev` profile.
- Back up the `db-data` and `uploads` volumes.
- Permission changes reach signed-in users within 15 minutes (the access-token lifetime). Disabling a user ends their sessions immediately.
- The rate limiter is in memory; if you run more than one API instance, move it to Postgres or Redis.

Built by BAGSGRAPHICS TECHNOLOGIES.
