package com.dwarfcraft.sim.sex;

/**
 * Which of the two sexes a figure is: the derived answer, never a stored one (§C1b).
 *
 * <p>Obtained from {@link Sexes#derive} and nothing else. There is deliberately no codec, no field
 * on a figure record and no way to build one out of a save — a figure realised, evicted and
 * realised again is the same person, exactly as with personality, orientation and the natural-death
 * year.
 *
 * <p><b>Two values, closed.</b> DF's own gate reads a sex value and rejects anything that is
 * neither recognised value, which is a check this enum makes unreachable: the derivation draws from
 * {@link #values()} and there is no third state to fall through on. Nothing downstream needs a
 * default branch, and adding a value later would re-draw every figure everywhere — see
 * {@link Sexes#SCHEME} for why that is a change nothing in a save would notice.
 *
 * <p>{@link #key()} is frozen: it is an input to the derivation and a datapack field name, so
 * renaming one re-draws every figure of every people, and renaming the Java constant alone does
 * not.
 */
public enum Sex {
	MALE("male"),

	FEMALE("female");

	private final String key;

	Sex(String key) {
		this.key = key;
	}

	/** Frozen derivation input and datapack field name. Changing one re-draws every figure. */
	public String key() {
		return key;
	}

	/** For figure sheets and command output (legibility). */
	public String translationKey() {
		return "dwarfcraft.sex." + key;
	}
}
