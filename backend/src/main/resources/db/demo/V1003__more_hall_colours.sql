-- DEMO ONLY. Hall colours confirmed by BAGS (21 Dec 2026) for the three halls V1002 left unset.
-- The theme (frontend/src/lib/hallTheme.ts) darkens chrome colours until white text reads at 7:1, so a light colour
-- such as Africa Hall's yellow shows as a deep gold bar with light-yellow highlights.
-- Republic Hall (Repu): green and white
update hostels set color_primary = '#1e7b3c', color_secondary = null where id = 'a0000000-0000-0000-0000-000000000004';
-- Independence Hall (Indece): red / reddish-brown
update hostels set color_primary = '#9b2d20', color_secondary = null where id = 'a0000000-0000-0000-0000-000000000005';
-- Africa Hall (Dome): yellow and white
update hostels set color_primary = '#f2c200', color_secondary = null where id = 'a0000000-0000-0000-0000-000000000006';
