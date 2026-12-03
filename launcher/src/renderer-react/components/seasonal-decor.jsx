import React from "react";

/*
 * A season in the launcher, made from the same art as the game's title screen (assets/season).
 *
 * Halloween: shadow bats crossing the top now and then, silk cobwebs in the corners, and a
 * jack o'lantern above the settings cog whose candle flickers. Christmas: snow coming down
 * the window, a pine garland in the corners and a candy cane on the rail. All of it sits
 * behind clicks, and the motion stops for anyone who asked for less of it.
 */
export function SeasonalDecor({ season, view, modern = false }) {
  // Modern puts its season inside the cards instead (components/modern-season.jsx).
  if (!season || modern) return null;
  // Home has the friends panel down its right side, so its corner art hangs in the corner of
  // the main column; every other page uses the full width and it goes in the real corner.
  const place = `season-decor ${view === "home" ? "season-home" : "season-wide"}`;

  if (season.id === "christmas") {
    return (
      <div className={place} aria-hidden="true">
        <img src="../assets/season/garland_left.png" alt="" className="season-garland season-garland-left" draggable={false} />
        <img src="../assets/season/garland_right.png" alt="" className="season-garland season-garland-right" draggable={false} />
        {[1, 2, 3, 4, 5, 6].map((n) => (
          <span key={n} className={`season-snow season-snow-${n} ${["", "season-snow-b", "season-snow-c"][n % 3]}`} />
        ))}
        <div className="season-candy">
          <span className="season-candy-glow" />
          <img src="../assets/season/candy_cane.png" alt="" draggable={false} />
        </div>
      </div>
    );
  }

  if (season.id !== "halloween") return null;
  return (
    <div className={place} aria-hidden="true">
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
