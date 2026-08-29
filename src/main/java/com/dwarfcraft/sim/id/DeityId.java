package com.dwarfcraft.sim.id;

import java.util.Objects;
import java.util.UUID;

/**
 * Identifies a god: the third {@link EntityId}, and the target of the one {@code DEITY} link every
 * founder of a settlement is minted with (§59.7).
 *
 * <h2>Named by the civilization and an ordinal</h2>
 *
 * <p>A pantheon belongs to a people's polity — the gods a civilization's members worship are its
 * own, and two civilizations of one race founded in one world do not share them. So the tuple that
 * names a god is a {@link CivId} plus its position in that civilization's pantheon, which is the
 * same shape {@link GovernmentId} takes over a site.
 *
 * <p><b>Nothing derives a deity id from a world seed directly</b>, and that is what keeps a
 * pantheon reproducible without being stored: the civ id already carries the seed and the
 * civilization's ordinal (§A8), so the n-th god of the n-th civilization of a world is one hash of
 * two numbers the founding already holds.
 *
 * <p>An {@link EntityId} because a figure belongs to a god the way it belongs to a civilization —
 * one entry in the same link list, at a strength of its own — and because §E4's value chain will
 * one day resolve a worshipper's inherited values through their god the way it resolves a citizen's
 * through their polity. It does not do so today: a pantheon carries no value block, and
 * {@code CivEntityValues} says so in the arm rather than by falling through.
 */
public record DeityId(UUID uuid) implements EntityId {
	public DeityId {
		Objects.requireNonNull(uuid, "uuid");
	}

	/** The id of the {@code ordinal}-th god in {@code civ}'s pantheon. */
	public static DeityId of(CivId civ, long ordinal) {
		return new DeityId(SimIds.derive(IdKind.DEITY, civ, ordinal));
	}

	/** Reconstructs an id from persisted or transmitted bytes. Does not verify derivation. */
	public static DeityId fromUuid(UUID uuid) {
		return new DeityId(uuid);
	}

	@Override
	public IdKind kind() {
		return IdKind.DEITY;
	}

	@Override
	public String toString() {
		return display();
	}
}
