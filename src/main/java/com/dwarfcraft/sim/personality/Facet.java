package com.dwarfcraft.sim.personality;

/**
 * The axes a personality is measured on.
 *
 * <p>A Java enum rather than datapack content, unlike almost everything else in the sim. The reason
 * is that a facet only exists to be read by name: a system asks "how brave is she" in code, so a
 * facet nobody's code names would change nothing about the world. Data-driven facets would let a
 * pack add axes that cannot affect anything and, worse, silently re-roll everyone's personality
 * whenever the pack changed — every figure's temperament shifting because a datapack was edited is
 * the opposite of what §S8.2 buys by deriving instead of storing.
 *
 * <p>{@link #key()} is frozen. It is an input to the derivation, so renaming one re-rolls that
 * facet for every figure in every world, and renaming the Java constant alone does not — which is
 * the point of keeping the two separate.
 */
public enum Facet {
	/** Willingness to face danger. Low is not cowardice so much as a sense of odds. */
	BRAVERY("bravery"),

	/** How readily anger arrives, not how much of it there is. */
	TEMPER("temper"),

	/** How much value weighs against everything else. */
	GREED("greed"),

	/** Attachment to the people and institutions already owed something. */
	LOYALTY("loyalty"),

	/** Pull toward the unfamiliar: new depths, new tongues, new work. */
	CURIOSITY("curiosity"),

	/** Appetite for sustained work, independent of skill at it. */
	INDUSTRY("industry"),

	/** How much of the day is spent among others by preference. */
	SOCIABILITY("sociability"),

	/** Weight given to rite, ancestor and oath. */
	PIETY("piety");

	/** The lowest value any facet can take. */
	public static final int MIN = 0;

	/** The highest value any facet can take. */
	public static final int MAX = 100;

	private final String key;

	Facet(String key) {
		this.key = key;
	}

	/** Frozen derivation input and display key. Changing one re-rolls that facet for everyone. */
	public String key() {
		return key;
	}

	/** For tooltips and command output once anything renders these (legibility). */
	public String translationKey() {
		return "dwarfcraft.facet." + key;
	}
}
