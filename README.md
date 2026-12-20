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
- Chambers Assistant
- City Assistant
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
- Lava Marker
- Loot Lens
- Manor Assistant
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

### Rocket Pilot: Area Scout

Install Xaero's World Map and Xaero's Minimap. In Rocket Pilot, select a flight
mode other than Ebounce and bind **Create Area** and **Start/Stop Scout** under
**Patterns**. With menus closed or Rocket Pilot's settings screen open, Create
Area saves the area and enables Rocket Pilot if needed. If auto-takeoff is
enabled, it also starts the normal takeoff sequence when appropriate. Create
Area does not start scouting or steer after takeoff: use Start/Stop Scout for
that. With Rocket Pilot enabled and menus closed, either shortcut selects Area
Scout and performs its action in one press, even from Manual. Select Area Scout
to configure the remaining scout options.

| Key | Action |
| --- | --- |
| `create-area` | Save the current position as the centre, replacing this Xaero map's previous area. |
| `clear-scout-outline` | Hide or restore the boundary and origin without deleting the area, stopping flight or hiding the current target. |
| `start-stop-scout` | Start from the saved area or stop steering and remove the markers. |
| `pause-key` | Release flight control temporarily, then resume the same scan. |
| `skip-scout-target` | Skip the current target for 60 seconds of active scouting. |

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

The origin is stored per Xaero world, dimension and subworld under
`config/tim/area-scout`. Terrain history comes from Xaero, not a separate
visited-chunk log. Rocket Pilot and Area Scout omit coordinates from chat;
Xaero map markers still show locations. Changing worlds stops scouting;
start it manually to resume.
Set `scout-completion-goal` from **1% to 100%** (default **100%**). The HUD
shows coverage alongside the goal. At 85%, scouting finishes once Xaero confirms
at least 2,125 of the 2,500 chunks, including previously mapped terrain.
Reaching the goal or pressing **Start/Stop Scout** during an active or paused
scan clears the markers and returns Rocket Pilot to **Manual** flight. Rocket Pilot
stays enabled, keeps the saved area and notifies you in chat. It does not automatically land.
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

- Minecraft **1.21.4, 1.21.5, 1.21.8, 1.21.11, or 26.1**
- Java **21 or newer** for 1.21.x; Java **25 or newer** for 26.1
- [Fabric Loader](https://fabricmc.net/use/installer/)
- [Meteor Client](https://meteorclient.com/) compatible with your Minecraft version
- **[Baritone](https://github.com/cabaletta/baritone/releases)** Fabric mod compatible with your Minecraft version, installed in your `mods` folder
- Tim addon JAR built for the same Minecraft version

## Installation

1. Download the latest release JAR from [Releases](https://github.com/rithsgit/HuntingUtilitiesBETA/releases) (or build from source — see below).
2. Make sure Fabric Loader, Meteor Client, and the Fabric version of Baritone are compatible with the same Minecraft version as the addon.
3. Place the Tim, Meteor Client, and **Baritone mod JARs** in your Minecraft `mods` folder. Baritone is required; the API JAR used to build Tim is not a substitute for the runtime mod.
   Tim relies on the Baritone API at runtime rather than requiring a specific Fabric mod ID.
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
ported to both source trees. Its `src/main` is shared across 26.x targets;
`src/version` contains the 26.1-specific compatibility code and mixin list.
26.4 is not supported until its dependencies and compatibility code are added.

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
  git clone https://github.com/rithsgit/HuntingUtilitiesBETA.git
  cd HuntingUtilitiesBETA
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

For 26.1, use Java 25 for Gradle and build the separate project. The Minecraft
version defaults to 26.1 and can also be selected explicitly:

```bash
bash versions/26.1/gradlew -p versions/26.1 build -Pminecraft_version=26.1
```

In Windows PowerShell:

```powershell
.\versions\26.1\gradlew.bat -p versions\26.1 build "-Pminecraft_version=26.1"
```

The 26.1 output is in `versions/26.1/build/libs`, with intermediate build
files isolated under `versions/26.1/build/targets/26.1`; 1.21.x outputs are in
`build/libs`. The 26.1 build uses the included Baritone 1.18.0 API JAR at
compile time, and still requires the compatible Baritone Fabric mod at runtime.
The 26.1 JAR has been confirmed to start, but its modules have not all been
verified in-game.

The Minecraft target is included in both the addon version and output JAR name
(for example, `tim-1.2+mc1.21.4.jar` and `tim-1.2+mc26.1.jar`), so builds
for different Minecraft versions remain distinct.
