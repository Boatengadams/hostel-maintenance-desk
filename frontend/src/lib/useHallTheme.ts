import { useEffect } from "react";
import { useQuery } from "@tanstack/react-query";
import { api } from "./api";
import { hallThemeCss } from "./hallTheme";
import type { Hostel } from "./hmd";
import { useResident } from "../pages/student/useResident";

const COLOUR = /^#[0-9a-f]{6}$/i;

/**
 * Students see the app in their own hall's colours (BAGS, 19 Dec 2026). Staff keep the house navy + coral.
 * The hall's colours come from the catalogue (admins edit them); hallTheme.ts derives readable shades.
 * Returns the student's hall, or null when there is no hall theme.
 */
export function useHallTheme(student: boolean): Hostel | null {
  const resident = useResident(student);
  const hostels = useQuery({ queryKey: ["hostels"], queryFn: () => api<Hostel[]>("/api/hostels"), enabled: student && !!resident.data });
  const hall = hostels.data?.find((h) => h.id === resident.data?.room.hostelId) ?? null;
  const primary = hall?.colorPrimary && COLOUR.test(hall.colorPrimary) ? hall.colorPrimary : null;
  const secondary = hall?.colorSecondary && COLOUR.test(hall.colorSecondary) ? hall.colorSecondary : null;

  useEffect(() => {
    if (!primary) return;
    const style = document.createElement("style");
    style.dataset.hallTheme = "";
    style.textContent = hallThemeCss(primary, secondary);
    document.head.appendChild(style);
    return () => style.remove(); // signing out (or moving hall) drops the theme
  }, [primary, secondary]);

  return primary ? hall : null;
}
