## 1.10

- Enchantment level caps can be set in `config/penchant/gameplay.toml`, under `progression.levelCaps`. One entry per line, written as `namespace:path=level`. The table still applies level 1. An item already above the cap keeps that level and stops there.
- Unbreakable ranged weapons gain one point of progress per shot that actually fires, in either hand. A release too short to fire does not count.
- Enchantments that cannot be stored on a book are offered by the reworked table without a shelved book. `#penchant:always_available` covers enchantments whose book exists but cannot be obtained.
- Looking at a book in a chiseled bookshelf shows its enchantment, and the level when it is above 1.
- The reworked table has a search field. It filters the list already shown, including locked enchantments. Escape clears the field.
- A chiseled bookshelf chimes when a newly shelved book unlocks an enchantment for a table that already counts that shelf.
- New mod icon and datapack icons.
- An action bar message appears when an enchantment levels up. Several level-ups a few seconds apart are shown together. Disable it with the client option `showLevelUpNotification`.
- Armor with Unbreaking at its last level levels up its other enchantments again.
- A lectern counts as 3 books, or 4 while it holds one.
- A weapon that is both melee and ranged levels melee enchantments from hits and ranged enchantments from shots. Unbreaking and Mending level from both.
- [Easy Magic](https://www.curseforge.com/minecraft/mc-mods/easy-magic): when the reworked table is on, its table opens Penchant's screen. The item and the lapis stay in the block.
- [Melded](https://www.curseforge.com/minecraft/mc-mods/melded) modular tools level their enchantments through use, like a vanilla tool.
- [Redomesticate](https://www.curseforge.com/minecraft/mc-mods/redomesticate) pet collars level their enchantments when the pet attacks or is hurt. The new levels return on the collar when it is removed.
