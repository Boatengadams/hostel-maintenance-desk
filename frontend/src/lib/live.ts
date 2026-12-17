import { useEffect } from "react";
import { useQueryClient } from "@tanstack/react-query";
import { getAccessToken, refreshSession } from "./api";

/**
 * Reads /api/live (server-sent events) with fetch, so the bearer token is sent, and refreshes the affected
 * screens when a ticket changes (NFR2). Reconnects with a growing pause after errors.
 */
export function useLiveUpdates(enabled: boolean) {
  const qc = useQueryClient();
  useEffect(() => {
    if (!enabled) return;
    let stopped = false;
    let controller: AbortController | null = null;
    let wait = 1000;

    const onChange = (ticketId: string) => {
      void qc.invalidateQueries({ queryKey: ["ticket", ticketId] });
      void qc.invalidateQueries({ queryKey: ["tickets"] });
      void qc.invalidateQueries({ queryKey: ["queue"] });
      void qc.invalidateQueries({ queryKey: ["jobs"] });
      void qc.invalidateQueries({ queryKey: ["notifications"] });
    };

    async function connect() {
      while (!stopped) {
        controller = new AbortController();
        try {
          let token = getAccessToken();
          let res = await fetch("/api/live", { headers: token ? { Authorization: `Bearer ${token}` } : {}, signal: controller.signal });
          if (res.status === 401 && (await refreshSession())) {
            token = getAccessToken();
            res = await fetch("/api/live", { headers: { Authorization: `Bearer ${token}` }, signal: controller.signal });
          }
          if (!res.ok || !res.body) throw new Error(`live ${res.status}`);
          wait = 1000;
          const reader = res.body.pipeThrough(new TextDecoderStream()).getReader();
          let buffer = "";
          for (;;) {
            const { value, done } = await reader.read();
            if (done) break;
            buffer += value;
            let i: number;
            while ((i = buffer.indexOf("\n\n")) >= 0) {
              const block = buffer.slice(0, i);
              buffer = buffer.slice(i + 2);
              const event = /^event:(.*)$/m.exec(block)?.[1]?.trim();
              const data = /^data:(.*)$/m.exec(block)?.[1]?.trim();
              if (event === "ticket-changed" && data) {
                try {
                  onChange((JSON.parse(data) as { ticketId: string }).ticketId);
                } catch {
                  // ignore a malformed event
                }
              }
            }
          }
        } catch {
          if (stopped) return;
        }
        await new Promise((r) => setTimeout(r, wait));
        wait = Math.min(wait * 2, 30_000);
      }
    }
    void connect();
    return () => {
      stopped = true;
      controller?.abort();
    };
  }, [enabled, qc]);
}
