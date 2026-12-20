import { useEffect } from "react";
import { useQuery } from "@tanstack/react-query";
import { api } from "./api";
import { hallThemeCss } from "./hallTheme";
import type { Hostel } from "./hmd";
import { useResident } from "../pages/student/useResident";

const COLOUR = /^#[0-9a-f]{6}$/i;

/**
 * The app in a hall's own colours (BAGS, 19 Dec 2026): students see their hall's; a manager who looks after exactly
 * one hall sees that hall's. Artisans, admins and managers of several halls keep the house navy + coral.
 * The hall's colours come from the catalogue (admins edit them); hallTheme.ts derives readable shades.
 * Returns the hall whose theme is applied, or null.
 */
export function useHallTheme({ student, manager }: { student: boolean; manager: boolean }): Hostel | null {
  const resident = useResident(student);
  const mine = useQuery({ queryKey: ["my-hostels"], queryFn: () => api<string[]>("/api/manage/my-hostels"), enabled: manager });
  const hallId = student ? resident.data?.room.hostelId : mine.data?.length === 1 ? mine.data[0] : undefined;
  const hostels = useQuery({ queryKey: ["hostels"], queryFn: () => api<Hostel[]>("/api/hostels"), enabled: !!hallId });
  const hall = hostels.data?.find((h) => h.id === hallId) ?? null;
  const primary = hall?.colorPrimary && COLOUR.test(hall.colorPrimary) ? hall.colorPrimary : null;
  const secondary = hall?.colorSecondary && COLOUR.test(hall.colorSecondary) ? hall.colorSecondary : null;

  useEffect(() => {
    if (!primary) return;
    const style = document.createElement("style");
    style.dataset.hallTheme = "";
    style.textContent = hallThemeCss(primary, secondary);
    document.head.appendChild(style);
    return () => style.remove(); // signing out (or changing hall) drops the theme
  }, [primary, secondary]);

  return primary ? hall : null;
}
