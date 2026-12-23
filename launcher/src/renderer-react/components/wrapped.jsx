import React, { useEffect, useRef, useState } from "react";
import * as DialogPrimitive from "@radix-ui/react-dialog";
import { X } from "lucide-react";
import { api } from "../lib/useStatus";
import { resolveSkinTexture } from "./player-head";
import { SkinViewer } from "./skin-viewer";
import { useT } from "../i18n/context.jsx";

/*
  River Wrapped: your year as a run of full-picture slides, ending in a card to share.
  Shown from 20 December to 15 January. It uses only what the launcher already keeps on
  this PC: the all-time total and the last 50 sessions. Nothing is sent anywhere.
  localStorage "river:forceWrapped" is for testing.
*/
function wrappedYear(now = new Date()) {
  let forced = false;
  try { forced = Boolean(window.localStorage.getItem("river:forceWrapped")); } catch {}
  if (now.getMonth() === 11 && (forced || now.getDate() >= 20)) return now.getFullYear();
  if (now.getMonth() === 0 && (forced || now.getDate() <= 15)) return now.getFullYear() - 1;
  return forced ? now.getFullYear() : null;
}

/** The entry with the most time, adding up the sessions that share a key: [name, ms]. */
function top(sessions, key) {
  const totals = new Map();
  for (const s of sessions) if (s[key]) totals.set(s[key], (totals.get(s[key]) || 0) + (s.durationMs || 0));
  return [...totals].sort((a, b) => b[1] - a[1])[0] || null;
}

function duration(ms) {
  const minutes = Math.floor(Math.max(0, ms) / 60000);
  return minutes < 60 ? `${minutes}m` : `${Math.floor(minutes / 60)}h ${String(minutes % 60).padStart(2, "0")}m`;
}

/** The part of the day most sessions started in. */
function clock(sessions) {
  const parts = [
    { name: "Early bird", note: "Most of your sessions start in the morning.", from: 5, to: 12 },
    { name: "Day player", note: "Most of your sessions start in the afternoon.", from: 12, to: 18 },
    { name: "Evening regular", note: "Most of your sessions start in the evening.", from: 18, to: 23 },
    { name: "Night owl", note: "Most of your sessions start late at night.", from: 23, to: 5 }
  ];
  const counts = parts.map(() => 0);
  for (const s of sessions) {
    const hour = new Date(s.startTime).getHours();
    const i = parts.findIndex((p) => (p.from < p.to ? hour >= p.from && hour < p.to : hour >= p.from || hour < p.to));
    if (i >= 0) counts[i] += 1;
  }
  return parts[counts.indexOf(Math.max(...counts))];
}

/** One slide per thing there is something to say about, then the card. */
function slidesFor(t, year, totalMs, sessions) {
  const version = top(sessions, "instanceVersion");
  const instance = top(sessions, "instanceName");
  const longest = sessions.reduce((max, s) => ((s.durationMs || 0) > (max?.durationMs || 0) ? s : max), null);
  const hours = Math.floor(totalMs / 3_600_000);
  const recent = (text) => text.replace("{n}", sessions.length);
  const slides = [{ art: "intro", lead: t("Your year on River"), value: String(year), note: t("Click to see it") }];
  if (hours >= 1) {
    slides.push({
      art: "hours", lead: t("You have played"), value: String(hours), unit: hours === 1 ? t("hour") : t("hours"),
      note: t("That is {d} days of Minecraft, all time.").replace("{d}", (totalMs / 86_400_000).toFixed(1))
    });
  }
  if (version) {
    slides.push({
      art: "version", lead: t("Your version was"), value: version[0],
      note: recent(t("{t} in your last {n} sessions.")).replace("{t}", duration(version[1]))
    });
  }
  if (instance) {
    slides.push({
      art: "instance", lead: t("You lived in"), value: instance[0],
      note: recent(t("{t} in your last {n} sessions.")).replace("{t}", duration(instance[1]))
    });
  }
  if (longest?.durationMs >= 60_000) {
    slides.push({
      art: "session", lead: t("Your longest sit-down"), value: duration(longest.durationMs),
      note: new Date(longest.startTime).toLocaleDateString(undefined, { day: "numeric", month: "long" })
    });
  }
  if (sessions.length >= 3) {
    const part = clock(sessions);
    slides.push({ art: "clock", lead: t("You are a"), value: t(part.name), note: t(part.note) });
  }
  slides.push({
    art: "card", card: true,
    rows: [
      hours >= 1 && [t("Hours"), String(hours)],
      version && [t("Version"), version[0]],
      instance && [t("Instance"), instance[0]],
      longest?.durationMs >= 60_000 && [t("Longest"), duration(longest.durationMs)]
    ].filter(Boolean)
  });
  return slides;
}

const PIXEL = { fontFamily: "var(--font-pixel)" };
const SHADOW = { textShadow: "0.12em 0.12em 0 rgba(0,0,0,0.65)" };

/** The pixel font is wide, so a long value has to be set smaller to stay on the card. */
const valueSize = (value) => (value.length <= 4 ? 64 : value.length <= 7 ? 40 : value.length <= 11 ? 28 : 20);

