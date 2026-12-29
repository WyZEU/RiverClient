import React, { useEffect, useState } from "react";
import { Ban, Check, Loader2 } from "lucide-react";
import { api } from "../lib/useStatus";
import { cn } from "../lib/utils";
import { CapeFront } from "./skin-art";
import { useT } from "../i18n/context.jsx";

// The River Plus store is live: the Plus capes and "Get River Plus" show to everyone.
const PLUS_LAUNCHED = true;

// Painted 1024x512 capes: scaled smoothly, the pixel-art ones stay crisp.
const HD_CAPES = new Set(["river", "sunset", "galaxy", "plus", "gilded", "royal", "prism", "fox", "booster"]);

function CapeCard({ label, note, active, disabled, onClick, children }) {
  return (
    <button
      type="button"
      disabled={disabled}
      onClick={onClick}
      className={cn(
        "relative flex flex-col items-center gap-2 rounded-lg border bg-card px-3 py-3 transition-colors disabled:opacity-60",
        active ? "border-primary" : "border-border/60 hover:border-border"
      )}
    >
      {active ? <Check className="absolute right-2 top-2 size-3.5 text-primary" /> : null}
      <div className="flex h-24 items-center justify-center">{children}</div>
      <span className="truncate text-xs font-semibold">{label}</span>
      {note ? <span className="-mt-1 text-[11px] font-semibold text-plus">{note}</span> : null}
    </button>
  );
}

/**
 * River's own capes, the same ones as the in-game Cosmetics screen. They live in each
 * instance's River profile, so a change here is written to every instance that has one; a game
 * that is open picks it up by itself.
 */
export function RiverCosmetics({ notify }) {
  const t = useT();
  const [state, setState] = useState(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    let alive = true;
    api()?.getRiverCosmetics?.()
      .then((res) => { if (alive) setState(res || { ok: false }); })
      .catch(() => { if (alive) setState({ ok: false }); });
    return () => { alive = false; };
  }, []);

  const save = async (patch) => {
    setBusy(true);
    try {
      const res = await api()?.setRiverCosmetics?.(patch);
      if (!res || res.ok === false) notify?.(res?.message || t("Could not save that."), "error");
      else setState((current) => ({ ...current, ...patch }));
    } catch (e) {
      notify?.(String(e?.message || e), "error");
    } finally {
      setBusy(false);
    }
  };

  if (!state) {
    return <div className="flex h-40 items-center justify-center"><Loader2 className="size-4 animate-spin text-muted-foreground" /></div>;
  }
  if (state.ok === false) {
    return <p className="py-10 text-center text-xs text-muted-foreground">{state.message || t("Could not load cosmetics.")}</p>;
  }
  if (!state.hasProfile) {
    return <p className="py-10 text-center text-xs text-muted-foreground">{t("Play a River instance once to use cosmetics.")}</p>;
  }

  const openPlus = () =>
    api()?.openExternal?.(`https://riverclient.xyz/plus/${state.playerName ? `?name=${encodeURIComponent(state.playerName)}` : ""}`);
  const offerPlus = PLUS_LAUNCHED && !state.plus;

  return (
    <div className="space-y-4">
      {/* With Plus the extra capes below are simply there; this says where they came
          from, in one line, without a panel or a picture. */}
      {state.plus ? (
        <div className="flex items-center gap-2 text-[11px] font-semibold text-plus">
          <img src="../assets/river-plus-logo.png" alt="" className="size-4 shrink-0 object-contain" draggable={false} />
          {t("River Plus is active on this account.")}
        </div>
      ) : null}
      <div className="grid grid-cols-[repeat(auto-fill,minmax(120px,1fr))] gap-3">
        <CapeCard label={t("No cape")} active={!state.capeStyle} disabled={busy} onClick={() => save({ capeStyle: "" })}>
          <Ban className="size-8 text-muted-foreground" />
        </CapeCard>
        {state.capes.map((cape) => (
          <CapeCard key={cape.id} label={cape.label} active={state.capeStyle === cape.id} disabled={busy} onClick={() => save({ capeStyle: cape.id })}>
            <CapeFront src={`../assets/capes/${cape.id}.png`} scale={6} smooth={HD_CAPES.has(cape.id)} />
          </CapeCard>
        ))}
        {offerPlus ? (state.plusCapes || []).map((cape) => (
          <CapeCard key={cape.id} label={cape.label} note={t("River Plus")} onClick={openPlus}>
            <CapeFront src={`../assets/capes/${cape.id}.png`} scale={6} smooth={HD_CAPES.has(cape.id)} />
          </CapeCard>
        )) : null}
      </div>
      <p className="text-[11px] text-muted-foreground">{t("Capes from a code are redeemed in game, in Cosmetics.")}</p>
      {offerPlus ? (
        <button type="button" onClick={openPlus} className="text-[11px] font-semibold text-plus hover:underline">
          {t("Get River Plus for the animated Plus capes")}
        </button>
      ) : null}
    </div>
  );
}
