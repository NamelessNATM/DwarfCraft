package com.dwarfcraft.sim.name;

/**
 * The two rates the descriptive form's gates read (§S10.14). One statement each, here, because DF
 * replicates them as sixteen hardcoded immediates across per-branch copies of the same code and R3
 * found every one of them keyed on nothing — so the replication is a consequence of how the
 * generator was written and not a mechanic to adopt.
 *
 * <p><b>Not on {@link NameType}, and that is §S10.7.</b> A name type carries its two shape rates and
 * nothing else; these gate slots <em>inside</em> the full form and are the same for every kind of
 * name. Putting them on the row would be authoring that reads as tuning — a pack could set them per
 * type and be describing a distinction the generator does not make.
 *
 * <p><b>Both values are inferred and neither is confirmed (§S10.17).</b> R3 measured the shape
 * constants on name type 0x30, which R2b then showed is {@code FalseIdentity} — a separate mechanism
 * quarantined throughout the entry. The immediate census makes it very likely the gates are
 * identical across branches, but that is an inference. One cheap read on a class-C type closes it,
 * and until then this is the one file a correction has to touch.
 */
public final class NameRates {
	/**
	 * How often the descriptive form carries an adjective at all. §S10.12's ~50%, which is what makes
	 * the swap in §S10.11 rare rather than the ordering value being rare.
	 */
	public static final double ADJECTIVE = 0.5;

	/**
	 * The one gate on both of the full form's rare slots: the inner adjective and the hyphenated
	 * prefix (§S10.14). It is conditional for the adjective — a name only rolls for a second once it has
	 * a first — so an adjective-capable name carries two about 0.5% of the time rather than 1%.
	 */
	public static final double RARE_SLOT = 0.01;

	private NameRates() {
	}
}
