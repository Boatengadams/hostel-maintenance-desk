import { SkeletonRows } from "../../ui";
import { OnboardingPage } from "./OnboardingPage";
import { useResident } from "./useResident";

export function RoomPage() {
  const r = useResident(true);
  if (r.isPending) return <SkeletonRows rows={3} />;
  return <OnboardingPage existing={r.data ?? null} />;
}
