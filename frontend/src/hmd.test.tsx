import { screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it } from "vitest";
import { formatPhone, formatWindow, stepIndex } from "./lib/hmd";
import { HttpResponse, artisan, http, manager, server, student } from "./test/server";
import { renderApp } from "./test/render";

const room = { id: "r1", hostelId: "h1", hostelName: "Unity Hall", block: "A", roomNo: "A05", capacity: 4, active: true };
const ticket = {
  id: "t1",
  number: "HMD-0042",
  status: "FIXED",
  description: "Sparks from the socket beside my bed",
  spot: "Socket beside the bed",
  room: { roomId: "r1", hostelId: "h1", hostel: "Unity Hall", block: "A", roomNo: "A05" },
  reporterName: "Ama Mensah",
  reporterPhone: "+233241234567",
  preferredWindows: [{ start: "2026-12-18T10:00:00Z", end: "2026-12-18T12:00:00Z" }],
  categoryId: "c1",
  category: "Electrical",
  priority: "EMERGENCY",
  triageConfirmed: true,
  createdAt: "2026-12-17T21:04:00Z",
  dueAt: null,
  overdue: false,
  fixedAt: "2026-12-18T11:30:00Z",
  closedAt: null,
  rating: null,
  ratingComment: null,
  photoPositions: [],
  log: [{ from: null, to: "OPEN", actor: "Ama Mensah", note: null, at: "2026-12-17T21:04:00Z" }],
  isReporter: true,
  canManage: false,
};

describe("formatting", () => {
  it("shows Ghana times, phones and steps", () => {
    expect(formatWindow("2026-12-18T10:00:00Z", "2026-12-18T12:00:00Z")).toBe("Fri 18 Dec, 10:00–12:00");
    expect(formatPhone("+233241234567")).toBe("024 123 4567");
    expect(stepIndex("FIXED")).toBe(4);
  });
});

describe("sign-up", () => {
  it("only accepts KNUST student emails and then asks to check the inbox", async () => {
    let body: unknown;
    server.use(
      http.post("*/api/auth/signup", async ({ request }) => {
        body = await request.json();
        return new HttpResponse(null, { status: 202 });
      }),
    );
    renderApp("/signup");
    await userEvent.type(await screen.findByLabelText("University email"), "ama@gmail.com");
    await userEvent.type(screen.getByLabelText("Full name"), "Ama Mensah");
    await userEvent.click(screen.getByRole("button", { name: "Send me the link" }));
    expect(await screen.findByText("Use your @st.knust.edu.gh email")).toBeInTheDocument();
    await userEvent.clear(screen.getByLabelText("University email"));
    await userEvent.type(screen.getByLabelText("University email"), "ama@st.knust.edu.gh");
    await userEvent.click(screen.getByRole("button", { name: "Send me the link" }));
    expect(await screen.findByRole("heading", { name: "Check your student email" })).toBeInTheDocument();
    expect(body).toEqual({ email: "ama@st.knust.edu.gh", fullName: "Ama Mensah" });
  });
});

