package com.dwarfcraft.sim.artifact;

import net.minecraft.resources.Identifier;

import java.util.Objects;

/**
 * The fact that worldgen composition proxied a work, and the one argument
 * {@link ArtifactLedger#register} accepts.
 *
 * <p><b>This class is §2.4's asymmetry expressed as a type.</b> Worldgen composition mints a proxy;
 * live composition does not. It has no public constructor and no public factory, and the only code
 * that can build one is {@link WorldgenProxyMint}, next door — so a live composition path, present
 * or future, cannot enter a proxy into the world at all. Not "should not": cannot, because it
 * cannot produce the argument.
 *
 * <p>The obvious implementation mints on every composition, from the shared
 * {@link com.dwarfcraft.sim.work.Library} seam that both clocks run through, and it is wrong in a
 * way nothing would report: every player-written book would acquire a locatable proxy, the belief
 * layer would stop being attached to a bounded set, and §2.7's promise that a book written during
 * play is exactly as unfindable as it should be would quietly fail. The asymmetry <em>is</em> the
 * design, which is why it is a compiler rule here rather than a convention, in the same way
 * {@link com.dwarfcraft.sim.profession.ProfessionTaken} makes §S3.2's one door one.
 */
public final class Proxied {
	private final Identifier occasion;
	private final ArtifactRecord record;

	private Proxied(Identifier occasion, ArtifactRecord record) {
		this.occasion = Objects.requireNonNull(occasion, "occasion");
		this.record = Objects.requireNonNull(record, "record");
	}

	/** Package-private on purpose: the worldgen mints are the only things that may say this. */
	static Proxied of(Identifier occasion, ArtifactRecord record) {
		return new Proxied(occasion, record);
	}

	/** What is about to be entered into the ledger. Nothing is recorded until register returns. */
	public ArtifactRecord record() {
		return record;
	}

	/**
	 * Which of Artifacts §9.1's triggers minted this — a work composed, a volume copied.
	 *
	 * <p><b>The event, never the object</b> (§1.1): the same word the naming layer is keyed on, and
	 * the same id, so a trigger that draws a name out of the object register does it under the key it
	 * is counted under ({@link CopyMint#OCCASION}). A trigger whose objects are named some other way
	 * still has one — composition names a manuscript by its work's own title (§8.1), and *a work was
	 * composed* is no less the reason it was named.
	 *
	 * <p><b>It is carried rather than stored.</b> Nothing on the record says which act made it, and
	 * this is not a back door to that: a proxy exists only between its mint and its install, and the
	 * commit stage reads this to say what a founding produced (§9.1) rather than to decide anything
	 * about the object. Which is also why a founding can report per-trigger counts without the ledger
	 * gaining a field every trigger has to be taught to write.
	 */
	public Identifier occasion() {
		return occasion;
	}

	/**
	 * By the occasion and the record. A token with identity semantics would make two passes over one
	 * region produce unequal output from equal input, which is the property the region pipeline is
	 * checked on: ids are derived, so the same pass run twice mints the same proxy.
	 */
	@Override
	public boolean equals(Object other) {
		return other instanceof Proxied proxied && occasion.equals(proxied.occasion)
				&& record.equals(proxied.record);
	}

	@Override
	public int hashCode() {
		return Objects.hash(occasion, record);
	}

	@Override
	public String toString() {
		return "Proxied[" + occasion + " " + record + "]";
	}
}
