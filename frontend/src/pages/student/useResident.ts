import { useQuery } from "@tanstack/react-query";
import { ApiError, api } from "../../lib/api";
import type { Resident } from "../../lib/hmd";

/** null = signed in as a student but no room yet. */
export function useResident(enabled: boolean) {
  return useQuery({
    queryKey: ["resident"],
    enabled,
    queryFn: async () => {
      try {
        return await api<Resident>("/api/residents/me");
      } catch (e) {
        if (e instanceof ApiError && e.status === 404) return null;
        throw e;
      }
    },
  });
}
