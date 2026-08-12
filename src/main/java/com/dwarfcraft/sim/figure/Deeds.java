package com.dwarfcraft.sim.figure;

import com.dwarfcraft.DwarfCraft;

import net.minecraft.resources.Identifier;

import java.util.Set;

/**
 * The deeds the shipped systems can tally (§S8.1).
 *
 * <p>One naming site, and stored as plain {@link Identifier}s: a deed is a label on a tally, and a
 * datapack adding one costs no code. An unrecognised deed read from a save is a count under a name
 * this build does not render, which is a display problem and not a broken record.
 */
public final class Deeds {
	/** Put down a beast. What makes a hero a hero, and the actor step's one deed today. */
	public static final Identifier SLEW_BEAST = DwarfCraft.id("slew_beast");

	/**
	 * Wrote something (§2.4). A tally rather than a list of what they wrote, like every other deed:
	 * which works are theirs is answered by the composition events reading forward (§S8.1).
	 *
	 * <p><b>This tally is load-bearing twice.</b> It is the per-author cap — the only control on how
	 * many works a world produces, since these records have no prune path (§2.4) — and it is what a
	 * composition's quality rolls against, standing in for a writing skill until one exists
	 * (§2.6, {@link com.dwarfcraft.sim.work.Judge}). Both readings want the same number, which is
	 * why there is one.
	 */
	public static final Identifier COMPOSED_WORK = DwarfCraft.id("composed_work");

	private Deeds() {
	}

	/** Every deed the shipped systems produce. */
	public static Set<Identifier> shipped() {
		return Set.of(SLEW_BEAST, COMPOSED_WORK);
	}
}
