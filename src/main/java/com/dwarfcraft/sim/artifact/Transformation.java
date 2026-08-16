package com.dwarfcraft.sim.artifact;

import com.dwarfcraft.sim.id.ArtifactId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Objects;

/**
 * One object becoming another form of itself: which artifact, out of what, into what, and in which
 * year (Artifacts §8.2).
 *
 * <p><b>The object is the same object.</b> A player who names a weapon, upgrades it and loses the
 * name has found a bug rather than learned a rule — so the id does not change, the record is not
 * replaced, the title rides across and nothing is minted. What changes is one slot,
 * {@link ArtifactRecord#item}, and this is the account of that change.
 *
 * <p><b>A log rather than a slot, which is the opposite call from {@link Creation} and
 * {@link Destruction}.</b> Those two are the ends of a life and happen once, so a log there would
 * admit two accounts of one moment. This one has no such bound: a thing can be reforged as many
 * times as somebody has the material for, and a record holding only the latest transformation would
 * silently answer <em>this was always a netherite sword</em> to a question about a diamond one.
 * {@link Displacement} made the same call for the same reason, and the trail is read the same way —
 * a fold over the rows, with no stored second answer to disagree with it.
 *
 * <p><b>Both ends, because a trail needs both.</b> The {@code from} is what lets the ledger tell an
 * unapplied transformation from one already made, which is what makes a replayed commit a no-op
 * rather than a second history (§S4.5) — and it is what makes the row readable on its own, without
 * replaying every earlier row to work out what the thing used to be.
 *
 * <p><b>Named on both sides rather than two item identifiers</b>, because {@link Named} is the type
 * of the slot this is a transition of, and a transition whose ends cannot express everything the
 * slot can is a transition that will one day be asked to describe one it cannot. A text becoming a
 * thing is not a transformation anything writes today; making it unsayable here would be a decision
 * this file has no reason to take.
 *
 * <p><b>Distinct from copying, and the distinction is which object exists afterwards.</b> A copy is
 * a wholly separate artifact with its own id, its own name and its own creation (§8.1); a
 * transformation leaves exactly one object, the one that went in. Neither is the other's special
 * case, which is why the two are different events rather than one with a flag.
 *
 * <p><b>Only the ledger writes one.</b> {@link ArtifactLedger#transform} rewrites the slot and
 * appends this in one operation, so a save can never hold an object that changed form with no
 * account of the change.
 */
public record Transformation(ArtifactId artifact, Named from, Named to, int year) {
	public static final Codec<Transformation> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			SimIdCodecs.ARTIFACT.fieldOf("artifact").forGetter(Transformation::artifact),
			Named.CODEC.fieldOf("from").forGetter(Transformation::from),
			Named.CODEC.fieldOf("to").forGetter(Transformation::to),
			Codec.INT.fieldOf("year").forGetter(Transformation::year))
			.apply(instance, Transformation::new));

	public Transformation {
		Objects.requireNonNull(artifact, "artifact");
		Objects.requireNonNull(from, "from");
		Objects.requireNonNull(to, "to");

		if (from.equals(to)) {
			// A row saying a thing became what it already was is not an event, and every fold over
			// the log would count it as one. This is what an armour trim and an anvil repair are:
			// the object comes out of them the same form it went in, and the door above returns
			// without writing rather than filing a row that says nothing (§8.2).
			throw new IllegalArgumentException("artifact " + artifact.display() + " was transformed in "
					+ year + " from " + from + " into the same thing; a transformation changes a form");
		}
	}

	/**
	 * The transformation {@code record} is about to undergo. Reads the origin off the record rather
	 * than taking one, so the row cannot claim the object used to be something it was not.
	 */
	public static Transformation of(ArtifactRecord record, Named form, int year) {
		Objects.requireNonNull(record, "record");
		return new Transformation(record.id(), record.item(), form, year);
	}

	@Override
	public String toString() {
		return "Transformation[" + artifact.display() + " " + from + " -> " + to + ", year " + year
				+ "]";
	}
}
