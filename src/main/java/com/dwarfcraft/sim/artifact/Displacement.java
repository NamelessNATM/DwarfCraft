package com.dwarfcraft.sim.artifact;

import com.dwarfcraft.sim.id.ArtifactId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Objects;

/**
 * One object moving, as the world records it: which artifact, out of where, into where, and in
 * which year (§2.4).
 *
 * <p><b>This record is the provenance trail.</b> {@link ArtifactRecord#where} is one slot holding
 * the current location and nothing else — no origin field, no previous-holder field, nothing a
 * later writer would have to remember not to clear — so where a thing came from is a query over
 * these and does not exist anywhere else. Same idiom as {@link com.dwarfcraft.sim.work.CopyEvent}
 * and the copy count: one log, folded at ask time, with no stored second answer to disagree with
 * it.
 *
 * <p><b>Both ends, because a trail needs both.</b> Storing only the destination would make the
 * history of an object a chain that can only be read forwards from a mint that is not in the log,
 * and would leave the first row of a work's history saying where it went without saying what it
 * left. It is also what lets the ledger tell an unapplied move from one already made: a region
 * committed twice hands the same rows over twice, and the second install is a re-commit rather than
 * a book that moved again (§S4.5).
 *
 * <p><b>The holder is not a field.</b> A work displaced by its carrier's death leaves
 * {@link Whereabouts.Carried}, so the person is in {@link #from} already — and a later writer that
 * takes a book off a shelf names a site there instead, through the same two fields. Adding a
 * {@code cause} or a {@code taker} beside them would be a column ship-empty for looting, conquest
 * and theft, which §2.4 refuses: those are additional writers of the same slot and the same event,
 * not new machinery.
 *
 * <p><b>Only the ledger writes one.</b> {@link ArtifactLedger#displace} rewrites the slot and
 * appends this in one operation, which is what keeps a save from ever holding a book that moved
 * with no record of the move.
 */
public record Displacement(ArtifactId artifact, Whereabouts from, Whereabouts to, int year) {
	public static final Codec<Displacement> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			SimIdCodecs.ARTIFACT.fieldOf("artifact").forGetter(Displacement::artifact),
			Whereabouts.CODEC.fieldOf("from").forGetter(Displacement::from),
			Whereabouts.CODEC.fieldOf("to").forGetter(Displacement::to),
			Codec.INT.fieldOf("year").forGetter(Displacement::year))
			.apply(instance, Displacement::new));

	/**
	 * Frozen: rows as saves up to artifact-ledger v7 wrote them, whose ends named a site without
	 * saying how the object was left there. Both ends read through {@link Whereabouts#V7_CODEC}, and
	 * the reading of a row that ends at a site is repaired by {@code ArtifactLedgerData} — a row is
	 * the evidence of what happened, and in a v7 world every one of them is a death.
	 */
	static final Codec<Displacement> V7_CODEC = RecordCodecBuilder.create(instance -> instance.group(
			SimIdCodecs.ARTIFACT.fieldOf("artifact").forGetter(Displacement::artifact),
			Whereabouts.V7_CODEC.fieldOf("from").forGetter(Displacement::from),
			Whereabouts.V7_CODEC.fieldOf("to").forGetter(Displacement::to),
			Codec.INT.fieldOf("year").forGetter(Displacement::year))
			.apply(instance, Displacement::new));

	public Displacement {
		Objects.requireNonNull(artifact, "artifact");
		Objects.requireNonNull(from, "from");
		Objects.requireNonNull(to, "to");

		if (from.equals(to)) {
			// A row saying an object stayed where it was is a move that did not happen, and every
			// fold over the log would count it as one. The ledger's own no-op path is what a
			// re-commit lands in; this is what refuses one that was built wrong.
			throw new IllegalArgumentException("artifact " + artifact.display() + " was displaced in "
					+ year + " from " + from + " to the same place; a displacement moves something");
		}
	}

	/**
	 * The move {@code record} is about to make. Reads the origin off the record rather than taking
	 * one, so the row cannot claim the object left somewhere it was not.
	 */
	public static Displacement of(ArtifactRecord record, Whereabouts destination, int year) {
		Objects.requireNonNull(record, "record");
		return new Displacement(record.id(), record.where(), destination, year);
	}

	@Override
	public String toString() {
		return "Displacement[" + artifact.display() + " " + from + " -> " + to + ", year " + year
				+ "]";
	}
}
