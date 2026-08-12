package com.dwarfcraft.sim.figure;

import com.dwarfcraft.DwarfCraft;

import net.minecraft.resources.Identifier;

import java.util.Set;

/**
 * The causes of death this build can record.
 *
 * <p>One naming site, but deliberately <b>not</b> a closed registry: the cause is stored as a plain
 * {@link Identifier}, like a race or a profession, and an unknown one decodes fine. A cause is a
 * label on something that already happened — reading one this build does not recognise costs a
 * display string, not a corrupted record, which is the opposite of an unknown actor category
 * (§A3) and is why that one gates its decode and this one does not.
 *
 * <p><b>Most causes are still missing, and that is the design.</b> §A7.1: figures die of causes
 * unknowable at birth — war, murder, beasts — and each arrives with the system that kills. The
 * universal pass rolls only the death age alone explains; the actor step adds the one a beast
 * explains. War and murder arrive with war and crime.
 */
public final class DeathCauses {
	/** What the universal pass records: they got old, and one year the roll came up (§A7.1). */
	public static final Identifier OLD_AGE = DwarfCraft.id("old_age");

	/** Killed by somebody. What the actor step writes when a hero puts down a beast (§A4 stage 8). */
	public static final Identifier SLAIN = DwarfCraft.id("slain");

	private DeathCauses() {
	}

	/** Every cause the shipped systems can produce. War and murder are not yet among them. */
	public static Set<Identifier> shipped() {
		return Set.of(OLD_AGE, SLAIN);
	}
}
