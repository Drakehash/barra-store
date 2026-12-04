# SmpLink

Makes the nether and end part of the SMP world (`smp2`).

- A nether portal in smp2 goes to `world_nether` (coordinates / 8). An end portal goes to `world_the_end`.
- A nether portal in **any** nether world comes back to smp2 (coordinates x 8). It finds or builds a portal there.
- Leaving the end comes back to smp2: your bed if it's in smp2, otherwise smp2's spawn.
- Dying in the nether or end with no bed/anchor there or in smp2 respawns you in smp2, not the main world.
  Deaths in smp2 itself are left alone.
- `/smplink setup` puts smp2, the nether and the end in one Multiverse-Inventories group that shares everything,
  so the inventory is the same in all three. Run it once.

Commands (op / `smplink.admin`): `/smplink` (status), `/smplink setup`, `/smplink reload`.
Settings are in `plugins/SmpLink/config.yml`.

Portals in other worlds (world, practice, duel worlds...) are not touched.
