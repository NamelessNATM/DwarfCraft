package com.dwarfcraft.sim.office;

import com.dwarfcraft.sim.id.EntityId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.dwarfcraft.sim.save.SaveFormat;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * What a succession pass leaves behind, on disk: every entity's seats and its undrained queue
 * (§60.1, §4.3).
 *
 * <p><b>This is the store {@link Succession} was written against and nothing had.</b> The pass reads
 * a {@link Polity} and returns one; every other component of a polity is rebuilt per pass out of
 * records the world already keeps — the roster from the template, the headcount from the pools, the
 * year from the pass — and these two are the pair that cannot be. A seat is not derivable, because
 * "nobody has ever held this office" and "somebody was carried out of it last year" are two states
 * of the same record and only one of them has an incumbency to be recovered from (§2.1). A queue
 * entry is not derivable either: it is the pair of a seat and the figure who left it, written at the
 * moment the tenure ended, and the moment is what makes the pair one event (§5).
 *
 * <p><b>Always resident, for the link store's reason (§S6.2).</b> A seat belongs to a civilization
 * or to a site government, both of which are world-tier entities founded before any region exists,
 * and the drain at the head of an entity's step runs whether or not the region its capital stands in
 * is loaded. A store hung off a region would answer a year-40 catch-up with an empty queue.
 *
 * <p><b>Small by construction, and it stays small because the queue is drained.</b> One row per
 * entity that has ever been stepped; each row is a seat per declared office — eleven at most on the
 * shipped rosters — and a queue that is emptied by the next pass over that entity (§4.3). It is not
 * a history of successions: who held what over which years is {@link
 * com.dwarfcraft.sim.history.Incumbency}, appended and never rewritten, and this is the current
 * standing that the pass overwrites in place.
 *
 * <p>This class holds records and nothing else; {@link com.dwarfcraft.sim.history.CivSuccession}
 * owns the reads and writes that make a polity out of them, because a {@link SavedData} has to be
 * no-arg constructible.
 */
public class SeatBookData extends SavedData {
	public static final int DATA_VERSION = 1;

	private static final Codec<List<Standing>> ROWS_CODEC =
			Standing.CODEC.listOf().validate(SeatBookData::rejectDuplicates);

	private static final MapCodec<SeatBookData> V1 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			ROWS_CODEC.optionalFieldOf("standing", List.of()).forGetter(SeatBookData::entries))
			.apply(instance, SeatBookData::new));

	public static final SaveFormat<SeatBookData> FORMAT =
			SaveFormat.writing(DATA_VERSION, V1).build();

	public static final Codec<SeatBookData> CODEC = FORMAT.codec();

	/** Insertion-ordered so a session's own reads are stable; {@link #entries()} sorts for the file. */
	private final Map<EntityId, Standing> byEntity = new LinkedHashMap<>();

	public SeatBookData() {
	}

	private SeatBookData(List<Standing> rows) {
		for (Standing row : rows) {
			byEntity.put(row.entity(), row);
		}
	}

	/**
	 * What {@code entity} is standing at: its seats and whatever has been pushed onto its queue since
	 * its last pass.
	 *
	 * <p>An entity nothing has ever stepped answers with an empty standing rather than an absence,
	 * because that is what it <em>is</em> — a polity whose offices are still declarations, which Pass
	 * B materialises the first time it runs (§4.2). The absence that matters is a level up: an id
	 * this world has no civilization for is not a polity at all, and {@link Succession#at} is where
	 * that is answered.
	 */
	public Standing of(EntityId entity) {
		Objects.requireNonNull(entity, "entity");
		return byEntity.getOrDefault(entity, Standing.nothing(entity));
	}

	/**
	 * Writes what a pass or a route left for {@code entity}, replacing the row whole.
	 *
	 * <p>Whole rather than merged, because the pair is one answer: a pass consumes the queue it was
	 * handed and returns the queue that is left (§4.3), so merging the returned queue into the stored
	 * one would re-push every entry the pass had just drained.
	 */
	public void put(EntityId entity, List<Seat> seats, List<Departure> queue) {
		byEntity.put(Objects.requireNonNull(entity, "entity"), new Standing(entity, seats, queue));
		setDirty();
	}

	/** How many entities have ever been stepped. */
	public int size() {
		return byEntity.size();
	}

	/** Every row, in a fixed order so an unchanged book always encodes to identical bytes. */
	public List<Standing> entries() {
		List<Standing> rows = new ArrayList<>(byEntity.values());
		rows.sort(Comparator.comparing(row -> row.entity().uuid()));
		return rows;
	}

	/**
	 * Two rows for one entity is unrecoverable ambiguity: which seats and which queue an entity
	 * stands at would depend on file order, and the loser's queue entries would be tenures that
	 * ended with nothing left saying so.
	 */
	private static DataResult<List<Standing>> rejectDuplicates(List<Standing> rows) {
		Map<EntityId, Standing> seen = new LinkedHashMap<>(rows.size());

		for (Standing row : rows) {
			if (seen.put(row.entity(), row) != null) {
				return DataResult.error(() -> "two rows of seats for " + row.entity().display());
			}
		}

		return DataResult.success(rows);
	}

	/**
	 * One entity's standing: the seats it has materialised and the queue nothing has drained yet.
	 *
	 * @param entity whose these are. On the row rather than only as a map key, so the file is
	 *        readable on its own and so the seats below can be checked against it
	 * @param seats every seat this entity has, including the seats of offices its roster no longer
	 *        names — nothing in this tree deletes a seat (§4.2)
	 * @param queue what has been pushed since the last pass, in the order the seats fell empty (§5)
	 */
	public record Standing(EntityId entity, List<Seat> seats, List<Departure> queue) {
		public static final Codec<Standing> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				SimIdCodecs.ENTITY.fieldOf("entity").forGetter(Standing::entity),
				Seat.CODEC.listOf().optionalFieldOf("seats", List.of()).forGetter(Standing::seats),
				Departure.CODEC.listOf().optionalFieldOf("queue", List.of())
						.forGetter(Standing::queue))
				.apply(instance, Standing::new));

		public Standing {
			Objects.requireNonNull(entity, "entity");
			seats = List.copyOf(Objects.requireNonNull(seats, "seats"));
			queue = List.copyOf(Objects.requireNonNull(queue, "queue"));

			for (Seat seat : seats) {
				// A row holding somebody else's seat would count against this entity's shortfall and
				// leave the real seat unallocated (§4.2) — and Pass B refuses it one layer later,
				// where the file that produced it is no longer in the message.
				if (!seat.entity().equals(entity)) {
					throw new IllegalArgumentException("the seats of " + entity.display()
							+ " include " + seat.id().display() + ", which is "
							+ seat.entity().display() + "'s; nothing in this tree deletes a seat, so "
							+ "an id filed under the wrong entity is a seat that exists twice");
				}
			}
		}

		/** An entity nothing has stepped: offices still declared, no seat materialised, nothing queued. */
		static Standing nothing(EntityId entity) {
			return new Standing(entity, List.of(), List.of());
		}

		@Override
		public String toString() {
			return entity.display() + " (" + seats.size() + " seated, " + queue.size() + " queued)";
		}
	}
}
