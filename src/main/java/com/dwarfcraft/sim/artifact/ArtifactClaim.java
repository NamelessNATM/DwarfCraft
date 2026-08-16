package com.dwarfcraft.sim.artifact;

import com.dwarfcraft.sim.history.Span;
import com.dwarfcraft.sim.id.ArtifactId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Objects;

/**
 * One claimant wanting one object, and why (Artifacts §4).
 *
 * <p><b>This is the claimant's side of the claim</b>, and it is where the type lives (Artifacts
 * §3.2). The artifact's record mirrors back the bare id of whoever holds this and nothing more, so
 * answering "whose is this" is an outward walk — id in the list, resolve the claimant, read the type
 * off them — and there is never a second copy of the type to go stale on the write that changed one
 * side and not the other.
 *
 * <p>Two bare ids and a type: nothing here is a pointer, for the reason nothing on the record is
 * one. The claimant may be dead, culled or in an unloaded region and the artifact may be lost, and
 * the claim says the same thing either way (Artifacts §3.3).
 *
 * <h2>Renouncing is a date, not a deletion</h2>
 *
 * <p>{@link #span} is the years the claim was held. Giving it up closes the span and re-claiming
 * opens it again, so <b>the record of having wanted something survives no longer wanting it</b> —
 * which is what makes "the mountainhomes stopped claiming the crown in 140" a thing the world can
 * still say in 300. A claim dropped from the table instead would leave the only trace on the
 * artifact's mirror, which is a set of ids and cannot hold a date.
 *
 * <p><b>Re-claiming keeps the year it was first filed under.</b> The same rule as a link recorded
 * twice ({@link com.dwarfcraft.sim.figure.RelationLedger#install}): the earlier fact is the true one,
 * and a re-claim that restamped the date would rewrite when a civilization started wanting a thing to
 * match when it said so again. What is lost is the gap in the middle — one claim is one span, not a
 * log of them — and that is a deliberate bound on a table that grows with simulated time.
 *
 * @param claimant who wants it
 * @param artifact what they want
 * @param kind why, read once when a motivation is created and then discarded (Artifacts §4.2)
 * @param span the years the claim has been held, open while it still is
 */
public record ArtifactClaim(ClaimantId claimant, ArtifactId artifact, ClaimKind kind, Span span) {
	public static final Codec<ArtifactClaim> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			ClaimantId.CODEC.fieldOf("claimant").forGetter(ArtifactClaim::claimant),
			SimIdCodecs.ARTIFACT.fieldOf("artifact").forGetter(ArtifactClaim::artifact),
			ClaimKind.CODEC.fieldOf("kind").forGetter(ArtifactClaim::kind),
			Span.CODEC.forGetter(ArtifactClaim::span))
			.apply(instance, ArtifactClaim::new));

	/**
	 * The pairing in Artifacts §4.1's table is checked here and nowhere else, which is what stops it
	 * being a rule each writer remembers separately: a figure cannot hold regalia and a civilization
	 * cannot hold a personal treasure, in the file or in memory.
	 */
	public ArtifactClaim {
		Objects.requireNonNull(claimant, "claimant");
		Objects.requireNonNull(artifact, "artifact");
		Objects.requireNonNull(kind, "kind");
		Objects.requireNonNull(span, "span");

		if (kind.heldBy() != claimant.kind()) {
			throw new IllegalArgumentException(claimant + " cannot hold " + artifact.display() + " as "
					+ kind + "; a " + kind + " is held by a "
					+ kind.heldBy().getSerializedName() + " (Artifacts §4.1)");
		}
	}

	/** A claim filed in {@code year} and not yet given up. */
	public static ArtifactClaim filed(ClaimantId claimant, ArtifactId artifact, ClaimKind kind, int year) {
		return new ArtifactClaim(claimant, artifact, kind, Span.opened(year));
	}

	/**
	 * This claim, given up in {@code year}.
	 *
	 * @throws IllegalStateException if it was already renounced — {@link Span#ending}'s own refusal,
	 *     and the right one: two dates for when somebody stopped wanting a thing cannot be told apart
	 *     later. {@link ArtifactLedger#renounce} answers {@code false} rather than reaching here.
	 */
	public ArtifactClaim renounced(int year) {
		return new ArtifactClaim(claimant, artifact, kind, span.ending(year));
	}

	/**
	 * This claim, held again, from the year it was first filed — <b>re-claiming un-renounces</b>.
	 *
	 * <p>The type is replaced rather than kept, because a claimant who wants a thing again may want
	 * it for a different reason: an object claimed as a treasure and later sanctified is the same
	 * claimant on the same object, and the second claim is the live one.
	 */
	public ArtifactClaim reclaimed(ClaimKind reason) {
		return new ArtifactClaim(claimant, artifact, reason, Span.opened(span.from()));
	}

	/** Whether it is still held. */
	public boolean isHeld() {
		return span.isOpen();
	}

	/** Whether it was held in {@code year} — the question a founding pass at year 40 asks. */
	public boolean heldIn(int year) {
		return span.contains(year);
	}

	@Override
	public String toString() {
		return claimant + " claims " + artifact.display() + " as " + kind + " (" + span + ")";
	}
}
