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
import java.util.Optional;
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
 * <p><b>A row is a record, and a record can be empty.</b> Most figures have no row: nothing is
 * stored for someone until they are taught something or somebody opens a record for them
 * ({@link #enroll}), because storing an empty pool per minted figure would put a row in this file
 * for every person the world ever produced. But <em>having no record</em> and <em>having an empty
 * one</em> are two states, not one, and §2.4 refuses composition on the first while the second
 * writes essays. {@link #record} is the question that tells them apart and {@link #enroll} is what
 * puts the world in the second; {@link #pool} collapses them deliberately, for the readers —
 * {@link #holds}, page generation, dialogue gates — that only ever ask what somebody knows.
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

	/**
	 * What {@code reader} knows. Empty for someone who has read nothing; never null, never a load.
	 *
	 * <p><b>Answers {@link KnowledgePool#EMPTY} for a figure with no record at all</b>, which is the
	 * right answer to <em>what do they know</em> and the wrong one to <em>does the world hold a
	 * record for them</em>. Ask {@link #record} if the difference is one you act on; §2.4's form
	 * choice is the caller that does.
	 */
	public KnowledgePool pool(FigureId reader) {
		return readers.getOrDefault(Objects.requireNonNull(reader, "reader"), KnowledgePool.EMPTY);
	}

	/**
	 * {@code reader}'s record, or empty if the world holds none for them — the distinction §2.4
	 * refuses on, made here rather than left to whoever reads {@link #pool}.
	 *
	 * <p>A present record may itself be {@link KnowledgePool#EMPTY}: that is somebody the world
	 * knows of who has learned nothing, and they compose as readily as a scholar does.
	 */
	public Optional<KnowledgePool> record(FigureId reader) {
		return Optional.ofNullable(readers.get(Objects.requireNonNull(reader, "reader")));
	}

	/**
	 * Opens an empty record for {@code reader}, and answers whether that was new.
	 *
	 * <p>The only producer of a record that is present and empty, and the counterpart to
	 * {@link #record}: a store that could report a state it can never be put in would be reporting a
	 * distinction it does not really hold. Whoever decides that a figure is somebody the world has
	 * heard of calls this — it is a decision about people, not about knowledge, so it is not made
	 * here and not made per mint.
	 *
	 * <p>{@code Reading.read} is that caller, and the only honest one: having read published
	 * literature is what the world has heard of you for. DF gets the same relation for free by
	 * keeping readership inside the profile; we call this instead.
	 *
	 * <p>Never clobbers: a reader who already knows something keeps what they know.
	 */
	public boolean enroll(FigureId reader) {
		Objects.requireNonNull(reader, "reader");

		if (readers.putIfAbsent(reader, KnowledgePool.EMPTY) != null) {
			return false;
		}

		setDirty();
		return true;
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

	/** How many figures the world holds a record for, learned or empty. */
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
