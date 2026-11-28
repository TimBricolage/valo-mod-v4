# Valo Minimap (client-side Forge mod, Minecraft 1.20.1)

Goes ONLY in the players' own `mods` folder. NEVER on the server (Aternos works fine without it).

## Get the .jar (no software to install)
1. Create a free account on github.com, then **New repository** (name: valomap, Public).
2. In the empty repository click **uploading an existing file**, drag ALL the files of this folder
   (build.gradle, settings.gradle, gradle.properties, the `src` folder) and click **Commit changes**.
3. Hidden folders are often skipped by the upload: click **Add file > Create new file**, type the name
   `.github/workflows/build.yml` (typing the slashes creates the folders), paste the content of
   `WORKFLOW_TO_PASTE.txt`, click **Commit changes**.
4. Open the **Actions** tab. A "Build mod" run starts (about 5-10 min). When it has a green check, click it,
   scroll to **Artifacts**, download `valomap-mod`. The zip contains `valomap-1.2.0.jar`.
5. Put that jar in `.minecraft/mods` of every player (Forge 1.20.1). Nothing to do on the server.
If the run is red, click it and send the error log.

## Use
- Everything below only appears while a Valorant match is running and you are in a team.
- **Top bar**: your team (left) - score - timer - score - enemy team (right). Dead players' heads disappear.
  When the spike is planted the timer becomes a pulsing beacon. The spike carrier has a small beacon under his head.
- **Coins**: bottom-right (the datapack then stops using the actionbar for you).
- **Minimap** (top-left, round): attackers see the map as is, defenders see it turned by 180 degrees.
  Teammates green (you white), enemies red only while a teammate sees them, the dropped spike in cyan,
  the start-of-round barriers in yellow during the buy phase. `K` = show / hide, `L` = zoomed map that jumps when you reach its edge / whole map.
- **Plant / defuse**: hold left click with the spike (or the defuse stick) in hand. The mod turns it into Shift,
  which is what the datapack listens to (without the mod, just hold Shift).
- The mod tells the datapack it is installed by sending `/trigger valo_mod set 1` every 5 s during a match.
- Map pictures: `src/main/resources/assets/valomap/maps/<map>.png`, calibration in `MapDef.java`.

## Scoreboard (hold TAB)
Replaces the vanilla player list during a match. Your team on top (live coins, weapon, armor, spike carrier), the enemy
team below (K/D/A and the coins they had at the start of the round only). Middle band: score + how each round was won
(skull = kills, TNT = spike exploded, shears = defused, clock = time).
During the buy phase a "LAST ROUND" panel on the right shows the damage you dealt / took per enemy and who killed whom.
Weapon pictures: `assets/valomap/guns/`, weapon -> picture table in `Icons.java`.

## Shop
The shop (FancyMenu custom screen) is refused outside the buy phase of a match: "The shop is closed."
