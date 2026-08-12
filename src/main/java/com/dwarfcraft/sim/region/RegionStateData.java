package com.dwarfcraft.sim.region;

import com.dwarfcraft.sim.save.SaveFormat;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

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

/**
 * Where a dirty region's state goes when it is evicted, and where it comes back from (§S6.3).
 *
 * <p>Only regions that were written to appear here. A clean region is dropped and re-derived, so it
 * has no entry, and a world nobody has simulated writes no file at all — {@link SavedData} is
 * flushed only once dirty, and nothing here dirties except an actual write-back.
 *
 * <p>Entries are never removed. A region that has been simulated stays simulated; forgetting the
 * year would let a later pass recompute from the wrong baseline, which is the one thing §S6.4 says
 * this must survive.
 */
public class RegionStateData extends SavedData {
	public static final int DATA_VERSION = 1;

	private static final Codec<List<Entry>> ENTRIES_CODEC =
			Entry.CODEC.listOf().validate(RegionStateData::rejectDuplicates);

	private static final MapCodec<RegionStateData> V1 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			ENTRIES_CODEC.optionalFieldOf("regions", List.of()).forGetter(RegionStateData::entries))
			.apply(instance, RegionStateData::new));

	public static final SaveFormat<RegionStateData> FORMAT = SaveFormat.writing(DATA_VERSION, V1).build();

	public static final Codec<RegionStateData> CODEC = FORMAT.codec();

	/** Region to last simulated year. Iteration order is never observed; encoding sorts. */
	private final Map<RegionPos, Integer> years = new HashMap<>();

	public RegionStateData() {
	}

	private RegionStateData(List<Entry> entries) {
		for (Entry entry : entries) {
			years.put(entry.pos(), entry.lastSimulatedYear());
		}
	}

	/**
	 * The state to restore over a freshly derived region, or empty if this region has never been
	 * written back — which is the common case and means the derived copy is the whole truth.
	 */
	public Optional<RegionState> load(RegionPos pos) {
		Integer year = years.get(Objects.requireNonNull(pos, "pos"));
		return year == null ? Optional.empty() : Optional.of(RegionState.loaded(year));
	}

	/**
	 * Writes a dirty region out and marks it clean. Called by the eviction path and by the flush at
	 * save time; clearing the flag here is what makes "written" and "clean" the same event.
	 */
	void flush(RegionPos pos, RegionState state) {
		Objects.requireNonNull(pos, "pos");

		if (!state.isDirty()) {
			return;
		}

		state.lastSimulatedYear().ifPresent(year -> {
			years.put(pos, year);
			setDirty();
		});

		state.clearDirty();
	}

	/**
	 * The year a pass for {@code pos} must start from, whether or not the region has ever been
	 * written back. A region with no entry has never been simulated and starts at
	 * {@link RegionState#FIRST_YEAR} — the one case where "from zero" is the right answer.
	 */
	public int baselineFor(RegionPos pos) {
		Integer year = years.get(Objects.requireNonNull(pos, "pos"));
		return year == null ? RegionState.FIRST_YEAR : year;
	}

	public boolean contains(RegionPos pos) {
		return years.containsKey(Objects.requireNonNull(pos, "pos"));
	}

	public int size() {
		return years.size();
	}

	/** Every entry, ordered by position so an unchanged save always encodes to identical bytes. */
	public List<Entry> entries() {
		List<Entry> entries = new ArrayList<>(years.size());

		for (Map.Entry<RegionPos, Integer> year : years.entrySet()) {
			entries.add(new Entry(year.getKey(), year.getValue()));
		}

		entries.sort(Comparator.comparingInt((Entry entry) -> entry.pos().x())
				.thenComparingInt(entry -> entry.pos().z()));
		return entries;
	}

	/**
	 * Two entries for one region are ambiguous about how far it has been simulated, and whichever
	 * loaded last would win. Refuse rather than pick, since picking the lower one re-runs years.
	 */
	private static DataResult<List<Entry>> rejectDuplicates(List<Entry> entries) {
		Set<RegionPos> seen = new HashSet<>(entries.size());

		for (Entry entry : entries) {
			if (!seen.add(entry.pos())) {
				return DataResult.error(() -> "duplicate region state for " + entry.pos());
			}
		}

		return DataResult.success(entries);
	}

	/** One region's written-back state. */
	public record Entry(RegionPos pos, int lastSimulatedYear) {
		static final Codec<Entry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				RegionPos.CODEC.fieldOf("pos").forGetter(Entry::pos),
				Codec.INT.fieldOf("lastSimulatedYear").forGetter(Entry::lastSimulatedYear))
				.apply(instance, Entry::new));

		public Entry {
			Objects.requireNonNull(pos, "pos");
		}
	}
}
