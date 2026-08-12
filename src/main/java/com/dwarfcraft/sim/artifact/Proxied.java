package com.dwarfcraft.sim.artifact;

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
	private final ArtifactRecord record;

	private Proxied(ArtifactRecord record) {
		this.record = Objects.requireNonNull(record, "record");
	}

	/** Package-private on purpose: {@link WorldgenProxyMint} is the only thing that may say this. */
	static Proxied of(ArtifactRecord record) {
		return new Proxied(record);
	}

	/** What is about to be entered into the ledger. Nothing is recorded until register returns. */
	public ArtifactRecord record() {
		return record;
	}

	/**
	 * By the record it carries. A token with identity semantics would make two passes over one
	 * region produce unequal output from equal input, which is the property the region pipeline is
	 * checked on: ids are derived, so the same pass run twice mints the same proxy.
	 */
	@Override
	public boolean equals(Object other) {
		return other instanceof Proxied proxied && record.equals(proxied.record);
	}

	@Override
	public int hashCode() {
		return record.hashCode();
	}

	@Override
	public String toString() {
		return "Proxied[" + record + "]";
	}
}
