package com.dwarfcraft.sim.id;

import java.util.Objects;
import java.util.UUID;

/**
 * Identifies an artifact — a single locatable object the world can hold beliefs about (§2.4).
 * Derived from its owning region and a region-local ordinal, see {@link SimIds}.
 *
 * <p>Distinct from {@link WorkId} because they answer different questions. A work is a knowledge
 * object: you know it or you do not, and it has no position, true or believed. An artifact is
 * locatable, and only the small set of works that have one of these is findable at all.
 */
public record ArtifactId(UUID uuid) implements SimId {
	public ArtifactId {
		Objects.requireNonNull(uuid, "uuid");
	}

	/** The id of the {@code localOrdinal}-th artifact owned by {@code region}. */
	public static ArtifactId of(RegionId region, long localOrdinal) {
		return new ArtifactId(SimIds.derive(IdKind.ARTIFACT, region, localOrdinal));
	}

	/** Reconstructs an id from persisted or transmitted bytes. Does not verify derivation. */
	public static ArtifactId fromUuid(UUID uuid) {
		return new ArtifactId(uuid);
	}

	@Override
	public IdKind kind() {
		return IdKind.ARTIFACT;
	}

	@Override
	public String toString() {
		return display();
	}
}
