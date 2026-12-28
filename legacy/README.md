# River for 1.8.9 and 1.16.x

Two small builds, separate from the main client (`../src`, Stonecutter, 1.21+), which is
written for much newer Minecraft. They share the menu, modules and HUD editor in
`common/`; each has a thin platform layer and a few mixins.

| Minecraft | Folder | Loader | Java |
| --- | --- | --- | --- |
| 1.8.9 | this one | Legacy Fabric | 8 |
| 1.16 to 1.16.5 | `mc116/` (one jar, built against 1.16.5) | Fabric | 8 |

    ./gradlew build              # build/release/clientcore-<River version>+1.8.9.jar
    ./gradlew -p mc116 build     # mc116/build/release/, one copy per 1.16 release

Gradle itself needs Java 17+. Neither build needs Fabric API or fabric-language-kotlin: the
Kotlin stdlib is inside the jar. Release workflows run both builds before
`launcher/scripts/prepare-windows-release.js`, which picks the jars up.

## Test without a visible window

    JAVA_TOOL_OPTIONS="-Driver.devshot=world" ./gradlew runClient
    JAVA_TOOL_OPTIONS="-Driver.devshot=world" ./gradlew -p mc116 runClient

`world` opens a test world, takes screenshots into `run/screenshots/`, prints
`[River] check PASS/FAIL` lines and quits. `title` stops at the title screen. Set
`soundCategory_master:0.0` in `run/options.txt`.

## In it

FPS, CPS, ping, server address, clock, coordinates, potion effects, armor, keystrokes,
toggle sprint, zoom, fullbright. Right Shift opens the menu.

Not ported: title screen, cosmetics, friends and presence, phone, waypoints and the other
modules of the main client.
