package com.dwarfcraft.sim.birth;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.save.SaveFormat;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * The stored half of the pregnancy queue: every conception that has happened and no pass has
 * delivered yet (§4.3).
 *
 * <p><b>Always-loaded, for the reason the conception queue is (§S6.2).</b> A pregnancy is a fact
 * about two people in an evictable region, delivered by a later pass — one held in the region that
 * conceived it would be dropped the moment that region was evicted, and the birth would simply never
 * happen with nothing anywhere saying so.
 *
 * <p><b>Small by construction, and smaller than the booking store.</b> Only the bookings that
 * survive their re-validation reach here, and every row is drained by the pass after the one that
 * wrote it. It is a year of pregnancies, not a history of them: what records a birth is the
 * parentage link (§5.2), and this row is gone before that is written.
 *
 * <p><b>It carries a genome, which is the one way it is not the conception queue.</b> The father's
 * genes are snapshotted here (§4.3), so a row costs what {@link com.dwarfcraft.sim.gene.Genome}
 * costs — nothing at all while no shipped race declares a trait (§D3), and a few bytes per trait
 * once one does.
 *
 * <p>This class holds records and nothing else; {@link PregnancyQueue} owns the operations, because
 * a {@link SavedData} has to be no-arg constructible.
 */
public class PregnancyQueueData extends SavedData {
	public static final int DATA_VERSION = 1;

	private static final Codec<List<Pregnancy>> ENTRIES_CODEC =
			Pregnancy.CODEC.listOf().validate(PregnancyQueueData::rejectDuplicates);

	private static final MapCodec<PregnancyQueueData> V1 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			ENTRIES_CODEC.optionalFieldOf("expecting", List.of()).forGetter(PregnancyQueueData::entries))
			.apply(instance, PregnancyQueueData::new));

	public static final SaveFormat<PregnancyQueueData> FORMAT =
			SaveFormat.writing(DATA_VERSION, V1).build();

	public static final Codec<PregnancyQueueData> CODEC = FORMAT.codec();

	/** Insertion-ordered so a session's own reads are stable; {@link #entries()} sorts for the file. */
	private final Map<FigureId, Pregnancy> expecting = new LinkedHashMap<>();

	public PregnancyQueueData() {
	}

	private PregnancyQueueData(List<Pregnancy> entries) {
		for (Pregnancy pregnancy : entries) {
			expecting.putIfAbsent(pregnancy.mother(), pregnancy);
		}
	}

	/** Whether this mother is already expecting. The question the drain's idempotence turns on. */
	boolean contains(FigureId mother) {
		return expecting.containsKey(Objects.requireNonNull(mother, "mother"));
	}

	/** Writes {@code pregnancy}. {@link PregnancyQueue} is what decides it may be written at all. */
	void put(Pregnancy pregnancy) {
		expecting.putIfAbsent(pregnancy.mother(), pregnancy);
		setDirty();
	}

	/**
	 * Forgets a pregnancy, and answers whether there was one. A pregnancy is spent by the pass it was
	 * owed to, delivered or not (§4.3).
	 */
	boolean remove(FigureId mother) {
		if (expecting.remove(Objects.requireNonNull(mother, "mother")) == null) {
			return false;
		}

		setDirty();
		return true;
	}

	/** How many pregnancies are waiting. */
	public int size() {
		return expecting.size();
	}

	/** Every pregnancy, in a fixed order so an unchanged queue always encodes to identical bytes. */
	public List<Pregnancy> entries() {
		List<Pregnancy> entries = new ArrayList<>(expecting.values());
		entries.sort(Comparator.comparing(pregnancy -> pregnancy.mother().uuid()));
		return entries;
	}

	/**
	 * Two rows for one mother is unrecoverable ambiguity: which father survives would depend on file
	 * order, and both rows would be delivered as two children at once.
	 */
	private static DataResult<List<Pregnancy>> rejectDuplicates(List<Pregnancy> entries) {
		Set<FigureId> seen = new HashSet<>(entries.size());

		for (Pregnancy pregnancy : entries) {
			if (!seen.add(pregnancy.mother())) {
				return DataResult.error(() -> "duplicate pregnancy for " + pregnancy);
			}
		}

		return DataResult.success(entries);
	}
}
