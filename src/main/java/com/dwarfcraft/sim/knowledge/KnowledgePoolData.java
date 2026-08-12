package com.dwarfcraft.sim.knowledge;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SimIdCodecs;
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
import java.util.Set;

/**
 * What everyone in the world knows: one {@link KnowledgePool} per figure who has learned anything
 * (§2.5, §S1).
 *
 * <p><b>Global and resident, like the ledgers rather than like region state.</b> A pool is not a
 * property of where its holder lives: a book read in one region is still known in the next, and a
 * figure whose region has been evicted is still someone a conversation can quote. It is also what
 * makes reading survive the eviction it has to — the whole point of §2.5 is that the knowledge
 * persists whether or not you still hold the book, and a region-scoped pool would lose it the first
 * time the reader walked away.
 *
 * <p><b>Only readers are stored.</b> A figure who has learned nothing has no entry, and
 * {@link #pool} answers {@link KnowledgePool#EMPTY} for them — which is the same answer as for a
 * figure nobody has ever heard of. Nothing needs the two told apart, and storing an empty pool per
 * minted figure would put a row in this file for every person the world ever produced.
 *
 * <p><b>No tombstone interaction.</b> Nothing here is cleaned up when a figure is tombstoned. A
 * pool is a few bytes, there is no repair pass anywhere in §2, and a dead author's pool is what the
 * narrator reads to write in their voice (§2.3) — deleting it would delete the past.
 *
 * <p>Ops live on the data rather than in a wrapper, as {@code PopulationPoolData}'s do: granting is
 * one map write, and a wrapper would exist only to forward it.
 */
public class KnowledgePoolData extends SavedData {
	public static final int DATA_VERSION = 1;

	private static final Codec<List<Held>> POOLS_CODEC =
			Held.CODEC.listOf().validate(KnowledgePoolData::onePoolPerReader);

	private static final MapCodec<KnowledgePoolData> V1 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			POOLS_CODEC.optionalFieldOf("readers", List.of()).forGetter(KnowledgePoolData::pools))
			.apply(instance, KnowledgePoolData::new));

	public static final SaveFormat<KnowledgePoolData> FORMAT = SaveFormat.writing(DATA_VERSION, V1).build();

	public static final Codec<KnowledgePoolData> CODEC = FORMAT.codec();

	/** Iteration order is never observed; {@link #pools()} sorts so encoding is stable. */
	private final Map<FigureId, KnowledgePool> readers = new HashMap<>();

	public KnowledgePoolData() {
	}

	private KnowledgePoolData(List<Held> pools) {
		for (Held held : pools) {
			readers.put(held.reader(), held.pool());
		}
	}

	/** What {@code reader} knows. Empty for someone who has read nothing; never null, never a load. */
	public KnowledgePool pool(FigureId reader) {
		return readers.getOrDefault(Objects.requireNonNull(reader, "reader"), KnowledgePool.EMPTY);
	}

	/**
	 * Teaches {@code reader} what {@code grant} carries, and answers whether any of it was new.
	 *
	 * <p>Idempotent, and that is the design: reading the same book twice teaches nothing the second
	 * time, so the file is not marked dirty and a world where everyone re-reads their library saves
	 * exactly what it saved before.
	 */
	public boolean grant(FigureId reader, KnowledgeGrant grant) {
		Objects.requireNonNull(reader, "reader");
		Objects.requireNonNull(grant, "grant");

		KnowledgePool before = pool(reader);
		KnowledgePool after = before.with(grant);

		if (after == before) {
			return false;
		}

		readers.put(reader, after);
		setDirty();
		return true;
	}

	/** Whether {@code reader} knows {@code flag} — the question §S1's dialogue gate asks. */
	public boolean holds(FigureId reader, KnowledgeFlag flag) {
		return pool(reader).holds(flag);
	}

	/** How many figures have learned anything at all. */
	public int size() {
		return readers.size();
	}

	/** Every pool, ordered by reader so an unchanged file always encodes to identical bytes. */
	public List<Held> pools() {
		List<Held> held = new ArrayList<>(readers.size());
		readers.forEach((reader, pool) -> held.add(new Held(reader, pool)));
		held.sort(Comparator.comparing(entry -> entry.reader().uuid()));
		return List.copyOf(held);
	}

	/** One reader and what they know. */
	public record Held(FigureId reader, KnowledgePool pool) {
		public static final Codec<Held> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				SimIdCodecs.FIGURE.fieldOf("reader").forGetter(Held::reader),
				KnowledgePool.CODEC.fieldOf("knows").forGetter(Held::pool))
				.apply(instance, Held::new));

		public Held {
			Objects.requireNonNull(reader, "reader");
			Objects.requireNonNull(pool, "pool");
		}
	}

	/**
	 * Two pools under one reader is unrecoverable ambiguity: which one survives would depend on file
	 * order, and the difference between them is what somebody knows. Refuse the save instead.
	 */
	private static DataResult<List<Held>> onePoolPerReader(List<Held> pools) {
		Set<FigureId> seen = new HashSet<>(pools.size());

		for (Held held : pools) {
			if (!seen.add(held.reader())) {
				return DataResult.error(() -> "duplicate knowledge pool for "
						+ held.reader().display());
			}
		}

		return DataResult.success(pools);
	}
}
