package com.dwarfcraft.sim.name;

/**
 * Turns a stored {@link Name} into text (§S10.2). Implementations read the tuple and nothing else:
 * a renderer never writes back, never caches text onto the name, and never needs the name to have
 * been stored differently. That is what makes "a name renders differently per observer" free, and a
 * future learn-this-language mechanic a choice of renderer rather than a save migration.
 *
 * <p>A renderer never returns blank. Every fallback in this package widens (§S10.4) — an unknown
 * language, an untranslated concept, a missing word form and an unknown part of speech each fall
 * back to something legible rather than to nothing.
 *
 * <p>Rendering is shared, not duplicated (§S10.5): figures, works and artifacts all run their name
 * through one of these rather than each assembling strings of their own.
 */
@FunctionalInterface
public interface NameRenderer {
	String render(Name name);
}
