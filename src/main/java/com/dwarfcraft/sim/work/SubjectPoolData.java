package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.event.Event;
import com.dwarfcraft.sim.event.EventLog;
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
import java.util.function.Predicate;

/**
 * What everyone in the world has to write about: one {@link SubjectPool} per author who has ever
 * looked at the event log (§2.4).
 *
 * <p><b>Persisted, and that is the whole point.</b> A pool held in memory would be re-derived on
 * every load, which is the scan the cache exists to avoid and — because the cursor would restart at
 * zero — would refill the pool from the beginning of history and quietly retitle the books an author
 * had not written yet. The cursor is the part that must survive a save; the entries are what it
 * bought.
 *
 * <p><b>Global and resident, like the knowledge pools beside it</b> (§S6.2): what an author has read
 * of history is not a property of the region they are standing in, and a pool that evicted with a
 * region would be rebuilt by a full rescan the next time that region composed.
 *
 * <p><b>A row appears the first time an author reads the log, even if they take nothing from it.</b>
 * That row is a cursor and an empty pool, and it is the honest record of somebody who has looked at
 * every event in the world and found none of them theirs — asked again after a quiet century, they
 * read only the century. Nothing enrolls anyone here: unlike {@link
 * com.dwarfcraft.sim.knowledge.KnowledgePoolData}, present-and-empty is not a state anything
 * downstream acts on, so there is no reason to be able to put the world in it deliberately.
 *
 * <p><b>No tombstone interaction.</b> A dead author's pool stays. It is what the ledger's edition
 * relation is read against, and there is no repair pass in §2.
 */
public class SubjectPoolData extends SavedData {
	public static final int DATA_VERSION = 1;

	private static final Codec<List<Held>> POOLS_CODEC =
			Held.CODEC.listOf().validate(SubjectPoolData::onePoolPerAuthor);

	private static final MapCodec<SubjectPoolData> V1 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			POOLS_CODEC.optionalFieldOf("authors", List.of()).forGetter(SubjectPoolData::pools))
			.apply(instance, SubjectPoolData::new));

	public static final SaveFormat<SubjectPoolData> FORMAT = SaveFormat.writing(DATA_VERSION, V1).build();

	public static final Codec<SubjectPoolData> CODEC = FORMAT.codec();

	/** Iteration order is never observed; {@link #pools()} sorts so encoding is stable. */
	private final Map<FigureId, SubjectPool> authors = new HashMap<>();

	public SubjectPoolData() {
	}

	private SubjectPoolData(List<Held> pools) {
		for (Held held : pools) {
			authors.put(held.author(), held.pool());
		}
	}

	/**
	 * What {@code author} has to write about, as of the last time anyone brought them up to date.
	 * {@link SubjectPool#EMPTY} for someone who has never read the log — never null, never a load.
	 */
	public SubjectPool pool(FigureId author) {
		return authors.getOrDefault(Objects.requireNonNull(author, "author"), SubjectPool.EMPTY);
	}

	/**
	 * Brings {@code author}'s pool up to date with {@code log} and answers with it.
	 *
	 * <p>The read costs the events logged since this author last asked, and nothing for an author
	 * asking twice in one year — the second call finds the cursor at the end of the log, changes
	 * nothing and does not mark the file dirty.
	 *
	 * <p>A cursor that moved is a change worth saving even when it took nothing: it is the record of
	 * a stretch of history this author has already been offered, and losing it costs the rescan on
	 * the next load.
	 *
	 * @param related §2.4's affiliation gate — the author's own id, their site, their civilization —
	 *     which lives with whoever knows who this author is and not in the store
	 */
	public SubjectPool advance(FigureId author, EventLog log, Predicate<Event> related) {
		Objects.requireNonNull(author, "author");

		SubjectPool before = pool(author);
		SubjectPool after = before.advance(log, related);

		if (after == before) {
			return before;
		}

		authors.put(author, after);
		setDirty();

		return after;
	}

	/** How many figures have read the log at all. */
	public int size() {
		return authors.size();
	}

	/** Every pool, ordered by author so an unchanged file always encodes to identical bytes. */
	public List<Held> pools() {
		List<Held> held = new ArrayList<>(authors.size());
		authors.forEach((author, pool) -> held.add(new Held(author, pool)));
		held.sort(Comparator.comparing(entry -> entry.author().uuid()));
		return List.copyOf(held);
	}

	/** One author and what they have to write about. */
	public record Held(FigureId author, SubjectPool pool) {
		public static final Codec<Held> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				SimIdCodecs.FIGURE.fieldOf("author").forGetter(Held::author),
				SubjectPool.CODEC.fieldOf("pool").forGetter(Held::pool))
				.apply(instance, Held::new));

		public Held {
			Objects.requireNonNull(author, "author");
			Objects.requireNonNull(pool, "pool");
		}
	}

	/**
	 * Two pools under one author is unrecoverable ambiguity: which one survives would depend on file
	 * order, and they disagree about both what the author may write about and how much of history
	 * they have read. Refuse the save instead.
	 */
	private static DataResult<List<Held>> onePoolPerAuthor(List<Held> pools) {
		Set<FigureId> seen = new HashSet<>(pools.size());

		for (Held held : pools) {
			if (!seen.add(held.author())) {
				return DataResult.error(() -> "duplicate subject pool for " + held.author().display());
			}
		}

		return DataResult.success(pools);
	}
}
