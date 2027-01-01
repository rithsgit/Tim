# Tim - Trail Investigator Module

**Meteor Client addon** providing utilities focused on **stash hunting**, **base hunting**, and general survival/QoL on the 2b2t anarchy server (and similar environments).

Storage highlights from Tim's scanning modules are coordinated per frame. Confirmed
valuable loot takes precedence over secret or remembered containers, followed by
ordinary detections; ties use a fixed module order. Matching double-chest halves
share a highlight, and individual container beams are deduplicated separately.
Beams representing larger groups or structures remain independent.

## Modules

- Ahoy
- Baromine
- Detonova
- Dog Tag
- Dungeon Assistant
- Eight To One
- Elytra Assistant
- Gatekeeper
- Graveyard
- Groundwork
- Handhold
- Handmold
- Illumood
- Illushine
- Inspector Gadget
- Inventory101
- Landmark Assistant
- Lava Marker
- Loot Lens
- Manuscript
- Mendbot
- Mobanom
- Neighbourhood Watch
- Penpal
- Portal Maker
- Raidar
- Ringmaster
- Rocket Pilot
- Safety Net
- Server Healthcare System
- Sign Scanner
- Skipper
- Third Sight
- Threaturn
- Time Throttle
- Total Disposal
- Tunnelers
- Tweaker
- Waypearl

## HUDs

- Baromine
- Detonova
- Motance
- Portal Stock
- Chambers Assistant
- City Assistant
- Dungeon Assistant
- Dura Panel
- Eight To One
- End Assistant
- Gatekeeper
- Info Assistant
- Landmark Assistant
- Last Seen Player
- Loot Lens
- Neighbourhood Watch
- Position
- Rocket Pilot
- Second Life
- Server Report
- Statistics Information
- Time Throttle
- Timmy Icon
- Waypearl Messenger

### Landmark Assistant

Enable any combination of Trial Chambers, Ancient Cities, Woodland Mansions
and End Cities. **Edit Tracker** selects which settings you're editing without
changing which trackers run. Use shared defaults or customize highlights,
alerts and automation for each structure. Automatic chest and vault interaction
and drinking are opt-in.

Hold **Focus Nearest** to isolate the closest target. Choose the rows you want
in the Landmark Assistant HUD. **Discovery Waypoint** keeps one temporary Xaero
waypoint at the latest discovery. **Pause Area Scout** releases Rocket Pilot's
steering when you find a landmark. For End portals and gateways, use Gatekeeper.

### Dungeon Assistant: Player Activity

In the Overworld, enable **Activity Detection** and **Highlight Evidence** near
a recognized dungeon with a chest in range. Select **Full Path** or **Both**
to follow a route beyond its entrance. Tunnelers draws its own highlights
when Dungeon Assistant isn't displaying activity evidence.

Dungeon Assistant can preview nearby tunnels and holes that Tunnelers missed.
**Highlight Split Shafts** marks the edges of aligned vertical 1×1 shafts with
rings and connects them across cave openings with dashed lines. Set **Maximum
Split Gap** from 1 to 64 blocks (default 16). The guide stops at solid or
unknown blocks and does not bridge horizontal tunnels. Previews and connectors
do not increase activity scores or trigger loot automation.

### Inventory101: Shift-drag

Shift-click uses Minecraft's normal stack transfer. To move several stacks,
hold Shift and drag with the left mouse button. Each slot is processed once
per drag. Crossing into the other inventory won't send items back.

### Server Healthcare System: Auto Eat

Set **Hunger Loss** to the number of hunger points missing from 20. Auto Eat
checks your hunger when you join. **Eat Cooldown** starts after you finish a
meal. Disabling Auto Eat releases the Use key.

**Eat on Fire** needs an enchanted golden apple when you lack Fire Resistance.
An interrupted attempt is retried if protection is still needed. Enable
**Pause Baritone** to suspend a route while eating without cancelling it.

### Tweaker: Pathfinding

Choose **Surface** or **Ender Chest**, then press **Path (START/STOP)** to
start or cancel the route. Surface seeks exposed ground or the water's surface
in the Overworld. Ender Chest tries up to 16 loaded chests, nearest first,
and aims for a reachable block beside the chest.

Both routes suspend Safe Walk and support water recovery in the Overworld.
Changing **Allow Break/Placement** stops the route. Portal Maker waits until
you finish eating or drinking before placing blocks or lighting the portal.

