# Residuum

**The world remembers what happened in it.** Windows fog and frost over in the cold, explosions blacken what they tear open, arrows crack the glass they hit, and you leave footprints behind you, in snow, in sand, and wet ones fresh out of the water.

Client-side only. No new blocks, no items, no crafting. Works on any server, in any world, with vanilla textures and with resource packs, and every texture can be redrawn in the game.

*Residuum was called Living Glass; your settings carry over. Snow on walls and ledges and hoarfrost now live in a mod of their own, [Winter Coat](https://github.com/w133y/winter-coat), made to go with this one.*

---

## ❄️ Weather on your windows

Every pane of glass in the world, other mods' glass too, reacts to the weather outside and the warmth inside.

![Windows fog and frost over](https://raw.githubusercontent.com/w133y/living-glass/main/media/features/windows.gif)

- **Condensation:** a warm room in a cold biome fogs its windows, thickest along the frame and at the bottom. Thick fog gathers into drops that run down and wipe a trail through it.
- **Frost:** below freezing, feathery crystals creep in from the frame.
- **Outside ice:** in a snowfall, and slowly on freezing nights, ice grows up the outside of the glass.
- **Raindrops:** drops run down glass out in the rain; in a snowfall, flakes stick to it.
- **Desert dust:** in deserts a faint film of sand settles on the glass, with drifts along the bottom. Red in badlands.
- **Breath and wipe:** lean close to a cold window and your breath fogs it; right-click with an empty hand to wipe a spot clear.
- **Roof windows:** glass in a roof fogs and frosts underneath and gathers ice and dust on top.

Warmth comes from lit furnaces, campfires, fire, lava, torches and players in the room. Cold depends on the biome, altitude, night and rain.

## 👣 Traces of you

![Footprints](https://raw.githubusercontent.com/w133y/living-glass/main/media/features/footprints.gif)

- **Footprints:** players and mobs press their prints into snow and sand, boots from people and paws from animals, and they fade behind you. Fresh out of the water, your feet leave wet prints on any ground that dry up in a few seconds.
- **Trampled grass:** grass and ferns you walk through are pushed aside, and spring back up half a second after you.

![Trampled grass](https://raw.githubusercontent.com/w133y/living-glass/main/media/features/grass.gif)

## 💥 Marks of what happened

![Cracked glass](https://raw.githubusercontent.com/w133y/living-glass/main/media/features/cracks.gif)

- **Cracked glass:** an arrow or trident that sticks in glass cracks it, a web you can see from both sides. In other blocks it leaves a small hole.
- **Explosion soot:** TNT, creepers, end crystals and beds blacken the crater they leave and the walls round it.
- **Ash:** fire chars the block it burns on and leaves soot on the blocks around it.
- **Torch soot:** a torch smudges the underside of the block above it.
- **Lightning scorch:** a strike leaves a burn mark with glowing embers; on sand it melts into glass.
- **Snowball splats** on blocks and on raised shields, and **axe gashes** on a shield knocked aside.

![Explosion soot](https://raw.githubusercontent.com/w133y/living-glass/main/media/features/soot.gif)

## 🌙 Life in the world

![Fireflies](https://raw.githubusercontent.com/w133y/living-glass/main/media/features/fireflies.gif)

- **Fireflies:** on mild, dry nights they glow and drift over grass and flowers, away from torches: green-blue in cool biomes, amber in hot ones. Open eyeblossoms have bright orange ones, and glow berries in caves yellow ones of their own colour.
- **Ants and ladybugs:** tiny ants and ladybugs crawl over the ground, trunks and walls in woods and among flowers, never out on bare grassland. Ants sometimes walk in a file, and both run from your feet.
- **Tumbleweeds** roll across deserts and badlands in a gusty wind, bobbing on their lumps and kicking up dust.
- **Steam** rises from water warmed by lava or magma nearby.

---

## ⚙️ Settings

A full settings screen, opened from Mod Menu or from Sodium's video settings:

- **Every effect can be switched off** and tuned: how much, how fast it comes and goes, how far it reaches.
- **A live preview** beside every setting shows what it does, drawn with the mod's own textures.
- **Presets:** Subtle, Standard, Maximum and Low-end PC, one click each.
- **Search, undo (Ctrl+Z), a list of what you changed,** and Shift to see a setting's default.
- **Share your settings** as one line of text.

## 🎨 Texture editor

The **Textures** tab redraws any of the mod's textures, and Winter Coat's, right in the game: pen, eraser, fill, colour picker, undo, and a live preview of the effect. Frost, condensation and ice are drawn once, and their frames and stages are worked out for you. Your textures go into a resource pack of their own, switched with **Custom assets**, and save together with your settings as presets or as a resource pack to share. Packs import back whole or in part.

## 🔧 Compatibility

- **Minecraft 1.21.9 to 26.3**, Fabric Loader and Fabric API; **NeoForge** for 26.3.
- **Sodium** and **Iris shaders:** work. All of the GIFs above are recorded with Complementary Reimagined.
- **Weather Glass, Interactive Foliage, Soft Imprints:** if one is installed, Residuum leaves that effect to it. A switch in the settings takes it back.
- Connected-glass resource packs: effects follow them.
- **Glass from other mods** (Medieval Glass, Connected Glass, Macaw's Windows' mosaic glass and others) fogs and frosts like vanilla glass.
- **Winter Coat:** Residuum's footprints sink into its snow, and its snow textures can be redrawn in Residuum's texture editor.
- **Addons:** other mods can add textures to the editor, snow for footprints and blocks that count as glass through a small API; see the README on GitHub.

## 📋 Every feature at a glance

Every feature of the mod in one place, grouped as above. For each one: where and when it shows up in the world, how long it takes to appear and go away with the default settings, and what you can change about it in the settings. All of them are on by default, and each can be switched off on its own.

### ❄️ Windows

| Feature | Where and when you see it | How long it lasts (default) | What you can change |
|---|---|---|---|
| Condensation | Inside windows of a warm room in a cold place | Fogs over in 40 s, clears in 25 s | Strength, build-up, clearing |
| Breath on glass | Leaning close to a cold window | A few seconds | On / off |
| Wiping | Right-click glass with an empty hand | Fogs again at the fog's pace | On / off |
| Frost | Inside windows, below freezing | Creeps in over 90 s, melts in 30 s | Build-up, melting |
| Outside ice | Outside of the glass in snowfall and on freezing nights | Grows over 3 min, 90 s on fogged glass | Build-up for both |
| Raindrops and snowflakes | Glass out in rain or snow | Dries in 20 s | Drying |
| Desert dust | Glass in deserts and badlands | Settles over 6 min | Strength, build-up |
| Roof windows | Glass in a roof | Like the windows | On / off |
| Stained glass tint | Fog on stained glass takes its color | Always | On / off |

### 👣 Traces of you

| Feature | Where and when you see it | How long it lasts (default) | What you can change |
|---|---|---|---|
| Footprints | Players and mobs on snow and sand; out of the water, on any ground | Fade in 60 s; wet ones dry in 6 s | Mobs' prints, wet prints, fading |
| Trampled grass | Grass and ferns you walk through | Springs back in half a second | On / off |

### 💥 Marks

| Feature | Where and when you see it | How long it lasts (default) | What you can change |
|---|---|---|---|
| Cracked glass | An arrow or trident stuck in glass | 3 min | Fading |
| Arrow holes | An arrow or trident stuck in any other block | Stays after it is pulled out, then fades | On / off |
| Explosion soot | Crater and walls round a blast | 4 min | Fading |
| Ash | The block fire burned on, soot around it | Fades in 2 min | Build-up, side soot, fading |
| Torch soot | Underside of the block above a torch | Builds while it burns, fades once it is gone | On / off |
| Lightning scorch | Where lightning strikes; sand melts to glass | 3 min | Fading |
| Snowball splats | Blocks and raised shields | 20 s | Fading |
| Shield gashes | A shield knocked aside by an axe | Fades as the shield comes back | On / off |

### 🌙 Life in the world

| Feature | Where and when you see it | How long it lasts (default) | What you can change |
|---|---|---|---|
| Fireflies | Grass and flowers on mild, dry nights; open eyeblossoms; glow berries in caves | Dusk to dawn; by eyeblossoms and berries while they glow | How many |
| Ants and ladybugs | The ground in woods and among flowers and bushes | Crawl about for a minute or so | On / off |
| Tumbleweeds | Deserts and badlands | Roll by now and then | How often |
| Steam | Water next to lava or magma | While they touch | On / off |

### ⚙️ Other settings

| Group | What it changes |
|---|---|
| Climate | What counts as warm, how much night and rain cool things down, how far heat from furnaces and fires reaches |
| Performance | How far and how fast windows are scanned, how far effects are drawn, how many windows are tracked |
| Other mods | Switches that leave windows to Weather Glass, grass to Interactive Foliage, footprints to a footprint mod, or take them back |

Source: [github.com/w133y/living-glass](https://github.com/w133y/living-glass)

---

## 📝 Patch notes: 1.2.1

**New**
- Texture editor in the settings, with presets and resource packs to share textures and settings.
- Ants and ladybugs in woods and among flowers.
- Wet footprints when you come out of the water.
- Fireflies by open eyeblossoms and by glow berries in caves.
- Glass and panes from other mods fog and frost too.
- NeoForge build for 26.3.
- An API for addons; Winter Coat uses it.

**Changed**
- Tumbleweeds roll in a gusty wind, bob on their lumps, and turn the way they go.
- Snow on walls, snow on ledges and hoarfrost moved to Winter Coat.

**Fixed**
- A possible crash while building chunks with Winter Coat installed.
