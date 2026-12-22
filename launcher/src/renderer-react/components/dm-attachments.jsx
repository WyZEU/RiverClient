import React, { useEffect, useRef, useState } from "react";
import { ImageOff, Loader2, MapPin, Pause, Play } from "lucide-react";
import { api } from "../lib/useStatus";
import { decodeVoice, RATE } from "../lib/voice-note";
import { useT } from "../i18n/context.jsx";

// Downloaded photos and recordings, kept while the launcher is open.
const cache = new Map();

export const fromBase64 = (value) => Uint8Array.from(atob(value), (c) => c.charCodeAt(0));

export function toBase64(bytes) {
  let binary = "";
  for (let i = 0; i < bytes.length; i += 0x8000) binary += String.fromCharCode(...bytes.subarray(i, i + 0x8000));
  return btoa(binary);
}

function loadMedia(uuid, attach) {
  let pending = cache.get(attach.media);
  if (!pending) {
    pending = api()?.riverSocial?.("media", { uuid, media: attach.media, key: attach.key, iv: attach.iv })
      .then((res) => {
        if (!res?.ok) throw new Error(res?.message || "unavailable");
        return res.data;
      });
    // A failed download is tried again the next time the chat is opened.
    pending.catch(() => cache.delete(attach.media));
    cache.set(attach.media, pending);
    if (cache.size > 40) cache.delete(cache.keys().next().value);
  }
  return pending;
}

function Photo({ uuid, attach, onOpen, onShown }) {
  const t = useT();
  const [src, setSrc] = useState("");
  const [failed, setFailed] = useState(false);
  useEffect(() => {
    let live = true;
    loadMedia(uuid, attach).then((data) => live && setSrc(`data:image/jpeg;base64,${data}`), () => live && setFailed(true));
    return () => { live = false; };
  }, [uuid, attach.media]);

  const ratio = `${Number(attach.w) || 16} / ${Number(attach.h) || 9}`;
  if (failed) return <div className="flex items-center gap-1.5 opacity-70"><ImageOff className="size-3.5" />{t("Photo not available")}</div>;
  return src ? (
    <button type="button" className="block" onClick={() => onOpen(src)}>
      <img src={src} alt={t("Photo")} onLoad={onShown} className="max-h-56 w-48 rounded object-contain" style={{ aspectRatio: ratio }} />
    </button>
  ) : (
    <div className="flex w-48 items-center justify-center rounded bg-black/20" style={{ aspectRatio: ratio }}>
      <Loader2 className="size-4 animate-spin" />
    </div>
  );
}

const clock = (ms) => `${Math.floor(ms / 60000)}:${String(Math.floor(ms / 1000) % 60).padStart(2, "0")}`;

// Only one voice message plays at a time.
let stopPlaying = null;

function Voice({ uuid, attach, notify }) {
  const t = useT();
  const [state, setState] = useState("idle");
  const [progress, setProgress] = useState(0);
  const playing = useRef(null);

  const stop = () => {
    const current = playing.current;
    if (!current) return;
    playing.current = null;
    clearInterval(current.timer);
    current.context.close().catch(() => {});
    setState("idle");
    setProgress(0);
  };
  useEffect(() => stop, []);

  const toggle = async () => {
    if (playing.current) return stop();
    stopPlaying?.();
    setState("loading");
    try {
      const samples = decodeVoice(fromBase64(await loadMedia(uuid, attach)));
      const context = new AudioContext();
      const buffer = context.createBuffer(1, Math.max(1, samples.length), RATE);
      buffer.getChannelData(0).set(Float32Array.from(samples, (s) => s / 32768));
      const source = context.createBufferSource();
      source.buffer = buffer;
      source.connect(context.destination);
      source.onended = stop;
      const timer = setInterval(() => setProgress(Math.min(1, context.currentTime / buffer.duration)), 100);
      playing.current = { context, timer };
      stopPlaying = stop;
      source.start();
      setState("playing");
    } catch {
      setState("idle");
      notify?.(t("Voice message not available"), "error");
    }
  };

  return (
    <div className="flex w-44 items-center gap-2 py-0.5">
      <button type="button" onClick={toggle} title={state === "playing" ? t("Pause") : t("Play")} className="flex size-6 shrink-0 items-center justify-center rounded bg-black/20">
        {state === "loading" ? <Loader2 className="size-3 animate-spin" /> : state === "playing" ? <Pause className="size-3" /> : <Play className="size-3" />}
      </button>
      <div className="h-1 flex-1 overflow-hidden rounded bg-black/20">
        <div className="h-full bg-current" style={{ width: `${progress * 100}%` }} />
      </div>
      <span className="text-[10px] tabular-nums opacity-70">{clock(Number(attach.ms) || 0)}</span>
    </div>
  );
}

const DIMENSIONS = { "minecraft:overworld": "Overworld", "minecraft:the_nether": "Nether", "minecraft:the_end": "The End" };

function Location({ attach, notify }) {
  const t = useT();
  const coords = `${Math.trunc(attach.x || 0)} ${Math.trunc(attach.y || 0)} ${Math.trunc(attach.z || 0)}`;
  return (
    <button
      type="button"
      title={t("Copy coordinates")}
      className="flex items-center gap-2 text-left"
      onClick={() => { navigator.clipboard.writeText(coords); notify?.(t("Coordinates copied")); }}
    >
      <MapPin className="size-4 shrink-0" />
      <span>
        <span className="block font-medium tabular-nums">{coords}</span>
        <span className="block text-[10px] opacity-70">
          {t(DIMENSIONS[attach.dim] || "Other dimension")}{attach.server ? ` · ${attach.server}` : ""}
        </span>
      </span>
    </button>
  );
}

export function Attachment({ uuid, attach, onOpen, onShown, notify }) {
  if (attach.kind === "photo") return <Photo uuid={uuid} attach={attach} onOpen={onOpen} onShown={onShown} />;
  if (attach.kind === "voice") return <Voice uuid={uuid} attach={attach} notify={notify} />;
  if (attach.kind === "loc") return <Location attach={attach} notify={notify} />;
  return null;
}
