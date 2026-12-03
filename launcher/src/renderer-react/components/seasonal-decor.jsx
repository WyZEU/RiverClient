import React from "react";

/*
 * A season in the launcher, made from the same art as the game's title screen (assets/season).
 *
 * Halloween (Classic layout only): shadow bats crossing the top now and then, silk cobwebs in
 * the corners, and a jack o'lantern above the settings cog whose candle flickers. Modern puts
 * Halloween inside its cards instead (components/modern-season.jsx).
 *
 * Christmas is drawn over the whole window in both layouts: snow falling the full height and a
 * string of lights across the top. The cards carry the rest (a tree and a candy cane on the
 * ground, snow banked along the bottom), also from modern-season.jsx. All of it sits
 * behind clicks, and the motion stops for anyone who asked for less of it.
 */

/** A stable 0..1 from a flake and a channel, so every flake keeps its own look between renders. */
function rand(i, k) {
  const x = Math.sin((i + 1) * 12.9898 + k * 78.233) * 43758.5453;
  return x - Math.floor(x);
}

const FLAKES = Array.from({ length: 84 }, (_, i) => {
  const star = rand(i, 7) < 0.14;
  return {
    left: rand(i, 1) * 100,
    size: star ? 14 : 2 + Math.round(rand(i, 2) * 3),
    star,
    duration: 11 + rand(i, 3) * 14,
    delay: -rand(i, 4) * 25,
    sway: 10 + rand(i, 5) * 30,
    opacity: star ? 0.7 : 0.4 + rand(i, 6) * 0.55,
  };
});

function Snowfall() {
  return (
    <div className="xm-snow">
      {FLAKES.map((f, i) => (
        <i
          key={i}
          className={f.star ? "xm-flake xm-star" : "xm-flake"}
          style={{
            left: `${f.left}%`,
            "--s": `${f.size}px`,
            "--d": `${f.duration}s`,
            "--delay": `${f.delay}s`,
            "--sway": `${f.sway}px`,
            "--o": f.opacity,
          }}
        />
      ))}
    </div>
  );
}

export function SeasonalDecor({ season, view, modern = false }) {
  if (!season) return null;

  if (season.id === "christmas") {
    return (
      <div className="season-decor" aria-hidden="true">
        <Snowfall />
        <div className="xm-lights" />
      </div>
    );
  }

  // Modern puts its Halloween inside the cards instead (components/modern-season.jsx).
  if (season.id !== "halloween" || modern) return null;
  // Home has the friends panel down its right side, so its web hangs in the corner of the
  // main column; every other page uses the full width and the web goes in the real corner.
  return (
    <div className={`season-decor ${view === "home" ? "season-home" : "season-wide"}`} aria-hidden="true">
      <img src="../assets/season/web_left.png" alt="" className="season-web season-web-left" draggable={false} />
      <img src="../assets/season/web_right.png" alt="" className="season-web season-web-right" draggable={false} />
      <div className="season-bat season-bat-a" />
      <div className="season-bat season-bat-b" />
      <div className="season-bat season-bat-c" />
      <div className="season-pumpkin">
        <span className="season-pumpkin-glow" />
        <img src="../assets/season/pumpkin.png" alt="" draggable={false} />
        <img src="../assets/season/pumpkin_light.png" alt="" className="season-pumpkin-light" draggable={false} />
      </div>
    </div>
  );
}
