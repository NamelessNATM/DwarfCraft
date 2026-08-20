package com.dwarfcraft.sim.id;

import java.util.Objects;
import java.util.UUID;

/**
 * Identifies a site government: the entity derived from a civilization when that civilization founds
 * a site (§S3.5, §59.8).
 *
 * <p>An {@link EntityId}, and it has to be. A site government is what holds the first of a year-1
 * founding's two entity-site links — the {@code residence} tie that makes it the site's owner — and
 * that link's owner is a historical entity rather than a civilization (§59.9). It is also a thing a
 * figure can belong to, so it occupies the same primary-entity slot a civilization does.
 *
 * <h2>Named by the site and an ordinal, not by the world</h2>
 *
 * <p>A {@link CivId} hangs off the world because a civilization spans regions and outlives them. A
 * government does neither: it is minted atomically with one founding of one site, and the tuple that
 * names it is that site plus how many governments the site has had.
 *
 * <p><b>The ordinal is load-bearing and is not always zero.</b> Conquest mints a <em>fresh</em>
 * government rather than transferring the existing one, so governments accumulate and a site that
 * has changed hands three times has named three of them (§S3.5). An id derived from the site alone
 * would make the second one collide with the first, which is the shape a "one government per site"
 * assumption takes once it is written into a derivation.
 *
 * <p>It is deliberately <em>not</em> derived from the civilization that made it. §S3.5.1's snapshot
 * has no back-reference — the parent is a parameter, used and discarded — and an id that encoded the
 * parent would be that reference smuggled into the one field nothing can ever migrate.
 */
public record GovernmentId(UUID uuid) implements EntityId {
	public GovernmentId {
		Objects.requireNonNull(uuid, "uuid");
	}

	/** The id of the {@code ordinal}-th government {@code site} has had. */
	public static GovernmentId of(SiteId site, long ordinal) {
		return new GovernmentId(SimIds.derive(IdKind.GOVERNMENT, site, ordinal));
	}

	/** Reconstructs an id from persisted or transmitted bytes. Does not verify derivation. */
	public static GovernmentId fromUuid(UUID uuid) {
		return new GovernmentId(uuid);
	}

	@Override
	public IdKind kind() {
		return IdKind.GOVERNMENT;
	}

	@Override
	public String toString() {
		return display();
	}
}
