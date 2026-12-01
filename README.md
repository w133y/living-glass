# Residuum

Client-side Fabric and NeoForge mod: **the world remembers what happened in it.** Windows fog and frost over in the cold, explosions blacken what they tear open, arrows crack the glass they hit, and you leave footprints in the snow behind you. *Formerly Living Glass. Snow on walls and ledges and hoarfrost have moved to a mod of their own, Winter Coat.*

No new blocks and no server install. Works on any server.

| | |
|---|---|
| ![Windows fog and frost over](media/features/windows.gif) | ![Footprints](media/features/footprints.gif) |
| ![Cracked glass](media/features/cracks.gif) | ![Explosion soot](media/features/soot.gif) |
| ![Fireflies](media/features/fireflies.gif) | ![Trampled grass](media/features/grass.gif) |

All recorded with Iris and Complementary Reimagined.

## Features

- **Condensation:** a warm room in a cold biome fogs its windows, densest along the frame and at the bottom, warm in lamplight. Thick fog gathers into drops that run down and wipe a trail through it.
- **Frost:** below freezing, feathery crystals creep in from the frame.
- **Outside ice:** during snowfall, and slowly on freezing nights, feathery frost grows on the outside of the window from a little bank of snow at the bottom.
- **Torch soot:** a torch smudges the underside of the block above it with soot.
- **Tumbleweeds:** now and then a tumbleweed rolls across a desert or badlands, casting a shadow and kicking up dust where it lands; a hit breaks it up.
- **Trampled grass:** grass and ferns you walk through are pushed aside to either side of your way, and spring back up half a second after you.
- **Footprints:** players and mobs leave footprints in snow and sand that fade after a while; fresh out of the water, feet leave wet prints on any ground that dry up in a few seconds.
- **Fireflies:** on mild, dry nights, specks of light glow and drift over grass and flowers, away from torches. Open eyeblossoms have bright orange ones, and glow berries in caves yellow ones.
- **Ants and ladybugs:** tiny ants and ladybugs crawl on the ground in woods and among flowers and bushes, never on bare grassland; ants sometimes in a file, and both run from your feet.
- **Cracked glass:** an arrow or trident that sticks in glass cracks it, seen from both sides; in other blocks it leaves a hole.
- **Steam:** water heated by lava or magma nearby gives off wisps of steam.
- **Roof windows:** glass in a roof or ceiling over a room fogs and frosts underneath and gathers ice and dust on top.
- **Desert dust:** in deserts, a barely visible film of sandy dust covers the outside of windows, with a deposit along the bottom whose edge rises in sharp drifts, a little more at night. Red in badlands.
- **Ash:** fire leaves a black scorch on the block it burns on and soot on the blocks around it, which fades after the fire is out.
- **Snowball marks:** a thrown snowball leaves a splat wherever it hits for about 20 seconds.
- **Explosion soot:** TNT, creepers, end crystals, beds and other explosions blacken the crater they leave and the blocks around it in sight of the blast. Wind charges leave nothing.
- **Lightning scorch:** a strike leaves a burn mark with glowing embers on the ground around it, fading after a few minutes. On sand it melts into glass. A lightning rod it strikes crackles with little bolts for a while.
- **Raindrops:** drops run down glass exposed to rain and land on its top; in a snowfall, flakes stick to it. Glass under a roof stays dry.
- **Breath:** lean close to a cold window and your breath leaves a patch where you look.
- **Wipe:** right-click the glass with an empty hand to clear a spot. It slowly fogs up again.

Large windows act as one surface, round corners of glass too. Glass panes and stained glass are supported too, and so is glass from other mods: whatever they list under the `c:glass_blocks` or `c:glass_panes` tags, or a pane or see-through block with "glass" in its name.

Warmth comes from lit furnaces, campfires, fire, lava, torches and players in the room. Cold depends on the biome, altitude, night and rain.

## Requirements

