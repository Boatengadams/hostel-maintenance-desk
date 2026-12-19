import "./lib/zodConfig"; // must load before any schema is used
import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import { App } from "./App";
import "./styles/app.css";
import { installLiquidPointer } from "./lib/liquid";

// After a new release, a tab opened earlier asks for screen files that no longer exist. Reload once to get the new ones;
// the session flag stops a reload loop if the server itself is down.
window.addEventListener("vite:preloadError", (e) => {
  if (sessionStorage.getItem("hmd-reloaded")) return;
  e.preventDefault();
  sessionStorage.setItem("hmd-reloaded", "1");
  window.location.reload();
});
window.addEventListener("load", () => setTimeout(() => sessionStorage.removeItem("hmd-reloaded"), 10_000));

installLiquidPointer();

const root = document.getElementById("root");
if (!root) throw new Error("#root element missing from index.html");

createRoot(root).render(
  <StrictMode>
    <App />
  </StrictMode>,
);
