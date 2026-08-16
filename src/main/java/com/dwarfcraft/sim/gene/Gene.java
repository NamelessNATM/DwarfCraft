package com.dwarfcraft.sim.gene;

/**
 * One figure's value for one trait: the value they show, and the value they carry (§6, §D2).
 *
 * <p><b>Two slots for both models, as in DF, whose appearance and colour genes are byte pairs
 * whatever the trait does with them.</b> A blending trait fills both slots with the same number and
 * a reader cannot tell the difference; an allele trait fills them with the two values the figure
 * inherited, one from each parent, only one of which is on show. Keeping the shape uniform is what
 * lets a pack move a trait from {@link Mixing#BLEND} to {@link Mixing#ALLELE} by editing a race
 * file: the mixer changes model, nothing changes about what a figure <em>is</em>.
 *
 * <p><b>{@code carried} is where a recessive value waits.</b> It is inherited and not shown, so an
 * allele trait can skip a generation and resurface — the whole reason DF stores a pair, and the
 * only thing the second slot is for.
 *
 * <p>Values are unsigned bytes like the band they are drawn from ({@link Trait#MAX_VALUE}). What a
 * value <em>means</em> — a palette index, a model variant — is the consumer's business and not this
 * record's, exactly as in {@link Trait}.
 *
 * <p><b>These are stored, and {@link Genome} is what stores them</b> (§D3) — the codec lives there
 * rather than here so that a lone gene has no way to reach a save without the trait it belongs to
 * beside it. A gene is a number whose meaning is entirely its key.
 *
 * @param expressed the value a renderer reads
 * @param carried the value passed on but not shown, equal to {@code expressed} for a blending trait
 */
public record Gene(int expressed, int carried) {
	public Gene {
		if (expressed < 0 || expressed > Trait.MAX_VALUE || carried < 0 || carried > Trait.MAX_VALUE) {
			throw new IllegalArgumentException("gene " + expressed + "/" + carried + " outside 0.."
					+ Trait.MAX_VALUE + "; a gene is stored as an unsigned byte, so a value outside "
					+ "that band would wrap rather than be refused");
		}
	}

	/** A gene showing everything it carries: what a blending trait always produces. */
	public static Gene of(int value) {
		return new Gene(value, value);
	}

	/**
	 * The slot {@code which} names, where {@code which} is 0 or 1. Here rather than at the mixer so
	 * that the allele pick has one place to disagree about which slot is which, and it has none.
	 */
	public int slot(int which) {
		return switch (which) {
			case 0 -> expressed;
			case 1 -> carried;
			default -> throw new IllegalArgumentException("gene slot " + which + " outside 0..1");
		};
	}

	/** Whether both slots are values this trait's people carries. */
	public boolean within(Trait trait) {
		return trait.holds(expressed) && trait.holds(carried);
	}

	@Override
	public String toString() {
		return expressed == carried ? String.valueOf(expressed) : expressed + "(" + carried + ")";
	}
}
