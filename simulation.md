---
paths:
  - "src/**/sim/**/*.java"
  - "src/**/simulation/**/*.java"
---

# Simulation layer rules

This is the Dwarf Fortress half of the mod. It is the part that must stay correct across saves,
across chunk unloads, and across multiplayer. Bugs here corrupt worlds; bugs elsewhere annoy people.

## Identity and references

- Records reference other records by **UUID**, never by object. Resolve through the registry/index
  at point of use and handle "not found" explicitly — the target may be unloaded, dead, or
  tombstoned.
- A `null` resolution is a normal outcome, not an error. Code paths must state which of the three it
  assumes.
- Content and Carrier are separate records with separate lifetimes. A Carrier can be destroyed while
  its Content survives, and vice versa.

## Time and ticking

- Simulation reads its own tick counter derived from `level.getGameTime()`. Never assume a system
  ticked last tick.
- Unloaded = frozen. On chunk load, do **not** back-simulate elapsed time. If a system needs elapsed
  time, it stores `lastTickedGameTime` and applies a bounded, explicitly-designed catch-up rule that
  I have approved — not a loop.
- Stagger work: spread per-entity updates across ticks by `uuid.hashCode() % interval`. Never do all
  of a system's work on one tick.
- Respect simulation tiers. If a fix requires bumping something to a higher tier, that is a design
  decision — ask, don't just do it.

## Determinism

- No `Math.random()`, no `new Random()`, no iteration over `HashMap`/`HashSet` where order affects
  outcomes. Use a seeded `RandomSource` derived from world seed + entity UUID, and ordered
  collections (`LinkedHashMap`, sorted lists) anywhere order is observable.
- Given the same save and the same inputs, the same tick must produce the same result. This is what
  makes bugs reproducible; it is worth real cost to preserve.

## Persistence

- Every record has a `Codec` and an int `dataVersion`. Adding a field: give it a default and bump the
  version. Removing or renaming: write the migration and a test that loads a pre-change save.
- Tombstones are append-only. Nothing deletes from the ledger. Compaction, if ever needed, is a
  separate approved feature.
- Never persist derived/cached data. Recompute it on load.

## Boundaries

- The simulation package must not import client classes, rendering, or `Minecraft`. If it compiles
  on a dedicated server, it is correct; if it needs the client, it is in the wrong package.
- The sim never reads player input directly. Commands and UI produce intents; the sim consumes
  intents on the server thread.
- Network sync sends **deltas of observable state**, never the sim's internal records.

## Before you finish

- Does it survive a server restart? (test: save, quit, reload, verify state)
- Does it survive the chunk unloading and reloading?
- Does it behave with two players in different chunks?