### Waypearl Messenger

Run both clients on the **same computer under the same operating-system
account**. The messenger connects over loopback, not Wi-Fi or a VPN.
Enable Waypearl and **Messenger Enabled** on both clients.

1. **Assistant:** Join a world, whitelist the requester, save a unique password
   of 5–128 characters and start the assistant.
2. **Requester:** Enter the assistant's catchphrase and password, then connect.
   The catchphrase identifies the assistant. The client verifies the full TLS
   certificate fingerprint and saves the pairing locally after authentication.
3. **Both clients:** Enable **Quick Connect** to reconnect automatically when
   the assistant is ready. To reconnect manually with saved credentials,
   leave the password blank.

**Disconnect** pauses automatic reconnection until you connect manually,
toggle Quick Connect or reactivate Waypearl. **Forget Saved Pairing** removes
the saved requester login for that game folder. Keep `~/.tim/waypearl` private;
it stores pairing data outside Meteor profiles.

Use the Waypearl Messenger HUD to read the latest message. **Auto Pull**
processes direct requests from whitelisted players. Pearl tracking uses
nearby entities within the configured range, so keep the relevant columns
and pearls loaded.

### Rocket Pilot: Map Flights

Choose **Manual**, **Drunk**, **Grid**, **Circle**, **Sweep** or **Area Scout**
under **Patterns**. To fly to a point, enable **Show Map Options** and
right-click terrain in your current dimension in Xaero's World Map.

Rocket Pilot approaches the point in Manual using your auto-takeoff settings.
The default arrival radius is 30 blocks. Choose **Manual** to take over on
arrival, **Drunk**, **Grid** or **Circle** to start that pattern, or **Area
Scout** to scan one temporary area without replacing your saved queue.
Changing patterns cancels the approach. Map flights switch Ebounce to Normal.

Flight markers show the current destination on the map. Chat reports distance
without coordinates. Map flights are unavailable in the Nether. In the End,
enable Safety Net, select **End** or **Both**, and enable warnings, disconnect
or platform protection.

### Rocket Pilot: Area Scout

Install Xaero's World Map for coverage and optionally Xaero's Minimap for
waypoints. In Rocket Pilot, select a flight
mode other than Ebounce and bind **Create Area** and **Start/Stop Scout** under
**Patterns**. With menus closed or Rocket Pilot's settings screen open, Create
Area saves the area and enables Rocket Pilot if needed. If auto-takeoff is
enabled, it also starts the normal takeoff sequence when appropriate. Create
Area does not start scouting or steer after takeoff: use Start/Stop Scout for
that. With Rocket Pilot enabled and menus closed, either shortcut selects Area
Scout and performs its action in one press, even from Manual. Select Area Scout
to configure the remaining scout options.

Before creating the area, set `scout-queued-areas` to **0, 1 or 2** and choose
north, east, south or west with `scout-queue-direction`. Each additional area
shares an edge with the preceding one, with centers 800 blocks apart. Enable
`show-scout-queue` to preview the outlines and `color-scout-queue` to give
each waiting area a distinct color.

| Key | Action |
| --- | --- |
| `create-area` | Center the first area here and replace this Xaero map's saved queue. |
| `clear-scout-outline` | Hide or restore the boundary and origin without deleting the area, stopping flight or hiding the current target. |
| `start-stop-scout` | Start from the saved area or stop steering and remove the markers. |
| `pause-key` | Release flight control temporarily, then resume the same scan. |
| `skip-scout-target` | Skip the current target for 60 seconds of active scouting. |
| `skip-scout-area` | Advance to the next area, or return to Manual if this is the last one. |
| `clear-scout-queue` | Remove waiting areas without interrupting the current scan. |

Use `scout-outline-color` to set the boundary colour and opacity without
changing the origin or target markers. With Area Scout selected, Rocket Pilot
warns you and switches off if you enable it in the Nether or enter the Nether.
Other flight patterns are unaffected.

The fixed square spans **50 x 50 Minecraft chunks** (800 x 800 blocks, 2,500 chunks total).
Only chunks whose centres fall inside the square can be targeted. This limits
waypoints, not player movement or flight momentum. The map shows the boundary,
origin and current target. Enable waypoint display in Xaero for the temporary
Scout Target waypoint. Without a compatible Minimap, World Map highlights
still work and Rocket Pilot reports that the waypoint is unavailable.

