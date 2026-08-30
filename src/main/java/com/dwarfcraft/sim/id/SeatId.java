package com.dwarfcraft.sim.id;

import net.minecraft.resources.Identifier;

import java.util.Objects;
import java.util.UUID;

/**
 * Identifies one seat: one of the places an office of an entity has for somebody to sit in (§60.1).
 *
 * <p>An entity's offices are a roster of declarations until a pass materialises them; a seat is what
 * that pass allocates, and it exists whether or not anyone holds it. So a seat is named by the triple
 * that produces it — the entity, the office its roster declared, and which of that office's seats
 * this is.
 *
 * <h2>Derived, not counted</h2>
 *
 * <p>DF walks a per-entity seat counter and stores the number it hands out. We do not, for the reason
 * every other id in this tree is a hash: a stored counter is a field to migrate and a value the
 * record cannot re-derive, and an id that cannot be re-derived is one a later reader has to trust
 * rather than check. The id of a seat in year 200 is a function of the committed record alone —
 * {@link com.dwarfcraft.sim.office.Seat#id()} recomputes it from three components that are on disk.
 *
 * <p><b>The office is part of the name, and that is what makes this the first id whose tuple carries
 * a datapack id rather than an ordinal.</b> Numbering the offices instead — seat 0, 1, 2 of this
 * entity in roster order — would make every seat's identity depend on the order the roster happened
 * to be sorted in, so a pack inserting one office would rename every seat below it. The office's own
 * {@link Identifier} is the one name for it that no pass can shuffle.
 *
 * <p><b>The index is the seat and not the holder.</b> An office declaring several seats gets several
 * indices, and a seat keeps its index across every succession it ever sees: the same seat is retried
 * year after year rather than re-invented, which is the whole reason a vacant seat is a record.
 *
 * <p>Not an {@link EntityId}. Nobody belongs to a seat — they hold it, and what they hold it of is
 * the entity that declared the office.
 */
public record SeatId(UUID uuid) implements SimId {
	public SeatId {
		Objects.requireNonNull(uuid, "uuid");
	}

	/** The id of the {@code index}-th seat of {@code office} that {@code entity} holds open. */
	public static SeatId of(EntityId entity, Identifier office, int index) {
		Objects.requireNonNull(entity, "entity");
		Objects.requireNonNull(office, "office");

		if (index < 0) {
			throw new IllegalArgumentException("seat index " + index + " of " + office + "; an index "
					+ "is which of an office's seats this is and the first one is 0");
		}

		return new SeatId(SimIds.derive(IdKind.SEAT, entity, office.toString(), index));
	}

	/** Reconstructs an id from persisted or transmitted bytes. Does not verify derivation. */
	public static SeatId fromUuid(UUID uuid) {
		return new SeatId(uuid);
	}

	@Override
	public IdKind kind() {
		return IdKind.SEAT;
	}

	@Override
	public String toString() {
		return display();
	}
}
