<div align=center>

![Banner](https://cdn.modrinth.com/data/xQE1UzLM/images/122186099ff3622070281b28cb1660c802e694f0.png)

---
<a href="https://fabricmc.net" target="_blank"><img src="https://cdn.jsdelivr.net/npm/@intergrav/devins-badges@3/assets/cozy/supported/fabric_vector.svg" alt="Fabric"></a>
<a href="https://neoforged.net" target="_blank"><img src="https://cdn.jsdelivr.net/npm/@intergrav/devins-badges@3/assets/cozy/supported/neoforge_vector.svg" alt="NeoForge"></a>
<a href="https://quiltmc.org" target="_blank"><img src="https://cdn.jsdelivr.net/npm/@intergrav/devins-badges@3/assets/cozy/supported/quilt_vector.svg" alt="Quilt"></a>

<a href="https://www.curseforge.com/minecraft/mc-mods/kts-multi-block-picker" target="_blank">
  <img src="https://imgur.com/gwrUbOG.png" alt="Mod Page on CurseForge" height="50" 
    width="50">
</a>
<a href="https://modrinth.com/mod/kts-multi-block-picker" target="_blank">
  <img src="https://imgur.com/Wi0gG3J.png" alt="Mod Page on Modrinth" height="50" width="50">
</a>
<a href="https://ko-fi.com/king_thenuja" target="_blank">
  <img src="https://imgur.com/cHBrzz0.png" alt="Support me on Ko-Fi" height="50" width="50">
</a>
</div>

---

![About](https://tr7zw.github.io/uikit/headlines/large/About.png)

**Stop digging through your inventory to find the right texture block.**

Hold a modifier key (default is Left ALT) and middle-click a block, and a radial wheel opens showing the blocks that best match it by color and texture, picked from your inventory. Aim at Stone Bricks, and you might get Andesite, Tuff, Mossy Stone Bricks, and Cobblestone. Pick one, and it's in your hand.

## How to use

1. Look at any block.
2. **Hold Left Alt** (rebindable) and **middle-click**.
3. Move your mouse toward a slice, then **click it** or **release the modifier key** to pick it.
4. Press **Esc** to cancel.

Without the modifier held, middle-click works exactly like vanilla pick-block.

---

![Features](https://tr7zw.github.io/uikit/headlines/large/Features.png)

### Picks like a builder would
The matching doesn't just compare average colors. Each block's texture is analyzed the way your eye reads it:

- **Perceptual color matching** (CIEDE2000, the standard for how humans see color difference)
- **Dominant palette**, not just the average, so a speckled block doesn't match a flat one of the same average color
- **Texture character:** contrast, busyness, noise and layout
- **Adaptive weighting:** gray blocks like stone lean on texture; saturated blocks lean on hue
- **Material awareness:** stone prefers stone, wood prefers wood, and shared name words like "bricks" help
- **Biome tint aware:** grass and leaves are matched as green, not as their gray textures
- **Variety:** it avoids filling the wheel with six near-identical blocks
- **Relevance cutoff:** unrelated blocks are left out instead of padding the wheel

Each suggestion is labelled **Match, Darker, Lighter, Warmer, Cooler** or **Accent**, and each slot's rim is tinted with the block's color. Slices run from dark to light, so the wheel reads like a gradient.

### Multi-ring wheel
Choose **1 to 5 rings** in the settings. The closest matches sit in the inner ring, and the rest spread outward. The wheel automatically shrinks icons and slots to fit however many suggestions you ask for.

### Gradient manager
Save and reuse your own block gradients (for example, a dark-to-light stone ramp). Blocks that sit next to your target in a saved gradient are strongly preferred.

| Command | What it does |
|---|---|
| `/KtsMultiBlockPicker gradient save <name>` | Saves your hotbar, left to right, as a gradient |
| `/KtsMultiBlockPicker gradient auto [name]` | Builds the smoothest dark-to-light ramp from your inventory |
| `/KtsMultiBlockPicker gradient list` | Lists saved gradients |
| `/KtsMultiBlockPicker gradient show <name>` | Prints a gradient's blocks in order |
| `/KtsMultiBlockPicker gradient delete <name>` | Deletes a gradient |
| `/KtsMultiBlockPicker toggle` | Turns the mod on or off |

### Creative mode
In creative, the wheel searches **every block in the game**, not just your inventory. Picking a block puts it on your hotbar, the same way vanilla pick-block does.

### Settings

Open the config from **Mod Menu** (For Fabric) and ***NeoForge Config** (For NeoForge); both config systems require <a href="https://modrinth.com/mod/cloth-config" target="_blank">Cloth Config</a>, or edit `config/KTs Multi Block Picker/KTsMultiBlockPicker.json`.

| Option | Default | Description |
|---|---|---|
| Enable mod | On | Master switch |
| Modifier key | Left Alt | Hold this while middle-clicking. Rebind it in **Options → Controls** |
| Number of suggestions | 6 | How many blocks appear on the wheel |
| Number of rings | 1 | Rings on the wheel (1 to 5) |
| Diversity | 0.35 | 0 = only the closest matches, 1 = maximum variety |
| Max dissimilarity | 0.45 | How different a block can be and still be suggested (lower = stricter) |
| Prefer full cubes | On | Avoids suggesting stairs and slabs for full blocks |
| Use gradients | On | Prefer neighbors from your saved gradients |
| Creative uses all blocks | On | In creative, search every block, not just your inventory |
| [Debug option] Show logs in the console | Off | Shows logs in the console |

---

![FAQ](https://tr7zw.github.io/uikit/headlines/medium/FAQ.png)

**The wheel doesn't open.**
Check that you have at least one *other* block type in your inventory (the block you're aiming at is excluded), that the mod is enabled, and that the modifier key is bound in Options → Controls. In creative, the wheel always has blocks to show.

**Does it work with resource packs?**
Yes. Textures are read through the resource manager, so the suggestions follow your pack. Changes are picked up the next time you join a world.

**Can I use a different key?**
Yes. Rebind it in Options → Controls or in the mod's settings screen. Both change the same key.

---

## Feedback

Found a bug or have an idea? Open an issue on the <a href="https://github.com/KingThenuja/KTs-Multi-Block-Picker/issues" target="_blank">issue tracker</a>.