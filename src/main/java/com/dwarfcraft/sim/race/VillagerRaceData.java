package com.dwarfcraft.sim.race;

import com.dwarfcraft.sim.save.SaveFormat;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Which people each live villager belongs to (§9.1): the side table that makes a race a fact about
 * a vanilla villager rather than a replacement for one.
 *
 * <p><b>Why a table beside the entity and not a field on it.</b> The surveyed race mod registered
 * nine entity types alongside {@code Villager} and paid for it with every vanilla system the
 * entity used to be part of — profession levelling, the trade-lock and restock cycle, price drift,
 * job-site claiming, the whole point-of-interest path. Subclassing costs the same bill in a
 * different currency, since a subclass is not what village mechanics, structure spawns or curing
 * produce. So the carrier stays the vanilla villager, untouched and unwrapped, and everything the
 * simulation wants to say about it is said here — the rule already applied to sites and to written
 * works.
 *
 * <p><b>One race per villager, forever.</b> {@link #assign} refuses to overwrite an existing row
 * with a different race rather than quietly reseating one: a villager whose people changed under a
 * player is a bug two systems upstream, and the symptom of allowing it — a lineage whose members
 * disagree about what they are — surfaces nowhere near the write that caused it.
 *
 * <p>The table is keyed by uuid and holds no entity (§S2.1), so a row for a villager standing in an
 * unloaded chunk is as readable as one for a villager in front of the player. Nothing here ticks;
 * this is a lookup, and the row costs what a map probe costs.
 *
 * <p><b>Rows outlive their villagers until something forgets them.</b> {@link #forget} is the whole
 * of that, and {@link VillagerRaceLifecycle} is what calls it — death drops a row, and conversion
 * moves one, since zombifying and curing each mint a fresh uuid for the same person. A stale row
 * left by a path neither hook covers is harmless rather than wrong: uuids are not reissued, so it
 * can never be read as somebody else.
 */
public class VillagerRaceData extends SavedData {
	public static final int DATA_VERSION = 1;

	private static final Codec<List<VillagerRace>> ENTRIES_CODEC =
			VillagerRace.CODEC.listOf().validate(VillagerRaceData::rejectDuplicates);

	private static final MapCodec<VillagerRaceData> V1 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			ENTRIES_CODEC.optionalFieldOf("villagers", List.of()).forGetter(VillagerRaceData::entries))
			.apply(instance, VillagerRaceData::new));

	public static final SaveFormat<VillagerRaceData> FORMAT =
			SaveFormat.writing(DATA_VERSION, V1).build();

	public static final Codec<VillagerRaceData> CODEC = FORMAT.codec();

	/** Iteration order is never observed; {@link #entries()} sorts so encoding is stable. */
	private final Map<UUID, Identifier> races = new HashMap<>();

	public VillagerRaceData() {
	}

	private VillagerRaceData(List<VillagerRace> entries) {
		for (VillagerRace entry : entries) {
			races.put(entry.villager(), entry.race());
		}
	}

	/**
	 * Records that the villager with entity uuid {@code villager} is of {@code race}, and answers
	 * whether that was news. Server thread only.
	 *
	 * <p>Idempotent: assigning the race a villager already has writes nothing and does not mark the
	 * file dirty, so a caller that cannot cheaply tell whether it has run before may simply run
	 * again. Assigning a <em>different</em> race throws — see the class note.
	 */
	public boolean assign(UUID villager, Identifier race) {
		Objects.requireNonNull(villager, "villager");
		Objects.requireNonNull(race, "race");

		Identifier existing = races.get(villager);

		if (race.equals(existing)) {
			return false;
		}

		if (existing != null) {
			throw new IllegalStateException("villager " + villager + " is already " + existing
					+ " and cannot be reassigned to " + race + "; a race is settled once per person "
					+ "(§9.1), so this is a second assignment upstream rather than a change of mind");
		}

		races.put(villager, race);
		setDirty();
		return true;
	}

	/**
	 * The people {@code villager} belongs to, or an absence for a villager the simulation has never
	 * assigned one — which is every villager in a world that predates this table, and the ordinary
	 * state of a villager spawned by a structure the bridge has not reached.
	 *
	 * <p>An id rather than a {@link Race}: resolve it against the loaded {@link Races} at the point
	 * of use, so a row written under a race a pack has since removed still reads.
	 */
	public Optional<Identifier> raceOf(UUID villager) {
		return Optional.ofNullable(races.get(Objects.requireNonNull(villager, "villager")));
	}

	/** Whether {@code villager} has a race on the record. */
	public boolean isAssigned(UUID villager) {
		return races.containsKey(Objects.requireNonNull(villager, "villager"));
	}

	/**
	 * Drops {@code villager}'s row, answering whether there was one. The only removal there is, and
	 * deliberately not a tombstone: this table says what a villager standing in the world is, and a
	 * villager who no longer exists is not a historical record — whatever of them history keeps is
	 * kept by the figure ledger, which is where the tombstone rule lives.
	 */
	public boolean forget(UUID villager) {
		if (races.remove(Objects.requireNonNull(villager, "villager")) == null) {
			return false;
		}

		setDirty();
		return true;
	}

	/** How many villagers the world has assigned a race. */
	public int size() {
		return races.size();
	}

	/** Every row, ordered so an unchanged table always encodes to identical bytes. */
	public List<VillagerRace> entries() {
		List<VillagerRace> entries = new ArrayList<>(races.size());

		for (Map.Entry<UUID, Identifier> row : races.entrySet()) {
			entries.add(new VillagerRace(row.getKey(), row.getValue()));
		}

		entries.sort(Comparator.comparing(VillagerRace::villager));
		return List.copyOf(entries);
	}

	/**
	 * Two rows for one villager are two answers to a question that has one, and picking either would
	 * make which race a villager is depend on map iteration order. Refused at the format, so the
	 * integrity check catches it at load rather than a player meeting it as a villager who changes
	 * people between sessions (§S6.5).
	 */
	private static DataResult<List<VillagerRace>> rejectDuplicates(List<VillagerRace> entries) {
		Set<UUID> seen = new HashSet<>();

		for (VillagerRace entry : entries) {
			if (!seen.add(entry.villager())) {
				return DataResult.error(() -> "villager " + entry.villager() + " is assigned a race "
						+ "twice");
			}
		}

		return DataResult.success(entries);
	}
}
