import {
  BellIcon,
  CameraIcon,
  CaretLeftIcon,
  ChartBarIcon,
  CheckIcon,
  ClockIcon,
  DotsThreeOutlineIcon,
  GearSixIcon,
  KeyIcon,
  UserPlusIcon,
  HouseIcon,
  ListBulletsIcon,
  MapPinIcon,
  PlusIcon,
  SignOutIcon,
  StarIcon,
  TrayIcon,
  UserIcon,
  WhatsappLogoIcon,
  WrenchIcon,
  XIcon,
  type Icon as PhosphorIcon,
  type IconWeight,
} from "@phosphor-icons/react";

/** One icon family for the whole app: Phosphor (BAGS approved the dependency, 19 Dec 2026). Named imports, so only these ship. */
const icons = {
  home: HouseIcon,
  list: ListBulletsIcon,
  plus: PlusIcon,
  bell: BellIcon,
  user: UserIcon,
  inbox: TrayIcon,
  chart: ChartBarIcon,
  tool: WrenchIcon,
  settings: GearSixIcon,
  back: CaretLeftIcon,
  camera: CameraIcon,
  clock: ClockIcon,
  pin: MapPinIcon,
  x: XIcon,
  logout: SignOutIcon,
  star: StarIcon,
  check: CheckIcon,
  more: DotsThreeOutlineIcon,
  whatsapp: WhatsappLogoIcon,
  key: KeyIcon,
  userPlus: UserPlusIcon,
} satisfies Record<string, PhosphorIcon>;

export type IconName = keyof typeof icons;

/** Regular weight by default; "fill" marks the active tab (filled when selected, outlined otherwise). */
export function Icon({ name, className = "size-5", weight = "regular" }: { name: IconName; className?: string; weight?: IconWeight }) {
  const Glyph = icons[name];
  return <Glyph className={className} weight={weight} aria-hidden="true" focusable="false" />;
}