export function WrappedButton({ notify }) {
  const t = useT();
  const year = wrappedYear();
  const [open, setOpen] = useState(false);
  const [data, setData] = useState(null);
  const [at, setAt] = useState(0);
  const card = useRef(null);

  useEffect(() => {
    if (!open) return;
    let alive = true;
    setAt(0);
    Promise.all([api().getPlaytimeSummary(), api().getSessionHistory(), api().getStatus()])
      .then(([summary, sessions, status]) => {
        if (alive) setData({ totalMs: summary?.riverMs || 0, sessions: sessions || [], status });
      })
      .catch((e) => notify?.(String(e?.message || e), "error"));
    return () => { alive = false; };
  }, [open]);

  if (!year) return null;

  const slides = data ? slidesFor(t, year, data.totalMs, data.sessions) : [];
  const slide = slides[Math.min(at, slides.length - 1)];
  const go = (step) => setAt((i) => Math.max(0, Math.min(slides.length - 1, i + step)));
  const onKey = (e) => {
    if (e.key === "ArrowRight" || e.key === " ") { e.preventDefault(); go(1); }
    if (e.key === "ArrowLeft") go(-1);
  };

  const profile = data?.status?.auth?.profile;
  const skin = profile ? resolveSkinTexture(data.status) : "";
  const saved = data?.status?.skinHistory || [];
  const slim = (saved.find((s) => s.active) || saved[0])?.variant === "slim";
  const cape = (profile?.capes || []).find((c) => c.active || c.state === "ACTIVE")?.url || "";
  const model = (scale, className) => skin
    ? <SkinViewer texture={skin} slim={slim} cape={cape} spin={false} idle scale={scale} className={className} />
    : null;

  const copy = async () => {
    const { x, y, width, height } = card.current.getBoundingClientRect();
    const ok = await api()?.copyImage?.({ x, y, width, height });
    notify?.(ok ? t("Image copied.") : t("Could not copy the image."), ok ? "success" : "error");
  };

  return (
    <>
      <button onClick={() => setOpen(true)} className="ml-3 text-xs text-primary transition-colors hover:text-foreground">
        {t("Your {year} Wrapped").replace("{year}", year)}
      </button>
      <DialogPrimitive.Root open={open} onOpenChange={setOpen}>
        <DialogPrimitive.Portal>
          <DialogPrimitive.Overlay className="fixed inset-0 z-50 bg-black/90" />
          <DialogPrimitive.Content
            onKeyDown={onKey}
            aria-describedby={undefined}
            className="fixed left-1/2 top-1/2 z-50 flex -translate-x-1/2 -translate-y-1/2 flex-col items-center gap-3 text-white focus:outline-none"
          >
            <DialogPrimitive.Title className="sr-only">River Wrapped {year}</DialogPrimitive.Title>
            {slide ? (
              <div
                ref={card}
                onClick={(e) => go(e.nativeEvent.offsetX < 100 && e.target === e.currentTarget ? -1 : 1)}
                className="relative h-[576px] w-[360px] cursor-pointer select-none overflow-hidden bg-black"
              >
                <img src={`../assets/wrapped/${slide.art}.jpg`} alt="" className="pointer-events-none absolute inset-0 size-full object-cover" />
                <div className="pointer-events-none absolute inset-0 bg-black/45" />

                {slide.card ? (
                  <div className="pointer-events-none absolute inset-0 flex flex-col p-6">
                    <div className="text-sm font-semibold">{profile?.name || "River"}</div>
                    <div className="mt-2 text-3xl leading-tight" style={{ ...PIXEL, ...SHADOW }}>{year}</div>
                    <div className="relative min-h-0 flex-1">{model(8, "absolute inset-0")}</div>
                    <dl className="grid grid-cols-2 gap-x-4 gap-y-4">
                      {slide.rows.map(([label, value]) => (
                        <div key={label} className="min-w-0">
                          <dt className="text-xs text-white/70">{label}</dt>
                          <dd className="truncate text-xl font-bold">{value}</dd>
                        </div>
                      ))}
                    </dl>
                    <div className="mt-5 flex items-center gap-2 text-xs font-semibold">
                      <img src="../assets/river-logo.png" alt="" className="size-5" />
                      riverclient.xyz
                    </div>
                  </div>
                ) : (
                  <div key={at} className="pointer-events-none absolute inset-0 flex flex-col items-center px-6 pt-16 text-center animate-in fade-in-0 zoom-in-95 duration-200">
                    <div className="text-lg font-semibold">{slide.lead}</div>
                    <div
                      className="mt-5 max-w-full break-words leading-tight text-[#ffd84a]"
                      style={{ ...PIXEL, ...SHADOW, fontSize: valueSize(slide.value) }}
                    >
                      {slide.value}
                    </div>
                    {slide.unit ? <div className="mt-3 text-xl" style={{ ...PIXEL, ...SHADOW }}>{slide.unit}</div> : null}
                    <div className="mt-4 text-sm text-white/85">{slide.note}</div>
                    <div className="relative mt-2 min-h-0 w-full flex-1">{model(8, "absolute inset-0")}</div>
                  </div>
                )}

                {!slide.card ? (
                  <div className="pointer-events-none absolute inset-x-3 top-3 flex gap-1">
                    {slides.map((_, i) => <span key={i} className={`h-1 flex-1 ${i <= at ? "bg-white" : "bg-white/30"}`} />)}
                  </div>
                ) : null}
              </div>
            ) : <div className="h-[576px] w-[360px] animate-pulse bg-white/5" />}

            <div className="flex h-9 items-center gap-2">
              {slide?.card ? (
                <>
                  <button onClick={() => setAt(0)} className="h-9 px-4 text-sm text-white/70 transition-colors hover:text-white">{t("Watch again")}</button>
                  <button onClick={copy} className="h-9 rounded-md bg-white px-4 text-sm font-semibold text-black transition-colors hover:bg-white/85">{t("Copy image")}</button>
                </>
              ) : null}
            </div>

            <DialogPrimitive.Close className="absolute -right-12 top-0 flex size-9 items-center justify-center text-white/70 transition-colors hover:text-white">
              <X className="size-5" />
              <span className="sr-only">{t("Close")}</span>
            </DialogPrimitive.Close>
          </DialogPrimitive.Content>
        </DialogPrimitive.Portal>
      </DialogPrimitive.Root>
    </>
  );
}
