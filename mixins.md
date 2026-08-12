---
paths:
  - "src/**/mixin/**/*.java"
  - "src/**/*Mixin.java"
  - "src/main/resources/*.mixins.json"
---

# Mixin rules

Mixins are the highest-risk code in this project: they fail at class-load time, break on every
Minecraft update, and conflict with other mods. Treat every mixin as a liability to be justified.

## Before writing one

1. Is there a Fabric API event, callback, or registry that does this? Use it instead.
2. Is an `@Accessor` / `@Invoker` enough? Use that instead of an injection.
3. Can the behaviour live in our own class rather than vanilla's? Prefer that.

Only after all three are no is a mixin justified. Say which one you ruled out and why.

## Injector choice (strict order of preference)

1. `@Inject` with a precise `at` — chains with other mods, safest.
2. MixinExtras: `@ModifyExpressionValue`, `@WrapOperation`, `@ModifyReturnValue`, `@WrapWithCondition`.
   MixinExtras ships with Fabric; use it.
3. `@Redirect` / `@ModifyConstant` — **avoid**. Only one mod can apply these per target; the second
   one crashes. Use the MixinExtras equivalent.
4. `@Overwrite` — **never**, unless I explicitly approve it in writing.

## Rules

- Prefix every added field and method with `dwarfcraft$` and annotate `@Unique`.
  `dwarfcraft$pendingJobs`, not `pendingJobs`.
- To reference the target instance, cast: `(TargetClass) (Object) this`. Use `@Shadow` for the
  target's own fields and methods, not casts.
- Never copy a mixin from a tutorial or another mod. Every injection point is specific to its target
  method's bytecode. Read the current decompiled source of the target method first, and quote the
  lines the `at` refers to in the PR/commit message.
- Client-only mixins go in a separate `dwarfcraft.client.mixins.json` with `"environment": "client"`.
  A client mixin loaded on a dedicated server crashes it.
- Every mixin class gets a one-line comment: what it hooks, why, and what breaks if it silently
  stops applying.
- Register every new mixin in the correct `.mixins.json`. A mixin that is not registered does
  nothing and gives no error.

## Debugging

- `-Dmixin.debug.export=true` exports transformed classes to `run/.mixin.out/` — read the actual
  merged bytecode before theorising.
- "Injection point not found" means the target method changed or the descriptor is wrong. Fix the
  target, do not loosen the injector to `HEAD` to make it apply.
- Add `require = 1` to injections that must apply, so a silent no-op becomes a hard failure.