describe("student", () => {
  it("is asked for a room first, then can report a fault", async () => {
    let profile: Record<string, unknown> | null = null;
    server.use(
      http.get("*/api/residents/me", () => (profile ? HttpResponse.json(profile) : HttpResponse.json({ code: "not_found" }, { status: 404 }))),
      http.get("*/api/hostels", () => HttpResponse.json([{ id: "h1", name: "Unity Hall", area: null, active: true }])),
      http.get("*/api/hostels/h1/rooms", () => HttpResponse.json([room])),
      http.put("*/api/residents/me", async ({ request }) => {
        profile = { room, phone: "+233241234567", noticeAcceptedAt: "2026-12-17T00:00:00Z", ...(await request.json() as object) };
        return HttpResponse.json(profile);
      }),
      http.get("*/api/tickets/mine", () => HttpResponse.json({ items: [], page: 0, size: 50, total: 0, totalPages: 0 })),
    );
    renderApp("/", student);
    expect(await screen.findByRole("heading", { name: "Where do you live?" })).toBeInTheDocument();
    await screen.findByRole("option", { name: "Unity Hall" });
    await userEvent.selectOptions(screen.getByLabelText("Hostel or hall"), "h1");
    await screen.findByRole("option", { name: "A" });
    await userEvent.selectOptions(screen.getByLabelText("Block"), "A");
    await userEvent.selectOptions(screen.getByLabelText("Room"), "r1");
    await userEvent.type(screen.getByLabelText("Phone (WhatsApp)"), "0241234567");
    await userEvent.click(screen.getByRole("button", { name: "Save" }));
    expect(await screen.findByText("Please read and accept the privacy notice.")).toBeInTheDocument();
    await userEvent.click(screen.getByLabelText("I have read this and agree"));
    await userEvent.click(screen.getByRole("button", { name: "Save" }));
    expect(await screen.findByText("Something broken?")).toBeInTheDocument();
  });

  const similarNoWater = { id: "t9", number: "HMD-0009", fault: "Plumbing fault", block: "A", createdAt: "2026-12-18T08:00:00Z", meToo: 2, mine: false };
  const reportHandlers = () => [
    http.get("*/api/residents/me", () => HttpResponse.json({ room, phone: "+233241234567", noticeAcceptedAt: "2026-12-17T00:00:00Z" })),
    http.get("*/api/tickets/similar", ({ request }) => HttpResponse.json((new URL(request.url).searchParams.get("text") ?? "").includes("water") ? [similarNoWater] : [])),
  ];

  it("must pick a time before sending a report", async () => {
    let sent: { items: { description: string; spot: string; photoFileIds: string[] }[]; preferredWindows: unknown[] } | null = null;
    server.use(
      ...reportHandlers(),
      http.post("*/api/tickets/batch", async ({ request }) => {
        sent = (await request.json()) as typeof sent;
        return HttpResponse.json([{ ...ticket, status: "OPEN" }], { status: 201 });
      }),
    );
    renderApp("/report", student);
    await userEvent.type(await screen.findByLabelText("Describe the fault"), "Sparks from the socket beside my bed");
    await userEvent.type(screen.getByLabelText("Where in the room?"), "Socket beside the bed");
    expect(screen.getByLabelText("Add photos of the fault")).toBeInTheDocument();
    await userEvent.click(screen.getByRole("button", { name: "Send report" }));
    expect(await screen.findByRole("alert")).toHaveTextContent("Pick at least one time");
    await userEvent.click(screen.getByRole("button", { name: "10:00–12:00" }));
    await userEvent.click(screen.getByRole("button", { name: "Send report" }));
    expect(await screen.findByText("HMD-0042")).toBeInTheDocument();
    expect(sent!.items).toHaveLength(1);
    expect(sent!.items[0]).toMatchObject({ description: "Sparks from the socket beside my bed", spot: "Socket beside the bed", photoFileIds: [] });
    expect(sent!.preferredWindows).toHaveLength(1);
  });

  it("adds another fault to the same report; each needs a description", async () => {
    let sent: { items: unknown[] } | null = null;
    server.use(
      ...reportHandlers(),
      http.post("*/api/tickets/batch", async ({ request }) => {
        sent = (await request.json()) as typeof sent;
        return HttpResponse.json([{ ...ticket, id: "t1", number: "HMD-0042" }, { ...ticket, id: "t2", number: "HMD-0043" }], { status: 201 });
      }),
    );
    renderApp("/report", student);
    await userEvent.type(await screen.findByLabelText("Describe the fault"), "Sparks from the socket beside my bed");
    await userEvent.type(screen.getByLabelText("Where in the room?"), "Socket");
    await userEvent.click(screen.getByRole("button", { name: "Add another fault" }));
    await userEvent.click(screen.getByRole("button", { name: "10:00–12:00" }));
    await userEvent.click(screen.getByRole("button", { name: "Send 2 reports" }));
    expect(await screen.findByText("Describe the fault in a few words (at least 10 characters)")).toBeInTheDocument();
    await userEvent.type(screen.getAllByLabelText("Describe the fault")[1]!, "The wardrobe door hinge is broken");
    await userEvent.type(screen.getAllByLabelText("Where in the room?")[1]!, "Wardrobe");
    await userEvent.click(screen.getByRole("button", { name: "Send 2 reports" }));
    expect(await screen.findByText("HMD-0043")).toBeInTheDocument();
    expect(sent!.items).toHaveLength(2);
  });

  it("offers 'Me too' when someone in the block reported the same problem", async () => {
    let joined = false;
    server.use(
      ...reportHandlers(),
      http.post("*/api/tickets/t9/me-too", () => {
        joined = true;
        return HttpResponse.json({ ...similarNoWater, meToo: 3, mine: true });
      }),
    );
    renderApp("/report", student);
    await userEvent.type(await screen.findByLabelText("Describe the fault"), "There is no water in the taps");
    await userEvent.click(await screen.findByRole("button", { name: "Me too, it's the same" }, { timeout: 3000 }));
    expect(await screen.findByText(/You're on HMD-0009/)).toBeInTheDocument();
    expect(joined).toBe(true);
    expect(screen.queryByRole("button", { name: /Send/ })).not.toBeInTheDocument();
  });

  it("confirms a fixed ticket with a star rating, and the thank-you survives the ticket closing", async () => {
    let rating: unknown;
    let closed = false;
    server.use(
      http.get("*/api/tickets/t1", () => HttpResponse.json(closed ? { ...ticket, status: "CLOSED", rating: 4 } : ticket)),
      http.get("*/api/tickets/t1/triage", () => new HttpResponse(null, { status: 204 })),
      http.get("*/api/tickets/t1/booking", () =>
        HttpResponse.json({ id: "b1", ticketId: "t1", artisanId: "a1", artisanName: "Kojo Mensah", artisanPhone: null, visitStart: "2026-12-18T10:00:00Z", visitEnd: "2026-12-18T12:00:00Z", bookedAt: "2026-12-17T22:00:00Z" }),
      ),
      http.post("*/api/tickets/t1/confirm", async ({ request }) => {
        rating = await request.json();
        closed = true; // from now on the ticket reads as CLOSED, which removes the confirm card
        return HttpResponse.json({ ...ticket, status: "CLOSED" });
      }),
    );
    renderApp("/tickets/t1", student);
    expect(await screen.findByRole("heading", { name: "Sparks from the socket beside my bed" })).toBeInTheDocument();
    expect(screen.getByText("Kojo Mensah is coming")).toBeInTheDocument();
    const confirm = screen.getByRole("button", { name: "Yes, it's fixed" });
    expect(confirm).toBeDisabled();
    await userEvent.click(screen.getByLabelText("4 stars"));
    await userEvent.click(confirm);
    expect(await screen.findByRole("heading", { name: "Thank you" })).toBeInTheDocument();
    expect(rating).toEqual({ rating: 4, comment: "" });
    await screen.findByText("Rating"); // the page has re-read the ticket as CLOSED
    expect(screen.getByRole("heading", { name: "Thank you" })).toBeInTheDocument();
  });
});

describe("manager and artisan", () => {
  it("manager sees the queue with overdue tickets flagged", async () => {
    server.use(
      http.get("*/api/hostels", () => HttpResponse.json([{ id: "h1", name: "Unity Hall", area: null, active: true }])),
      http.get("*/api/manage/queue", () =>
        HttpResponse.json({
          items: [{ id: "t1", number: "HMD-0042", status: "OPEN", priority: "EMERGENCY", category: "Electrical", triageConfirmed: false, room: ticket.room, spot: "Socket", createdAt: ticket.createdAt, dueAt: null, overdue: true, photoCount: 1 }],
          page: 0, size: 100, total: 1, totalPages: 1,
        }),
      ),
    );
    renderApp("/", manager);
    expect(await screen.findByRole("heading", { name: "Fault queue" })).toBeInTheDocument();
    expect(await screen.findByText("1 ticket is overdue.")).toBeInTheDocument();
    const table = screen.getByRole("table", { name: "Fault queue" });
    expect(within(table).getByText("HMD-0042")).toBeInTheDocument();
    expect(within(table).getByText("(suggested)")).toBeInTheDocument();
  });

  it("manager reaches every screen on a phone through More", async () => {
    server.use(
      http.get("*/api/hostels", () => HttpResponse.json([])),
      http.get("*/api/manage/queue", () => HttpResponse.json({ items: [], page: 0, size: 100, total: 0, totalPages: 0 })),
    );
    renderApp("/manage", manager);
    const tabs = await screen.findByRole("navigation", { name: "Tabs" });
    await userEvent.click(within(tabs).getByRole("button", { name: "More" }));
    const more = await screen.findByRole("navigation", { name: "More" });
    expect(within(more).getByRole("link", { name: "Artisans" })).toBeInTheDocument();
    expect(within(more).getByRole("button", { name: "Sign out" })).toBeInTheDocument();
  });

  it("artisan moves a job forward and must say what was fixed", async () => {
    const job = { bookingId: "b1", ticketId: "t1", number: "HMD-0042", status: "IN_PROGRESS", visitStart: "2026-12-18T10:00:00Z", visitEnd: "2026-12-18T12:00:00Z",
      hostel: "Unity Hall", block: "A", roomNo: "A05", spot: "Socket", description: "Sparks", category: "Electrical", priority: "EMERGENCY",
      tools: "Socket, tester", studentName: "Ama Mensah", studentPhone: "+233241234567", photoCount: 0 };
    let update: unknown;
    server.use(
      http.get("*/api/jobs/day", () => HttpResponse.json([job])),
      http.post("*/api/jobs/b1/status", async ({ request }) => {
        update = await request.json();
        return HttpResponse.json({ ...job, status: "FIXED" });
      }),
    );
    renderApp("/", artisan);
    expect(await screen.findByText("Bring: Socket, tester")).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Call 024 123 4567" })).toHaveAttribute("href", "tel:+233241234567");
    await userEvent.click(screen.getByRole("button", { name: "Mark as fixed" }));
    const send = await screen.findByRole("button", { name: "Send" });
    expect(send).toBeDisabled();
    await userEvent.type(screen.getByLabelText("Note"), "Replaced the socket");
    await userEvent.click(send);
    await waitFor(() => expect(update).toEqual({ action: "FIXED", note: "Replaced the socket" }));
  });
});