- Minecraft 1.21.9 – 26.3
- Fabric Loader and Fabric API, or NeoForge (26.3)
- [Mod Menu](https://modrinth.com/mod/modmenu) (optional, opens the settings from the mod list)

## Settings

Five pages, by effect, and a **Textures** tab with an editor for every texture of the mod (and of Winter Coat, when it is installed): draw with pen, eraser and fill, pick colours, see it in the world and a preview at once; frost, condensation and outside ice are drawn once and their frames and stages worked out. Your textures go into a resource pack of their own, switched with **Custom assets**, and save with the settings as presets or export as resource packs (`assets/residuum` next to `assets/minecraft`), which import back in part or whole. The pages: Windows, Marks, World, Climate and Performance, each effect's switch with what tunes it, and a search box over them; before them ready-made presets (Subtle, Standard, Maximum, Low-end PC) and copying or pasting settings as one line of text, after them the settings changed from the defaults. Undo or Ctrl+Z takes changes back one by one, and Shift shows a setting's default in the preview. Every setting says what it does under its name, shows a reset arrow when changed, and has a live preview beside the list: a little window, wall, ceiling or field drawn with the mod's own textures that shows what the setting under the mouse (or picked with the keyboard) does as the settings stand, timings played ten times faster or more, so each build-up takes a few seconds; climate and performance settings get a diagram worked out from their values. Mod Menu opens this screen. With **Sodium** 0.8 or later (Minecraft 1.21.11 and up), Sodium's own video settings get a short Residuum page of the main switches, next to Sodium and Iris, and an **All settings** page that opens the full screen. Settings are saved to `config/residuum.json` (moved over by itself from `config/livingglass.json`).

There are keybinds to toggle the mod and a debug view, both unbound by default.

## Compatibility

- **Sodium:** works. Effects are an overlay; only trampled grass changes block models, through the Fabric Renderer API that Sodium supports, and only the chunk section of a plant that bends or rises is rebuilt.
- **Iris shaders:** no crash expected, but effects may look different.
- **Connected glass resource packs:** effects still line up.
- **Weather Glass, Interactive Foliage, Soft Imprints:** each draws something Residuum does too (weather on windows, bending grass, footprints). While one is installed, Residuum leaves that effect to it; a "Leave ... to" switch in the settings turns Residuum's own back on.
- **Winter Coat:** made to go with Residuum. Its snow masks show in Residuum's texture editor, and Residuum's footprints are pressed into its snow (caps on fences, snow among layers, virtual snow) while Winter Coat leaves its own footprints off. Each works without the other.
- **Glass and panes from other mods:** found by the `c:glass_blocks` and `c:glass_panes` tags, or by "glass" in the name of a pane or see-through block; an addon can add any others (see below).

## Addons

Another mod can work with Residuum through one class, `com.w1z4r_d.residuum.api.ResiduumApi`. Everything in it is static and can be called from client code at any time, before or after Residuum has started.

| Method | What it does |
|---|---|
| `addTextures(namespace, folder, title)` | Shows the PNGs in `namespace:folder` in the texture editor under `title`, to redraw and to take along in presets and exported packs. Folders named by a number inside it (`32/`, `64/`) travel with them in packs. |
| `addSnowSurface((level, x, y, z) -> top)` | Lets players and mobs leave Residuum's footprints in snow your mod draws. Return the world height of the snow's top at x, z at or just under y, or `Double.NaN` where there is none. |
| `addGlass(state -> boolean)` | Counts more blocks as glass for fog, frost, ice, raindrops and cracks. |
| `isOn(settingKey)` | Whether a Residuum effect is on now, by its setting's key (`"footprints"`, `"fireflies"`, `"condensation"`...), the master switch included. False where Residuum leaves the effect to another mod. |
| `VERSION` | Raised when something is added. Nothing is ever taken away or changes meaning. |

**With Residuum as a dependency.** Call the API from a class of its own that only runs when Residuum is installed, so your mod still loads without it:

```java
// in your client initializer
if (FabricLoader.getInstance().isModLoaded("residuum")) {
    ResiduumBridge.init();
}

// ResiduumBridge.java: the only class that touches Residuum
final class ResiduumBridge {
    static void init() {
        ResiduumApi.addTextures("mymod", "textures/effects/", "My Mod");
        ResiduumApi.addSnowSurface((level, x, y, z) -> MySnow.topAt(level, x, y, z));
        ResiduumApi.addGlass(state -> state.is(MyBlocks.CRYSTAL_PANE));
    }
}
```

Build against Residuum without bundling it, for example `modCompileOnly` on its jar.

**Without depending on it at all.** Winter Coat links this way: by reflection, so it builds and runs with no Residuum anywhere. The functional interface `ResiduumApi$SnowSurface` is made with `java.lang.reflect.Proxy`:

```java
Class<?> api = Class.forName("com.w1z4r_d.residuum.api.ResiduumApi");
api.getMethod("addTextures", String.class, String.class, String.class)
        .invoke(null, "mymod", "textures/effects/", "My Mod");
MethodHandle isOn = MethodHandles.publicLookup()
        .findStatic(api, "isOn", MethodType.methodType(boolean.class, String.class));
boolean residuumDrawsPrints = (boolean) isOn.invokeExact("footprints");
```

See `compat/ResiduumLink.java` in Winter Coat for the whole of it, the snow surface included.

**Without any code.** Textures: a resource pack with `assets/residuum/textures/overlay/` overrides Residuum's own, and the texture editor makes and exports such packs. Settings: a pack can carry `assets/residuum/settings.json`, the same line of JSON the settings screen copies to share them; the editor's Packs screen imports it. Glass: in singleplayer and on servers that load the datapack, the block tag `residuum:affected_glass` adds blocks too.

## Building

```
gradlew build -PmcVersion=26.3   # one version, see versions/
build-all.bat                    # every version into out/
gradlew -p neoforge build        # NeoForge 26.3
```

## License

MIT
