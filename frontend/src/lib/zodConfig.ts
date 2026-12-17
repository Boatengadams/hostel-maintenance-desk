import { z } from "zod";

// Our CSP forbids eval; tell zod not to probe for it (the probe causes a CSP violation report on every page).
z.config({ jitless: true });