Scout prioritizes nearby unmapped chunks, favors the current heading and
retargets when Xaero maps a target, without requiring a flyover. It waits for
pending map data rather than assuming an unloaded region is empty. A target
with no progress for 15 seconds is temporarily skipped. The Rocket Pilot HUD
status shows coverage; `+` indicates a lower bound while saved regions are
still being checked. Normal flight and collision settings apply while steering.

The queue and current area are saved per Xaero world, dimension and subworld under
`config/tim/area-scout`. Terrain history comes from Xaero, not a separate
visited-chunk log. Rocket Pilot and Area Scout omit coordinates from chat;
Xaero map markers still show locations. Changing worlds stops scouting;
press **Start/Stop Scout** to resume the saved queue.

Set `scout-completion-goal` from **1% to 100%** (default **100%**). The HUD
shows coverage, the goal and queue progress. At 85%, Rocket Pilot advances to
the next area once Xaero confirms at least 2,125 of the 2,500 chunks, including
previously mapped terrain. Enable `notify-scout-area` for completion messages.
Finishing the last area or pressing **Start/Stop Scout** during an active or
paused scan clears the markers and returns Rocket Pilot to **Manual** flight.
Rocket Pilot stays enabled and does not automatically land.
If Rocket Pilot is already disabled, **Start/Stop Scout** also switches the
selected flight pattern back to Manual without enabling the module.

**Frontier routing** (`scout-frontier`, on by default) favors the edges of
mapped terrain over isolated gaps. It samples loaded chunks in four directions
to adjust waypoint spacing, capped by effective view distance. The HUD shows
the estimated reach in chunks. Turn it off for the original nearby-gap routing.
Only Xaero map data counts towards coverage.

**Loading awareness** (`scout-loading-awareness`, on by default) spaces out
routine boosts after two seconds of missing chunks ahead or missing map data
under the player. It restores normal timing when data catches up. Takeoff,
collision boosts, slow flight and rapid descent retain their normal timing.

**Discovery pauses** are off by default. Enable individual triggers in Patterns
and run the corresponding detector:

- `pause-on-raidar`: confirmed stacked minecarts or newly tracked item frames.
- `pause-on-sign`: a new nonblank sign found by Sign Scanner.

These triggers work independently of detector chat messages. A discovery
releases control immediately, **not** a midair stop. Fly manually and press
`pause-key` when ready to resume.

### Keeping HUDs tidy

The Timmy Icon HUD displays Timmy from South Park, the namesake of the Tim
addon, using `assets/tim/textures/hud/timmy.png`. Its `icon-scale` and `opacity`
settings control the image's size and transparency. `padding-horizontal` and
`padding-vertical` independently add space around the image, and the optional
`background` setting adds a configurable color behind it.

To enable the optional HUD sound, add your OGG audio file as
`src/main/resources/assets/tim/sounds/timmy.ogg`. The Sound settings let you
choose a randomized seconds/minutes/hours interval or a daily in-game time, and
adjust volume. Settings are organized into Appearance, Blink, Angry, Sound,
Sound Schedule, and Day Dreamer groups. Sleep schedule mode plays the sound when
Timmy wakes after a configurable real-time or in-game-tick sleep duration.

The Timmy Icon HUD can also blink using a closed-eyes image at
`src/main/resources/assets/tim/textures/hud/timmy-blink.png`. Match its aspect
ratio to the regular `timmy.png`; the Blink settings control the random interval
and blink duration.

When Timmy's sound plays, the HUD briefly displays the transparent
`timmy-shout.png` image from the same folder.

Angry expressions use the transparent `timmy-angry-one.png` image in the same
folder. The Angry settings let you set random appearance intervals and display
duration, and enable angry expressions when damage interrupts Sleep Mode.

The optional Day Dreamer settings play `timmy-day-dreamer.ogg` after a
configurable period without keyboard or mouse input. Timmy alternates between
the two daydream frames until the sound finishes. Input stops the sequence
immediately, and it plays only once until there is new activity. The idle timer
runs only while Minecraft is focused and the HUD is active.

## Requirements

