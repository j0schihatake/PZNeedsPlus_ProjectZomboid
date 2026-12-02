# PZ Needs Plus

Standalone B42 quality-of-life mod.

Features:
- auto bandage and pain relief outside combat;
- auto eat and drink only outside combat and without a timed action;
- infinite weapon condition;
- infinite ammunition reserve and magazines with normal reload;
- optional instant magazine refill without reloading;
- native Mod Options toggles.

Actions use vanilla timed actions: `ISApplyBandage`, `ISTakePillAction`,
`ISEatFoodAction`, `ISDrinkFluidAction`, `ISReloadWeaponAction`.

Install: copy this folder to `~/Zomboid/mods/PZNeedsPlus`, enable in the save
mod list. No dependencies.

## Traversal controls (development, SP)

Mod Options now includes three-state controls (game/A-Life default, allow,
disallow). Changes are read every 500 ms without scanning the world.
Zombie vehicle crawling updates the native per-body permission on its next
OnZombieUpdate; returning to default restores the original value. A-Life-owned
shells are excluded through Executor.byShell and body ownership markers.
A-Life is optional: this mod does not require or copy its files.

The NPC ladder control delegates to A-Life's existing `npc_ladders` experiment
and `NPC_Ladders` flag. It therefore remains experimental and retains A-Life's
existing route selection, retry limits and fallback behavior. It does not add
ladder animations or new routes to zombie bodies. Explicit admin source tables
are passed through. These controls are SP-only until server authority is added.
High fences, ropes and zombie climbing require additional implementation; see
ROADMAP.md. They are not represented by nonfunctional menu switches.

Combo selections now follow B42's native one-based indices. Previously the
selected 20 percent applied 50 percent, 1x applied 2x, and medium animation speed
applied the slow factor. Saved menu choices remain in place and now match labels.
Runtime gameplay acceptance is pending. Run `python3 -B -m unittest discover -s tests`
for Lua 5.1 regression checks (requires the existing Python lupa module).
