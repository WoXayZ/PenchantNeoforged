# Penchant (NeoForge)

**A rework of enchanting, centered around leveling up enchantments through usage.**

This is an **unofficial NeoForge port** of [Penchant](https://modrinth.com/mod/penchant) by
[ThePotatoArchivist](https://github.com/ThePotatoArchivist/Penchant). It aims for full feature parity with the
original Fabric mod (**0.5.4** where supported on this Minecraft version) while using native NeoForge APIs.

| | |
|---|---|
| **Mod ID** | `penchant` |
| **Port version** | **1.9-fix1** |
| **Mod version** | 26.1-1.9-fix1 |
| **Minecraft** | 26.1 |
| **NeoForge** | 26.1.0.19-beta |
| **Java** | 25 |
| **License** | LGPL-3.0-or-later |

---

## What it does

Instead of gambling levels away at the enchanting table, enchantments start at **level 1** and **level up as you use
the item**. Mine, fight, and take hits, and your gear grows stronger over time.

Core features:

- **Usage-based leveling** - every enchantment on an item gains progress whenever the item takes durability damage
  (mining, attacking, blocking, wearing armor). When progress fills up, the enchantment levels up with a sound and
  particle effect.
- **Reworked enchanting table** - a custom menu that lets you pick which enchantment to apply.
- **Extract enchantments** - pull enchantments back out of gear at a grindstone.
- **Progress tooltips** - hold a key (default: `Left Ctrl`) to see enchantment progress bars on items.
- **Advancements** for building libraries, enchanting, and collecting every enchantment.

### Toggleable modules (built-in datapacks)

Penchant ships several optional behaviors as built-in datapacks you can enable/disable from the
**Data Packs** screen when creating or editing a world:

| Datapack | Enabled by default | Effect |
|---|:---:|---|
| `durability_rework` | ✔ | Reworks Unbreaking/Mending around the new leveling system |
| `bookshelf_placement` | ✔ | More lenient bookshelf placement around the table |
| `table_rework` | ✔ | Enables the custom enchanting table menu + advancements |
| `no_anvil_books` | ✔ | Prevents combining enchanted books on an anvil |
| loot_rework | ✔ | Reworks loot/trades; uncategorized off table; curses off trades & loot books |
| `guaranteed_drops` | ✔ | Guarantees certain enchanted drops (e.g. tridents) |
| `randomized_librarians` | | Librarian villagers sell a random enchanted book on each purchase |

Modpack developers can change which of these are pre-selected for **new** worlds in `config/penchant/server.toml`.
Existing worlds keep the selection they were created with, and players can still override any module per-world from
the Data Packs screen - which remains the recommended way for end users.

### Item tags & components (0.5.4)

- `#penchant:max_level_enchantments` - items in this tag receive enchantments at max level (for gear without
  durability, such as harnesses and horse/nautilus armor).
- `penchant:enchantment_progress_cost_factor` - controls how much durability damage is needed per level on items with
  max damage. If absent, a fallback is computed from max durability (`clamp(floor(max_durability / 100), 1, 8)`).
- `penchant:random_enchantment` - marks loot that resolves to a random enchantment when crafted or traded (used by
  the randomized librarians module).

---

## Compatibility with other enchantment mods

**Yes - Penchant is designed to work with mods that add enchantments.** Its mechanics are generic and
tag/data-driven rather than hardcoded to vanilla enchantments:

- **Leveling is universal.** Progress is applied to *every* enchantment present on an item, so enchantments added by
  other mods level up through usage exactly like vanilla ones - no patch required.
- **The enchanting table** forces newly-applied enchantments to level 1 for any enchantment, modded included.
- **Opt-out via tags.** Two enchantment tags control behavior, so a modpack (or the enchantment mod itself) can
  fine-tune integration without touching code:
  - `#penchant:no_leveling` - enchantments in this tag are applied at full level and never gain progress (use this for
    enchantments that don't make sense to level up, e.g. single-level toggles).
  - `#penchant:disabled` - enchantments in this tag are removed from the enchanting table.
  - `#penchant:ignore_guaranteed_drop` - enchantments in this tag don't make a mob's equipment a guaranteed drop
    (defaults to `#penchant:common`, so only genuinely notable gear is guaranteed).
  - Single-level enchantments (max level 1) automatically skip the progress bar.
- **Max levels come from enchantment data.** Penchant levels enchantments up to the highest of the level stored in the
  enchantment definition and the one reported at runtime, so another mod can raise a cap but cannot accidentally drag
  one below what its datapack declares.
- **Modded enchanting power counts.** Blocks that advertise enchanting power through NeoForge's API contribute to the
  reworked table, with a fractional power counting as that fraction of a full three-book shelf.
- **Loot integration is additive.** Penchant's `loot_rework` sorts enchantment books into `#penchant:rare`,
  `#penchant:uncommon`, and `#penchant:common` tags. Modded enchantments simply keep their vanilla loot behavior
  unless a datapack adds them to those tags (the port already ships optional entries for a few popular mods).

### Things to keep in mind

- Penchant changes **how enchantments are obtained and leveled**, so a mod that *also* overhauls the enchanting
  table, the anvil, or `EnchantmentHelper` may conflict at the mixin level. In practice, mods that only *add*
  enchantments are fully compatible; mods that *replace enchanting mechanics* may not be.
- Enchantments a mod expects to apply at a high level directly from the table will instead start at level 1 and level
  up over time. If that's undesirable for a specific enchantment, add it to `#penchant:no_leveling`.
- If a modded enchantment behaves oddly, the tags above are the intended, code-free way to adjust it.

---

## Optional integration

- **Max Protection** (and similarly named mods) - if installed, Protection, Fire Protection, Blast Protection, and Projectile Protection can be combined on the same piece in the Penchant table, not only on the anvil.
- **[Item Descriptions](https://modrinth.com/mod/item-descriptions)** - if installed (client-side), Penchant's
  enchantments show extra descriptive tooltips. It is entirely optional and not bundled.

## In-game guide

**[Patchouli](https://modrinth.com/mod/patchouli)** is required. Craft the **Tome of Penchant** with a Book and an
Enchanting Table, or find it in the Tools & Utilities creative tab. The book is fully localized in English and French.

---

## Building from source

Requires JDK 25.

```bash
# Build the mod jar (output in build/libs/)
./gradlew build

# Run the client / dedicated server in a dev environment
./gradlew runClient
./gradlew runServer

# Regenerate data (tags, enchantments, loot, advancements) into src/generated/resources
./gradlew runData
```

The mixin-heavy port relies on the NeoForge ModDevGradle toolchain; the first build downloads and decompiles the
Minecraft/NeoForge artifacts.

---

## Credits & license

- **Original mod:** [Penchant](https://modrinth.com/mod/penchant) by
  **[ThePotatoArchivist](https://github.com/ThePotatoArchivist/Penchant)**.
- **NeoForge port:** WoXayZ.

Licensed under **LGPL-3.0-or-later**, matching the original mod. See [`LICENSE`](LICENSE).

This is an unofficial port and is not affiliated with or endorsed by the original author.
