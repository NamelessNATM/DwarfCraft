package com.dwarfcraft.sim.marriage;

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
 * The stored half of the marriage queue: every match that has been made and not yet honoured
 * (§3.1).
 *
 * <p><b>Always-loaded, for the reason the link store is (§S6.2).</b> A match is a fact about two
 * people who may live in two regions, and a region is evictable — a queue held in the region that
 * scheduled a match would drop it the moment that region was evicted, and the marriage would simply
 * never happen, with nothing anywhere saying so.
 *
 * <p><b>Small by construction.</b> One entry per site per year at most, and each is drained by the
 * pass after the one that made it (§3.1) — the store is a year of matches, not a history of them.
 * Nothing here is a record of who married: that is a link in the relation ledger, written by the
 * finalisation, and this row is gone by then.
 *
 * <p>This class holds records and nothing else; {@link MarriageQueue} owns the operations, because
 * a {@link SavedData} has to be no-arg constructible.
 */
public class MarriageQueueData extends SavedData {
	public static final int DATA_VERSION = 1;

	private static final Codec<List<PendingMarriage>> ENTRIES_CODEC =
			PendingMarriage.CODEC.listOf().validate(MarriageQueueData::rejectDuplicates);

	private static final MapCodec<MarriageQueueData> V1 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			ENTRIES_CODEC.optionalFieldOf("pending", List.of()).forGetter(MarriageQueueData::entries))
			.apply(instance, MarriageQueueData::new));

	public static final SaveFormat<MarriageQueueData> FORMAT =
			SaveFormat.writing(DATA_VERSION, V1).build();

	public static final Codec<MarriageQueueData> CODEC = FORMAT.codec();

	/** Insertion-ordered so a session's own reads are stable; {@link #entries()} sorts for the file. */
	private final Map<PendingMarriage.Pair, PendingMarriage> matches = new LinkedHashMap<>();

	public MarriageQueueData() {
	}

	private MarriageQueueData(List<PendingMarriage> entries) {
		for (PendingMarriage match : entries) {
			matches.putIfAbsent(match.pair(), match);
		}
	}

	/** Whether this pair is already promised. Kind of question the finalisation asks, not the gate. */
	boolean contains(PendingMarriage.Pair pair) {
		return matches.containsKey(Objects.requireNonNull(pair, "pair"));
	}

	/** Writes {@code match}. {@link MarriageQueue} is what decides it may be written at all. */
	void put(PendingMarriage match) {
		matches.putIfAbsent(match.pair(), match);
		setDirty();
	}

	/**
	 * Forgets a match, and answers whether there was one. {@link MarriageQueue} is what decides a
	 * row may go; a promise is spent by the pass it was owed to, married or not (§3.1).
	 */
	boolean remove(PendingMarriage.Pair pair) {
		if (matches.remove(Objects.requireNonNull(pair, "pair")) == null) {
			return false;
		}

		setDirty();
		return true;
	}

	/** How many matches are waiting. */
	public int size() {
		return matches.size();
	}

	/** Every match, in a fixed order so an unchanged queue always encodes to identical bytes. */
	public List<PendingMarriage> entries() {
		List<PendingMarriage> entries = new ArrayList<>(matches.values());
		entries.sort(Comparator.<PendingMarriage, java.util.UUID>comparing(match -> match.one().uuid())
				.thenComparing(match -> match.other().uuid()));
		return entries;
	}

	/**
	 * Two rows for one pair is unrecoverable ambiguity: the surviving due year would depend on file
	 * order, and both rows would be drained as two marriages between the same two people.
	 */
	private static DataResult<List<PendingMarriage>> rejectDuplicates(List<PendingMarriage> entries) {
		Set<PendingMarriage.Pair> seen = new HashSet<>(entries.size());

		for (PendingMarriage match : entries) {
			if (!seen.add(match.pair())) {
				return DataResult.error(() -> "duplicate pending marriage for " + match);
			}
		}

		return DataResult.success(entries);
	}
}
