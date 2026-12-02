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
mod list. Version 0.2.0 requires ZombieBuddy for the Java core.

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

## Combat recovery (0.2.0 development)

Enable “Use separate combat recovery settings” in Mod Options, then set the two
sliders from 0 to 90 percent: endurance drain and fatigue (sleepiness) gain. The
combat endurance value replaces the general reduction while fighting; percentages
are not added. The fatigue modifier changes only newly accumulated fatigue.
Healing, resting and sleep recovery remain intact. Attack/targeting activity has
a 750 ms grace window so short attacks are not lost between one-second polls.
Settings are refreshed within 500 ms, clearing old baselines on changes.

Arithmetic and weak per-body state live in `personal.needs` Java classes. Lua
registers the event and UI only. There are no global Stats setters or bytecode
patches. The legacy Lua player endurance correction is skipped while the Java
core is active. The new core requires ZombieBuddy loading/approval; a missing
core prints a warning and leaves combat controls inactive. Existing survivor-list
NPC bonuses remain the legacy implementation pending A-Life registry integration.

Build with `python3 -B tools/build.py`; it uses the existing local JDK 25 (B42
classes require it), tests the kernel, then atomically writes a fresh JAR.
`PZ_NEEDS_JDK` can select another installed JDK. The build does not edit launch
scripts, approve JARs, change the normal user profile or publish to Workshop.
In-game verification and actual FPS measurement are still pending.

## Rope motor — development API only (0.2.1)

`npcRopeBegin(body, up, now)` starts the native B42 rope state only when the
body is already at a valid rope column. It validates the full native rope
chain, checks a free lower landing, and uses the game's ClimbState or
ClimbDownState. No coordinates are written by this addon. Player rope action
nodes and animation set are borrowed temporarily on the supplied body only;
global zombie/player groups remain unchanged. The old animation set is restored
only if this bridge still owns it. MP calls are rejected. Cancellation/timeout
waits for a safe floor; death releases the session.

This is not yet automatic NPC routing. The missing route layer must approach
the correct side, handle the window, enter/exit the column, reserve it and
continue to the original destination through A-Life's ActionLedger. The separate
`npcRopeWindowDown(body, window, now)` motor entry accepts an open window with
a complete external rope and a free lower landing. It scopes the player action
context to this body because native zombie window entry skips the rope outcome.
Ordinary rope descent still requires the body to be at the rope column. Unit tests
validate completion policy, not actual in-game NPC climbing or animation.

## Movement master switch and A-Life fallback (0.2.2 development)

“Enable our movement mechanisms” switches off all movement overrides: ladder
flags, zombie vehicle crawling overrides and our rope route hook. It restores
original A-Life functions only when we still own those hooks, preserving later
hooks installed by another mod. Saved per-zombie crawl flags are restored from
the touched-body table without scanning the world. Auto care, ammunition, carry
weight and combat recovery are separate and remain enabled by their own options.

An airborne NPC completes its safe native landing before the temporary busy
guard is removed. An interrupted rope route then resumes the original A-Life
movement action through its recovery callback. There is no second ActionLedger
action for the same NPC. AI state mappings and animation/context variables are
restored on the selected body after traversal. Settings refresh within 500 ms.

The separate rope fallback is experimental and off by default. Once enabled,
it is considered after 2.5 seconds of stalled A-Life movement, searches loaded
buildings' window indices, and uses native B42 walking for approach/final legs.
The route returns success only on reaching the original destination. Existing
no-climb rules, target restrictions and leg hazard checks are consulted. Open,
unbarricaded IsoWindow objects and intact ropes are required in this prototype;
closed/broken frames, crafted thumpable windows, selection/queue fairness and
actual in-game behavior still need further work. No FPS result is claimed.
