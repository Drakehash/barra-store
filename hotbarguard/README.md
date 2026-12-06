# HotbarGuard

Stops items from creative **saved hotbars** (C + number keys) getting into the server.

A saved hotbar lives on the player's own computer, so it can hold items from other servers or hacked
clients: named and over-enchanted gear, chests full of items, spawn eggs with custom mobs, command blocks.
When a creative player gets an item, HotbarGuard checks it:

- Plain items and normal creative-menu items (potions, enchanted books up to max level, fireworks...) are fine.
- Items with any other data are swapped for a plain version (`action: strip`) or taken away (`action: remove`).
- Banned items (command blocks, barriers, structure blocks, spawners, debug stick...) are always removed.
- Moving your own items around your inventory is never touched.
- In creative, blocks that still carry saved-hotbar data can't be placed. Banned blocks can't be placed by anyone.

Nobody bypasses it by default, ops included. Give `hotbarguard.bypass` to anyone who should.
Settings: `plugins/HotbarGuard/config.yml`, then `/hotbarguard reload`.
