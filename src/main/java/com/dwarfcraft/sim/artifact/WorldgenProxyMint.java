package com.dwarfcraft.sim.artifact;

import com.dwarfcraft.sim.id.ArtifactId;
import com.dwarfcraft.sim.work.Volumes;
import com.dwarfcraft.sim.work.WorkCarrier;
import com.dwarfcraft.sim.work.WrittenContent;

import java.util.Objects;

/**
 * The one door into the artifact ledger, and the only place a {@link Proxied} exists (§2.4).
 *
 * <p>It is named for the clock it belongs to rather than for what it does, because which clock is
 * the whole content of the rule: <b>worldgen composition mints a proxy, live composition does
 * not.</b> A book written during play has an item and a content record, and nobody holding an
 * opinion about where it is — and that is DF's own asymmetry adopted deliberately, not an
 * unfinished half of the feature (§2.7).
 *
 * <p>Static and stateless. There is nothing to configure here and nothing to hold: minting a proxy
 * is a pure function of a work and an id, which is what lets a re-run of the same pass produce the
 * same proxy and makes the install idempotent for the same reason every other commit is (§S3.5).
 */
public final class WorldgenProxyMint {
	private WorldgenProxyMint() {
	}

	/**
	 * The proxy for a work the generation pass composed: the volume that carries its title page, and
	 * the title the world will know it by.
	 *
	 * <p>The first volume rather than all of them, and rather than a choice: an artifact is one
	 * locatable object (see {@link ArtifactRecord}), and for all but a very long work the first
	 * volume is the whole book.
	 *
	 * <p>Allocating the id is the caller's, minting is this class's. That is the same split as
	 * everywhere else in the region pipeline — an id costs nothing and promises nothing until a
	 * record carrying it is installed (§S3.4).
	 */
	public static Proxied forWorldgen(WrittenContent work, ArtifactId id) {
		Objects.requireNonNull(work, "work");
		Objects.requireNonNull(id, "id");

		// The first volume, named directly rather than bound out of a whole work: the proxy is for
		// the object a player finds, and which volume that is does not depend on how long the work
		// narrates to this load. Minting must not need a narrator (§2.3).
		WorkCarrier first = WorkCarrier.of(work.id(), WorkCarrier.Excerpt.FIRST_VOLUME);
		return Proxied.of(new ArtifactRecord(id, first, work.title()));
	}
}
