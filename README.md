# Craft Tracker

A small quality-of-life Fabric mod for Minecraft 26.4.x: look up any crafting recipe, pin it,
and keep a sidebar on screen that counts the ingredients you have, like `Cobblestone 3/4`.

## Using it

| Key | What it does |
| --- | --- |
| `J` | Open recipe search. Type to filter, click an item to see its recipe. |
| `H` | Show or hide the tracker sidebar. |

In the search screen:

- **Click** an item to see its ingredients and how many you have right now.
  The recipe is shown as a 3×3 crafting grid ("Any order" means shapeless).
- **Craftable now** narrows the list to things your inventory can make right now.
- **Sidebar: Left/Right** and **Size: Full/Compact** (bottom of the screen) move the sidebar and switch
  to a slimmer icons-and-counts version. Both are saved.
- **Track** pins it to the sidebar. **Stop tracking** removes it. Double-clicking an item tracks it too.
- **− / +** changes how many you want to make (hold **Shift** for bigger steps). Counts scale to match.
- **< / >** switches between recipes when an item has more than one.
- Ingredients like "Any Planks" accept any matching item, and the icon cycles through them.

Rows turn green once you have enough. The sidebar also appears beside your inventory, crafting tables, chests
and furnaces, so you can see what you're missing while you craft. Both keys can be changed under Options → Controls → Key Binds → Craft Tracker.

Your tracked item is saved in `config/crafttracker.json`, so it survives restarts and switching worlds.

### Singleplayer vs. servers

Minecraft no longer sends every recipe to players on a server, so:

- **Singleplayer, or hosting a LAN world:** every crafting recipe is searchable.
- **Someone else's server, or joining a LAN world:** only recipes you've unlocked in your recipe book show up.
  The mod only runs on your own computer, so it works on any server without installing anything there.

## Installing (Prism Launcher)

Works the same on Linux, macOS and Windows.

1. In Prism, make or edit an instance for Minecraft **26.4.1** with the **Fabric** loader.
2. Under **Mods → Download mods**, add **Fabric API**.
3. Download `craft-tracker-<version>.jar` from the [latest release](https://github.com/jed-richards/craft-tracker/releases/latest) and use **Mods → Add file**, or drop it into the instance's `mods` folder.

## Installing (official Minecraft Launcher, macOS)

Fabric has to be installed once before mods will load.

**1. Install Fabric**

1. Quit Minecraft and the Minecraft Launcher.
2. Download the installer from <https://fabricmc.net/use/> using **Download installer (Universal/.JAR)**.
   (With Homebrew you can instead run `brew install fabric-installer`.)
3. Open the `.jar`. If macOS says it can't verify it, go to **System Settings → Privacy & Security** and click
   **Open Anyway**. If it won't open at all, install Java first (Fabric's site links to a macOS Java guide).
4. Pick Minecraft **26.4.1**, leave **Create Profile** checked, and click **Install**.

**2. Add the mods**

1. Download **Fabric API** for 26.4.1 from <https://modrinth.com/mod/fabric-api>.
2. In Finder press **Cmd+Shift+G** and go to `~/Library/Application Support/minecraft/mods`
   (create the `mods` folder if it doesn't exist).
3. Download `craft-tracker-<version>.jar` from the [latest release](https://github.com/jed-richards/craft-tracker/releases/latest)
   and put it in that folder along with the Fabric API jar.

**3. Play**

Open the Minecraft Launcher, choose the **fabric-loader-26.4.1** profile from the dropdown next to Play, and click Play.

To update Craft Tracker later, replace its jar in the `mods` folder with the new one.

On Windows the steps are the same, except the mods folder is `%appdata%\.minecraft\mods`.

## Building

Needs a JDK 25 (e.g. Temurin 25). Everything else is downloaded by the Gradle wrapper.

```sh
./gradlew build          # mod jar ends up in build/libs/craft-tracker-<version>.jar
./gradlew runClient      # opens a test copy of Minecraft with the mod loaded
./gradlew runClientGameTest   # automated in-game test, saves screenshots
```

Screenshots from the automated test go to `build/run/clientGameTest/screenshots`. On a Linux machine with no
screen or GPU, run it as `xvfb-run ./gradlew runClientGameTest` with `_JAVA_OPTIONS=-Drenderpearl.vulkan.allowcpudevice=true`
so Minecraft accepts software rendering.

Every push to GitHub builds the jar (see the **Actions** tab). To publish a release, bump `version=` in
`gradle.properties`, commit, then tag and push:

```sh
git tag v0.2.0 && git push origin v0.2.0
```

GitHub then builds the jar and attaches it to a new release on the
[Releases page](https://github.com/jed-richards/craft-tracker/releases).

## Project layout

```
src/client/java/dev/jedrichards/crafttracker/
  CraftTrackerClient.java      entry point: key bindings, tick handler, HUD registration
  recipe/RecipeLookup.java     finds crafting recipes (built-in server or recipe book)
  recipe/CraftingRecipeInfo.java  result + ingredients, grouped into per-ingredient counts
  tracker/Tracker.java         what's tracked, live inventory counts, saving to config
  ui/RecipeSearchScreen.java   the J screen
  ui/TrackerHud.java           the sidebar
src/main/resources/            fabric.mod.json and English text
src/gametest/                  the automated in-game test
```

## Ideas for later

- Track more than one item at once
- Break a recipe down to raw materials (e.g. planks → logs)
- Furnace, smithing and stonecutter recipes
