# DwarfCraft

Minecraft Fabric mod fusing Minecraft's physical/block layer with Dwarf Fortress-style deep
simulation. Server-authoritative. Mod id: `dwarfcraft`. Root package: `com.dwarfcraft`.
<!-- TODO(hamza): fix mod id / package if these are wrong; they are referenced by the rules below. -->

## Toolchain — READ THIS BEFORE WRITING ANY MINECRAFT CODE

**Target: Minecraft 26.2, Fabric Loom 1.17, Gradle 9.5.1, Fabric Loader 0.19.3+, Java 25.**
<!-- TODO(hamza): if you are still on 1.21.x, delete this block and use the LEGACY block below. -->

Minecraft is **unobfuscated from 26.1 onward**. This invalidates most Fabric knowledge from
training data and most tutorials online. Consequences:

- **Use Mojang official names, not Yarn.** `Creeper` not `CreeperEntity`, `Level` not `World`,
  `BlockPos`/`ServerLevel`/`Player`. Yarn is dead and unsupported. If you write a Yarn name, the
  build fails.
- Gradle plugin is `net.fabricmc.fabric-loom` (the non-remapping one). **Not**
  `fabric-loom-remap`.
- Use `implementation` / `compileOnly`, **never** `modImplementation` / `modCompileOnly`.
- Use the `jar` task, **never** `remapJar`.
- `fabric.mod.json` depends on `fabric-api`, never the removed `fabric` id.
- Fabric API names were renamed to match Mojang's (e.g. `ItemGroupEvents` → `CreativeModeTabEvents`).
  Verify any Fabric API class name before using it.
- `ItemStack` cannot be constructed before a world loads — use `ItemStackTemplate`.
- Renderer/OpenGL: go through Blaze3D, never raw GL calls (Vulkan backend is landing).

<!-- LEGACY BLOCK (1.21.x only): mappings are Yarn or officialMojangMappings; use
     fabric-loom-remap, modImplementation, remapJar. Delete the 26.2 block if you use this. -->

## Commands

```bash
./gradlew build              # compile + jar
./gradlew runClient          # dev client
./gradlew runServer          # dev server — use this for anything simulation-related
./gradlew runDatagen         # regenerate JSON from data generators
./gradlew --refresh-dependencies   # after bumping MC/Loom/Fabric API versions
```

Run `./gradlew build` before declaring any task done. A change that has not compiled is not a change.

## Architecture invariants (locked — do not redesign without asking)

- **UUID references, never object references.** Simulation state stores UUIDs/`BlockPos`, resolved
  at use time. Never cache an `Entity`, `BlockEntity`, or `Level` across ticks or in a save.
- **Content/Carrier split.** What a thing *is* (Content) is separate from where it *lives*
  (Carrier). Do not merge them for convenience.
- **Tombstone ledger.** Deletions append a tombstone; they never silently drop records.
  Historical queries read the ledger.
- **Tiered simulation.** Each entity/system has a simulation tier; higher tiers tick less often or
  in aggregate. Never promote everything to full tick to fix a bug.
- **Frozen when unloaded.** Unloaded chunks do not simulate and do not accrue backdated state.
  No "catch-up" loops on chunk load.
- **Server-authoritative.** The client renders and requests; it never decides. No simulation state
  is computed client-side.

See @docs/architecture.md for the full rationale. Task list lives in @TASKS.md — check off items
there as they are completed.

## Coding rules

- Java only. No Kotlin. Log via SLF4J (`LoggerFactory.getLogger(MOD_ID)`); never `System.out.println`.
- All persisted state serializes through `Codec` / `StreamCodec`. No hand-rolled NBT reads.
- Every persisted record carries an int `dataVersion`. Renaming or removing a field requires a
  migration path plus a load test against an old save. Never break saves silently.
- No static mutable state, no singletons holding world data. State hangs off `ServerLevel` /
  `SavedData` / attachments.
- Identifiers are registered in one place (`ModBlocks`, `ModItems`, `ModRegistries`), never inline.
- Prefer data-driven JSON (loot, recipes, tags, definitions) over hardcoded Java. Use datagen.
- No `java.awt` / `javax.swing` — hangs the game on some systems.
- Packets arrive on the **network thread**. Read values there, then hand work to the main thread via
  `server.execute(...)`. Minecraft internals are not thread-safe.
- Fail loudly in dev: validate invariants and throw, don't `catch (Exception e) {}`.

## Performance

- Budget is 50ms/tick total for the whole game. DwarfCraft's slice is a fraction of that.
- Never scan all entities or all block entities per tick. Index by chunk, use tiered/staggered
  ticking, and cache what does not change.
- No allocation in per-tick hot paths (no new `BlockPos` per iteration — use `MutableBlockPos`).
- **Measure before optimizing.** Use spark (`/spark profiler --timeout 30`) and quote real numbers.
  Do not refactor for performance on a hunch.

## Debugging protocol

1. Read the **full** stack trace and `logs/latest.log`, bottom-up, before proposing a cause.
2. State the hypothesis and the evidence for it before editing. If it is a guess, say so.
3. Reproduce minimally — a command or a test world state, not "it happens sometimes".
4. Fix the root cause. Do not add a null check to silence a symptom.
5. Mixin problems: run with `-Dmixin.debug.export=true` and read the exported class. A failed
   injection point is a wrong target, not a reason to switch to `@Overwrite`.
6. After a fix, add the failing case to tests or to a `/dwarfcraft debug` subcommand.

## Do not guess Minecraft APIs

If you are not certain a class, method, or signature exists in this MC version:

- grep the decompiled sources in the Gradle cache, or check https://mcsrc.dev, or read Fabric API
  sources — **then** write the code, and
- if you cannot verify it, say "I need to check X" instead of writing plausible-looking code.

Hallucinated method names are the single largest time sink on this project. A stated uncertainty
costs one message; an invented API costs a debug cycle.

## Game design rules

- **Simulation over scripting.** New behaviour comes from systems interacting, not from special-cased
  content. If a feature needs a hardcoded exception, the system is wrong.
- **Legibility.** Every simulated state a player can be affected by must be inspectable in-game
  (tooltip, screen, or command). Dwarf Fortress fails at this; DwarfCraft does not have to.
- **Fail forward.** Losing is fine; unexplained loss is not. No silent failure, no unwinnable states
  caused by the sim.
- **One new system per version.** Depth over breadth. Finish and tune a system before adding another.
- **v0.1.0 is a public, demoable release.** Anything that cannot be shown to a stranger in five
  minutes is out of scope for it.
- Vanilla compatibility is a feature: a DwarfCraft world should still be playable as Minecraft.

## Working with me

- Plan first for anything touching the invariants above; show the plan, then implement.
- Small, reviewable diffs. One concern per change.
- Do not add dependencies, config systems, or abstraction layers without asking.
- Do not write comments that restate the code. Comment *why*, especially around sim invariants.
- Do not create README/summary/docs files unless asked.
- **"Commit" means commit *and* push.** When I ask for a commit, finish the job: commit on the
  current branch and push it. Do not stop at the commit and ask whether to push.
- When a mistake repeats, ask me to add the rule here rather than re-explaining it in chat.
