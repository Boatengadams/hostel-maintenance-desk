/** Hostel Maintenance Desk: API types, labels and formatting shared by the screens. */

export type Priority = "EMERGENCY" | "HIGH" | "MEDIUM" | "LOW";
export type TicketStatus = "OPEN" | "BOOKED" | "ON_THE_WAY" | "IN_PROGRESS" | "FIXED" | "CLOSED" | "CANCELLED";

export interface Window {
  start: string;
  end: string;
}

export interface RoomInfo {
  roomId: string;
  hostelId: string;
  hostel: string;
  block: string;
  roomNo: string;
}

export interface TicketSummary {
  id: string;
  number: string;
  status: TicketStatus;
  priority: Priority | null;
  category: string | null;
  triageConfirmed: boolean;
  room: RoomInfo;
  spot: string;
  createdAt: string;
  dueAt: string | null;
  overdue: boolean;
  photoCount: number;
  /** The catalogue fault picked, or null for "Something else". */
  fault: string | null;
  /** Students in the same block who said "me too". */
  meToo: number;
}

export interface LogEntry {
  from: TicketStatus | null;
  to: TicketStatus;
  actor: string;
  note: string | null;
  at: string;
}

export interface TicketDetail {
  id: string;
  number: string;
  status: TicketStatus;
  description: string;
  spot: string;
  room: RoomInfo;
  reporterName: string | null;
  reporterPhone: string | null;
  preferredWindows: Window[];
  categoryId: string | null;
  category: string | null;
  priority: Priority | null;
  triageConfirmed: boolean;
  createdAt: string;
  dueAt: string | null;
  overdue: boolean;
  fixedAt: string | null;
  closedAt: string | null;
  rating: number | null;
  ratingComment: string | null;
  photoPositions: number[];
  log: LogEntry[];
  isReporter: boolean;
  canManage: boolean;
  faultTypeId: string | null;
  fault: string | null;
  meToo: number;
  /** Who is looking (decided by the server). FOLLOWER = joined with "Me too": progress only. */
  viewer: "REPORTER" | "MANAGER" | "ARTISAN" | "FOLLOWER";
}

/** One entry in the fault catalogue students pick from. */
export interface Fault {
  id: string;
  name: string;
  categoryId: string;
  category: string | null;
  defaultPriority: Priority;
  keywords: string[];
  icon: string;
  photoUrl: string | null;
  photoCredit: string | null;
  sortOrder: number;
  active: boolean;
  /** Reports of this fault in the student's hall in the last 60 days. */
  recentInHall: number;
}

export interface SimilarTicket {
  id: string;
  number: string;
  fault: string | null;
  block: string;
  createdAt: string;
  meToo: number;
  mine: boolean;
}

export interface Triage {
  ticketId: string;
  source: "AI" | "KEYWORDS" | "MANUAL";
  suggestedCategoryId: string;
  suggestedCategory: string;
  suggestedPriority: Priority;
  confidence: number;
  reason: string | null;
  safetyTip: string | null;
  tools: string | null;
  finalCategoryId: string | null;
  finalCategory: string | null;
  finalPriority: Priority | null;
  confirmedAt: string | null;
}

export interface Booking {
  id: string;
  ticketId: string;
  artisanId: string;
  artisanName: string;
  artisanPhone: string | null;
  visitStart: string;
  visitEnd: string;
  bookedAt: string;
}

export interface Hostel {
  id: string;
  name: string;
  area: string | null;
  active: boolean;
  /** The hall's own colours as #rrggbb, set by admins; null = the house theme. */
  colorPrimary?: string | null;
  colorSecondary?: string | null;
}

export interface Room {
  id: string;
  hostelId: string;
  hostelName: string;
  block: string;
  roomNo: string;
  capacity: number;
  active: boolean;
}

export interface Category {
  id: string;
  name: string;
  keywords: string[];
  active: boolean;
  sortOrder: number;
}

export interface Resident {
  room: Room;
  phone: string;
  noticeAcceptedAt: string;
}

export const ZONE = "Africa/Accra";

export const statusLabel: Record<TicketStatus, string> = {
  OPEN: "Waiting for booking",
  BOOKED: "Visit booked",
  ON_THE_WAY: "Artisan on the way",
  IN_PROGRESS: "Work in progress",
  FIXED: "Fixed: please confirm",
  CLOSED: "Closed",
  CANCELLED: "Cancelled",
};

export const priorityLabel: Record<Priority, string> = { EMERGENCY: "Emergency", HIGH: "High", MEDIUM: "Medium", LOW: "Low" };

/** Index into the student-facing steps (short labels so all six fit on a 360 px phone). */
export const steps = ["Sent", "Booked", "Coming", "Working", "Fixed", "Closed"];
export function stepIndex(s: TicketStatus): number {
  return { OPEN: 0, BOOKED: 1, ON_THE_WAY: 2, IN_PROGRESS: 3, FIXED: 4, CLOSED: 5, CANCELLED: 0 }[s];
}

const dayTime = new Intl.DateTimeFormat("en-GB", { weekday: "short", day: "numeric", month: "short", hour: "2-digit", minute: "2-digit", timeZone: ZONE });
const timeOnly = new Intl.DateTimeFormat("en-GB", { hour: "2-digit", minute: "2-digit", timeZone: ZONE });
const dateOnly = new Intl.DateTimeFormat("en-GB", { weekday: "short", day: "numeric", month: "short", timeZone: ZONE });

/** "Thu 18 Dec, 10:00–12:00" */
export function formatWindow(start: string, end: string): string {
  return `${dateOnly.format(new Date(start))}, ${timeOnly.format(new Date(start))}–${timeOnly.format(new Date(end))}`;
}

export function formatWhen(iso: string): string {
  return dayTime.format(new Date(iso));
}

/** "024 123 4567" from "+233241234567" */
export function formatPhone(e164: string | null | undefined): string {
  if (!e164) return "";
  const d = e164.replace(/^\+233/, "0");
  return d.length === 10 ? `${d.slice(0, 3)} ${d.slice(3, 6)} ${d.slice(6)}` : e164;
}

export function roomLabel(r: { hostel?: string; hostelName?: string; block: string; roomNo: string }): string {
  return `${r.hostel ?? r.hostelName}, Room ${r.roomNo}`;
}

/** Today in Ghana as yyyy-mm-dd. */
export function todayISO(offsetDays = 0): string {
  const d = new Date(Date.now() + offsetDays * 86_400_000);
  return new Intl.DateTimeFormat("en-CA", { timeZone: ZONE }).format(d);
}

/** Start of an hour on a Ghana date (Ghana is UTC+0 all year). */
export function hourOn(dateISO: string, hour: number): string {
  return new Date(`${dateISO}T${String(hour).padStart(2, "0")}:00:00Z`).toISOString();
}
