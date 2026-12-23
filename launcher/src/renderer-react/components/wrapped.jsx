import React, { useEffect, useRef, useState } from "react";
import { api } from "../lib/useStatus";
import { Button } from "./ui/button";
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from "./ui/dialog";
import { useT } from "../i18n/context.jsx";

/*
  River Wrapped: a card of what you played, shown from 20 December to 15 January.
  It uses only what the launcher already keeps on this PC: the all-time total and the
  last 50 sessions. Nothing is sent anywhere. localStorage "river:forceWrapped" is for testing.
*/
function wrappedYear(now = new Date()) {
  let forced = false;
  try { forced = Boolean(window.localStorage.getItem("river:forceWrapped")); } catch {}
  if (now.getMonth() === 11 && (forced || now.getDate() >= 20)) return now.getFullYear();
  if (now.getMonth() === 0 && (forced || now.getDate() <= 15)) return now.getFullYear() - 1;
  return forced ? now.getFullYear() : null;
}

/** The entry with the most time, adding up the sessions that share a key. */
function top(sessions, key) {
  const totals = new Map();
  for (const s of sessions) if (s[key]) totals.set(s[key], (totals.get(s[key]) || 0) + (s.durationMs || 0));
  return [...totals].sort((a, b) => b[1] - a[1])[0]?.[0] || null;
}

function hours(ms) {
  const minutes = Math.floor(Math.max(0, ms) / 60000);
  return minutes < 60 ? `${minutes}m` : `${Math.floor(minutes / 60)}h ${String(minutes % 60).padStart(2, "0")}m`;
}

const W = 1080;
const H = 1350;

function draw(canvas, t, year, totalMs, sessions) {
  const g = canvas.getContext("2d");
  const font = getComputedStyle(document.body).fontFamily;
  const text = (value, x, y, size, color, weight = 600) => {
    g.font = `${weight} ${size}px ${font}`;
    g.fillStyle = color;
    g.fillText(value, x, y, W - x - 90);
  };
  g.fillStyle = "#0d0e11";
  g.fillRect(0, 0, W, H);
  g.fillStyle = "#2f6fe6";
  g.fillRect(90, 100, 120, 12);
  text(`River Wrapped ${year}`, 90, 200, 64, "#f3f4f6", 700);
  text(t("Time played on River, all time"), 90, 360, 36, "#8b909c", 500);
  text(hours(totalMs), 90, 510, 160, "#f3f4f6", 800);

  const longest = sessions.reduce((max, s) => Math.max(max, s.durationMs || 0), 0);
  const rows = [
    [t("Favourite version"), top(sessions, "instanceVersion")],
    [t("Most played instance"), top(sessions, "instanceName")],
    [t("Longest session"), longest ? hours(longest) : null]
  ].filter(([, value]) => value);
  rows.forEach(([label, value], i) => {
    const y = 640 + i * 180;
    g.fillStyle = "#22252d";
    g.fillRect(90, y, W - 180, 2);
    text(label, 90, y + 62, 34, "#8b909c", 500);
    text(value, 90, y + 132, 60, "#f3f4f6", 700);
  });
  if (rows.length) text(t("The rows above are from your last {n} sessions.").replace("{n}", sessions.length), 90, 1210, 26, "#8b909c", 500);
  text("riverclient.xyz", 90, 1270, 34, "#5b8def", 600);
}

export function WrappedButton({ notify }) {
  const t = useT();
  const year = wrappedYear();
  const [open, setOpen] = useState(false);
  const [data, setData] = useState(null);
  const canvas = useRef(null);
  const [node, setNode] = useState(null);

  useEffect(() => {
    if (!open) return;
    let alive = true;
    Promise.all([api().getPlaytimeSummary(), api().getSessionHistory()])
      .then(([summary, sessions]) => { if (alive) setData({ totalMs: summary?.riverMs || 0, sessions: sessions || [] }); })
      .catch((e) => notify?.(String(e?.message || e), "error"));
    return () => { alive = false; };
  }, [open]);

  useEffect(() => {
    if (node && data) draw(node, t, year, data.totalMs, data.sessions);
  }, [node, data, year, t]);

  if (!year) return null;

  const copy = async () => {
    const ok = await api()?.copyImage?.(canvas.current.toDataURL("image/png"));
    notify?.(ok ? t("Image copied.") : t("Could not copy the image."), ok ? "success" : "error");
  };

  return (
    <>
      <button onClick={() => setOpen(true)} className="ml-3 text-xs text-primary transition-colors hover:text-foreground">
        {t("Your {year} Wrapped").replace("{year}", year)}
      </button>
      <Dialog open={open} onOpenChange={setOpen}>
        <DialogContent className="max-w-sm">
          <DialogHeader>
            <DialogTitle>River Wrapped</DialogTitle>
            <DialogDescription>{t("Made on this PC. Nothing is uploaded.")}</DialogDescription>
          </DialogHeader>
          <canvas
            ref={(el) => { canvas.current = el; setNode(el); }}
            width={W}
            height={H}
            className="mx-auto h-auto max-h-[55vh] w-auto max-w-full border border-border"
          />
          <DialogFooter>
            <Button onClick={copy} disabled={!data}>{t("Copy image")}</Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </>
  );
}
