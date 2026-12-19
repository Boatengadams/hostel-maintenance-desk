import { expect, test, type APIRequestContext, type Browser, type Page } from "@playwright/test";

/**
 * The whole fault journey across three people and three browsers, against the running system
 * (docker compose with the demo hostels). Admin credentials come from the environment.
 */
const ADMIN_EMAIL = process.env.E2E_ADMIN_EMAIL ?? "admin@example.com";
const ADMIN_PASSWORD = process.env.E2E_ADMIN_PASSWORD ?? "change-me-please";
const PASSWORD = "E2e-Pass-12345";
const run = Date.now().toString(36);

async function token(api: APIRequestContext, email: string, password: string) {
  const r = await api.post("/api/auth/login", { data: { email, password } });
  expect(r.ok(), `login ${email}`).toBeTruthy();
  return (await r.json()).accessToken as string;
}

let seeds = 0;

async function seed(api: APIRequestContext) {
  const id = `${run}${++seeds}`; // each test gets its own people
  const admin = await token(api, ADMIN_EMAIL, ADMIN_PASSWORD);
  const auth = { Authorization: `Bearer ${admin}` };
  const hostels = await (await api.get("/api/hostels", { headers: auth })).json();
  const hall = hostels.find((h: { name: string }) => h.name === "Unity Hall");
  const cats = await (await api.get("/api/categories", { headers: auth })).json();
  const electrical = cats.find((c: { name: string }) => c.name === "Electrical").id;
  const roles = await (await api.get("/api/admin/roles", { headers: auth })).json();
  const resident = roles.find((r: { name: string }) => r.name === "RESIDENT").id;

  const people = {
    manager: `mgr-${id}@hmd.test`,
    artisan: `elec-${id}@hmd.test`,
    student: `stu-${id}@st.knust.edu.gh`,
    artisanName: `Kojo Run${id}`,
  };
  expect((await api.post("/api/admin/managers", { headers: auth, data: { email: people.manager, fullName: "Efua Owusu", password: PASSWORD, hostelIds: [hall.id] } })).ok()).toBeTruthy();
  expect((await api.post("/api/admin/artisans", { headers: auth, data: { email: people.artisan, fullName: `Kojo Run${id}`, password: PASSWORD, phone: "0241112222", categoryIds: [electrical] } })).ok()).toBeTruthy();
  expect((await api.post("/api/admin/users", { headers: auth, data: { email: people.student, fullName: "Ama Serwaa", password: PASSWORD, roleIds: [resident] } })).ok()).toBeTruthy();
  const s = await token(api, people.student, PASSWORD);
  const rooms = await (await api.get(`/api/hostels/${hall.id}/rooms`, { headers: { Authorization: `Bearer ${s}` } })).json();
  const room = rooms.find((r: { roomNo: string }) => r.roomNo === "B07");
  expect((await api.put("/api/residents/me", { headers: { Authorization: `Bearer ${s}` }, data: { roomId: room.id, phone: "0249998888", noticeAccepted: true } })).ok()).toBeTruthy();
  return people;
}

async function signIn(browser: Browser, email: string, viewport: { width: number; height: number }): Promise<Page> {
  const ctx = await browser.newContext({ viewport, baseURL: test.info().project.use.baseURL });
  const page = await ctx.newPage();
  await page.goto("/login");
  await page.getByLabel("Email").fill(email);
  await page.getByLabel("Password").fill(PASSWORD);
  await page.getByRole("button", { name: "Sign in" }).click();
  await expect(page).not.toHaveURL(/\/login/);
  return page;
}

