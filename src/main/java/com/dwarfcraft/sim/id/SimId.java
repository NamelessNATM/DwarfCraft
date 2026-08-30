package com.dwarfcraft.sim.id;

import java.util.UUID;

/**
 * A simulation identity. Implementations are distinct types on purpose: a {@link SiteId} must not
 * be passable where a {@link FigureId} is expected, because a mixed-up reference in the ledger is
 * unrecoverable once saved.
 *
 * <p>Accept {@code SimId} only where the code genuinely does not care which kind it holds (logging,
 * generic index keys). Everywhere else name the concrete type.
 */
public sealed interface SimId permits RegionId, FigureId, SiteId, WorkId, EventId, EntityId, WarId, ArtifactId, SeatId {
	/** The underlying value. Two ids of different kinds never share a uuid. */
	UUID uuid();

	IdKind kind();

	/** Stable display form, e.g. {@code FIG:5f0b...}. Used by logs and debug commands. */
	default String display() {
		return kind().prefix() + ":" + uuid();
	}
}