- Minecraft Java Edition **1.21.4, 1.21.5, 1.21.8, 1.21.11, 26.1 or 26.4**
- Java **21 or newer** for 1.21.x; Java **25 or newer** for 26.x
- [Fabric Loader](https://fabricmc.net/use/installer/) (0.20.1 or newer for 26.4)
- [Meteor Client](https://meteorclient.com/) compatible with your Minecraft version
- [Baritone](https://github.com/cabaletta/baritone/releases) for Fabric: required on 1.21.x, optional on 26.x
- Tim addon JAR matching your exact Minecraft version. The 26.4 JAR is not for 26.4.1.

On 26.x, Baromine, its HUD, Inspector Gadget and Portal Maker require a
compatible Baritone installation. Tweaker routes, Auto Eat's Baritone pause
and Ebounce's Obstacle Passer also depend on it. If no compatible build is
available, leave Baritone out rather than installing a build for another Minecraft version.

## Installation

1. Download the matching Tim JAR from [Releases](https://github.com/rithsgit/Tim/releases) or [build from source](#building-from-source).
2. Install Fabric Loader for your Minecraft version and download the matching Meteor Client.
3. Place Tim, Meteor Client and any required or optional mods in your instance's `mods` folder. The Baritone API JAR used to compile Tim is not a runtime mod.
4. Launch Minecraft using the Fabric profile.
5. Open Meteor's GUI (default key: `Right Shift`) and find the modules under the **Tim** category.

### Settings across Minecraft versions

Tim hides saved item, block, and entity selections that are unavailable in the
running version and retains them for a later return to a compatible version.
Resetting a setting removes its hidden selections. If an unavailable selection
is the sole item or block for a setting, its module cannot be enabled until you
select a replacement; doing so replaces the original saved selection.

## Building from Source

This project uses Gradle and supports building a separate addon JAR for each supported Minecraft version.
Each target compiles against the corresponding Meteor Client snapshot, so use a
matching Meteor version at runtime. The 26.x project uses a separate Mojang-named
source tree and Gradle wrapper; changes to shared features may need to be
ported to both source trees. In `versions/26.x`, `src/main` and `src/version`
are shared by both targets. `src/26.1` and `src/26.4` contain target-specific
adapters, mixins and resources. Both Gradle projects use the repository's
`src/shared/java` and `src/test/java`.

### Source layout

Modules are grouped by feature under `com.example.addon.modules`: `inventory`,
`movement`, `exploration`, `safety`, `visual`, and `utility`. Dedicated
commands use matching feature packages under `com.example.addon.commands`.
Feature-specific utilities are grouped under `com.example.addon.utils` into
`inventory`, `movement`, and `waypearl`; general and version-compatibility
utilities remain in the parent package. Shared HUDs, mixins, and resources
remain in their existing locations. The same package layout is used in both
version trees; keep version-specific counterparts in sync when changing a
feature. Dungeon activity detection and scoring are shared by both builds
under `src/shared/java/com/example/addon/utils/exploration`.

### Setup

- Clone the repo:  
  ```bash
  git clone https://github.com/rithsgit/Tim.git
  cd Tim
  ```

### Build

Use Java 21 and select a 1.21.x Minecraft target at build time:

```bash
./gradlew build -Pminecraft_version=1.21.4
./gradlew build -Pminecraft_version=1.21.5
./gradlew build -Pminecraft_version=1.21.8
./gradlew build -Pminecraft_version=1.21.11
```

In Windows PowerShell, quote the property to pass the entire version:

```powershell
.\gradlew.bat build "-Pminecraft_version=1.21.11"
```

For 26.x, use Java 25 and run the matching command from the repository root.
The 26.x wrapper defaults to 26.1 if you omit the version property.

```bash
bash versions/26.x/gradlew -p versions/26.x build -Pminecraft_version=26.1
bash versions/26.x/gradlew -p versions/26.x build -Pminecraft_version=26.4
```

In Windows PowerShell:

```powershell
.\versions\26.x\gradlew.bat -p versions\26.x build "-Pminecraft_version=26.1"
.\versions\26.x\gradlew.bat -p versions\26.x build "-Pminecraft_version=26.4"
```

The 26.x JARs are in `versions/26.x/build/libs`, with intermediate files
isolated under `versions/26.x/build/targets/<version>`. The 1.21.x JARs
are in `build/libs`.

The Minecraft target is included in both the addon version and output JAR name
(for example, `tim-1.3+mc1.21.4.jar` and `tim-1.3+mc26.4.jar`), so builds
for different Minecraft versions remain distinct.