test("a fault goes from report to booking to fix to rating", async ({ browser, request }, info) => {
  test.skip(info.project.name !== "desktop", "one run is enough: it uses three browsers itself");
  test.setTimeout(150_000);
  const people = await seed(request);

  // Student, on a phone: report the demo fault from the brief.
  const student = await signIn(browser, people.student, { width: 360, height: 780 });
  await student.getByRole("navigation", { name: "Tabs" }).getByRole("link", { name: "Report" }).click();
  // Step by step: find the fault by an everyday word, pick it, say where, skip photos, pick a time.
  await student.getByLabel("Search faults").fill("sparks");
  await student.getByRole("button", { name: /Sparks or burning smell from a socket/ }).click();
  await student.getByRole("button", { name: "Next" }).click();
  await student.getByLabel("Where in the room?").fill("Socket beside the bed");
  await student.getByLabel("More details (optional)").fill("Sparks from the socket beside my bed");
  await student.getByRole("button", { name: "Next" }).click();
  await student.getByRole("button", { name: "Next" }).click(); // photos are optional
  await student.getByRole("button", { name: "Tomorrow" }).click();
  await student.getByRole("button", { name: "10:00–12:00" }).click();
  await student.getByRole("button", { name: "Send report" }).click();
  await expect(student.getByRole("heading", { name: "Report sent" })).toBeVisible();
  const number = (await student.locator("strong.font-mono").textContent())!.trim();
  await student.getByRole("button", { name: "Follow your ticket" }).click();
  await expect(student.getByText("Waiting for booking").first()).toBeVisible();
  await expect(student.getByText("Stay safe")).toBeVisible(); // safety tip from triage

  // Manager, on a laptop: confirm the suggestion and book the electrician.
  const manager = await signIn(browser, people.manager, { width: 1280, height: 900 });
  await expect(manager.getByRole("heading", { name: "Fault queue" })).toBeVisible();
  await manager.getByRole("link", { name: number }).click();
  await manager.getByRole("button", { name: "Confirm" }).click();
  await expect(manager.getByText("Confirmed", { exact: true })).toBeVisible();
  const slots = manager.getByRole("group", { name: `Free times for ${people.artisanName}` });
  await slots.getByRole("button").first().click();
  await manager.getByRole("button", { name: "Book this visit" }).click();
  await expect(manager.getByRole("heading", { name: "Visit booked" })).toBeVisible();
  await expect(manager.getByRole("link", { name: "WhatsApp the student" })).toHaveAttribute("href", /^https:\/\/wa\.me\/233249998888\?text=/);

  // The student's screen updates by itself (live update, no reload).
  await expect(student.getByText("Visit booked").first()).toBeVisible({ timeout: 10_000 });

  // Artisan, on a phone: work the job from tomorrow's day sheet.
  const artisan = await signIn(browser, people.artisan, { width: 360, height: 780 });
  await artisan.getByRole("button", { name: "Tomorrow" }).click();
  await expect(artisan.getByText(number)).toBeVisible();
  await artisan.getByRole("button", { name: "I'm on my way" }).click();
  await artisan.getByRole("button", { name: "Start work" }).click();
  await artisan.getByRole("button", { name: "Mark as fixed" }).click();
  await artisan.getByLabel("Note").fill("Replaced the socket and tested it");
  await artisan.getByRole("button", { name: "Send" }).click();
  await expect(artisan.getByRole("button", { name: "Mark as fixed" })).toHaveCount(0);

  // Student confirms with a rating; the ticket closes.
  await expect(student.getByRole("heading", { name: "Is it fixed?" })).toBeVisible({ timeout: 10_000 });
  // Tap the visible star, as a person would (the radio itself is visually hidden). A normal click waits for the
  // card to finish arriving, so it can't land mid-animation.
  await student.locator("label", { hasText: "5 stars" }).click();
  await expect(student.getByLabel("5 stars")).toBeChecked();
  await student.getByRole("button", { name: "Yes, it's fixed" }).click();
  await expect(student.getByRole("heading", { name: "Thank you" })).toBeVisible();
  await student.getByRole("button", { name: "Done" }).click();
  await expect(student.getByText("Closed").first()).toBeVisible();
});

test("key screens fit 360, 768 and 1280 px without sideways scrolling", async ({ browser, request }, info) => {
  test.skip(info.project.name !== "desktop");
  test.setTimeout(150_000);
  const people = await seed(request);
  // Sign each person in once, then resize: repeated sign-ins would (rightly) hit the sign-in rate limit.
  const guest = await (await browser.newContext({ baseURL: info.project.use.baseURL })).newPage();
  const pages: [Page, string[]][] = [
    [guest, ["/login", "/signup", "/forgot-password"]],
    [await signIn(browser, people.student, { width: 1280, height: 800 }), ["/", "/report", "/tickets", "/account"]],
    [await signIn(browser, people.manager, { width: 1280, height: 800 }), ["/manage", "/manage/insights", "/manage/artisans"]],
    [await signIn(browser, people.artisan, { width: 1280, height: 800 }), ["/jobs", "/notifications"]],
  ];
  for (const width of [360, 768, 1280]) {
    for (const [page, paths] of pages) {
      await page.setViewportSize({ width, height: 800 });
      for (const path of paths) {
        await page.goto(path);
        // The live-update stream keeps the network busy by design, so wait for the page's heading instead.
        await page.getByRole("heading").first().waitFor();
        await page.waitForTimeout(300);
        const overflow = await page.evaluate(() => document.documentElement.scrollWidth - window.innerWidth);
        expect(overflow, `${path} at ${width}px`).toBeLessThanOrEqual(0);
      }
    }
  }
});

test("sign-in works with the keyboard only, with a visible focus ring", async ({ page }, info) => {
  test.skip(info.project.name !== "desktop");
  await page.goto("/login");
  await page.getByLabel("Email").waitFor(); // the form appears once the session check is done
  await page.keyboard.press("Tab"); // first stop is the email field
  await expect(page.getByLabel("Email")).toBeFocused();
  const outline = await page.getByLabel("Email").evaluate((el) => getComputedStyle(el).outlineStyle);
  expect(outline).not.toBe("none");
  await page.keyboard.type(ADMIN_EMAIL);
  await page.keyboard.press("Tab");
  await page.keyboard.type(ADMIN_PASSWORD);
  await page.keyboard.press("Enter");
  await expect(page).not.toHaveURL(/\/login/);
});
