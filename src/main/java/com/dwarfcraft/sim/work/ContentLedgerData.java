package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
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
 * The stored half of the global content ledger: every work the world has ever composed, in one
 * always-loaded map (§2.1, §S6.2).
 *
 * <p>Always-loaded for the same reason the figure ledger is. A book in a player's inventory has to
 * be able to say what it is without loading the region of the monastery that wrote it, and a
 * {@link WorkId} is a hash — it does not carry its region, so there would be nothing to load even
 * if a caller wanted to.
 *
 * <p>Cheap enough to keep resident because a record is a title tuple, a few ids and three ints no
 * matter how many thousand physical copies point at it. Copies cost nothing here at all: they are
 * events (§2.1), and a freshly generated ruin holding a volume of something old writes nothing
 * global to do it.
 *
 * <p>This class holds records and nothing else; {@link ContentLedger} owns the operations, because
 * a {@link SavedData} has to be no-arg constructible.
 *
 * <p>No {@code dataVersion} appears on an entry: entries carry none and the ledger versions its
 * whole file, as every other store does.
 */
public class ContentLedgerData extends SavedData {
	public static final int DATA_VERSION = 4;

	private static final Codec<List<WrittenContent>> ENTRIES_CODEC =
			WrittenContent.CODEC.listOf().validate(ContentLedgerData::rejectDuplicates);

	/** Frozen: entries as written while a work's length was a rolled number stored beside quality. */
	private static final Codec<List<WrittenContent>> LEGACY_ENTRIES_CODEC =
			WrittenContent.LEGACY_CODEC.listOf().validate(ContentLedgerData::rejectDuplicates);

	/** Frozen: the layout written before the live clock could compose anything (§S6.5). */
	private static final MapCodec<ContentLedgerData> V1 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			LEGACY_ENTRIES_CODEC.optionalFieldOf("content", List.of())
					.forGetter(ContentLedgerData::entries))
			.apply(instance, ContentLedgerData::new));

	/** Frozen: the layout written before an operator could remove anything (§S6.5). */
	private static final MapCodec<ContentLedgerData> V2 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			LEGACY_ENTRIES_CODEC.optionalFieldOf("content", List.of())
					.forGetter(ContentLedgerData::entries),
			Codec.LONG.optionalFieldOf("next_live_ordinal", 0L)
					.forGetter(ContentLedgerData::nextLiveOrdinal))
			.apply(instance, ContentLedgerData::new));

	/** Frozen: the last layout whose entries carried a stored page count. */
	private static final MapCodec<ContentLedgerData> V3 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			LEGACY_ENTRIES_CODEC.optionalFieldOf("content", List.of())
					.forGetter(ContentLedgerData::entries),
			Codec.LONG.optionalFieldOf("next_live_ordinal", 0L)
					.forGetter(ContentLedgerData::nextLiveOrdinal),
			ContentRedaction.CODEC.listOf().optionalFieldOf("redacted", List.of())
					.forGetter(ContentLedgerData::redactions))
			.apply(instance, ContentLedgerData::new));

	private static final MapCodec<ContentLedgerData> V4 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			ENTRIES_CODEC.optionalFieldOf("content", List.of()).forGetter(ContentLedgerData::entries),
			Codec.LONG.optionalFieldOf("next_live_ordinal", 0L)
					.forGetter(ContentLedgerData::nextLiveOrdinal),
			ContentRedaction.CODEC.listOf().optionalFieldOf("redacted", List.of())
					.forGetter(ContentLedgerData::redactions))
			.apply(instance, ContentLedgerData::new));

	// A v1 file reads with the ordinal at zero, and that is not a default standing in for a number
	// nobody wrote down: no build that wrote v1 had a live composition path, so a world upgraded
	// from one has composed nothing on this clock and zero is the count it actually has. A v2 file
	// reads with no redactions for the same reason: no build that wrote one could remove a record.
	// v1 through v3 read entries that carry a page count, which is dropped on the way in — a length
	// rolled before any of it was narrated is not a fact worth preserving (§2.3).
	public static final SaveFormat<ContentLedgerData> FORMAT = SaveFormat.writing(DATA_VERSION, V4)
			.alsoReading(3, V3)
			.alsoReading(2, V2)
			.alsoReading(1, V1)
			.build();

	public static final Codec<ContentLedgerData> CODEC = FORMAT.codec();

	/** Iteration order is never observed; {@link #entries()} sorts so encoding is stable. */
	private final Map<WorkId, WrittenContent> records = new HashMap<>();

	/**
	 * Derived, never written: what each place wrote (§2.4).
	 *
	 * <p>The site is already on every record, so this is a second way to reach the same field rather
	 * than a second copy of it — the distribution pass asks a site what it has, and folding the whole
	 * ledger for that would make realising one ruin cost the world's literature. A persisted index
	 * could disagree with the records on exactly the reload where it mattered, which is why it is
	 * rebuilt from them instead, like the copy log's by-work index.
	 */
	private final Map<SiteId, List<WorkId>> bySite = new HashMap<>();

	/**
	 * The next ordinal a live composition names a work with (§2.7).
	 *
	 * <p><b>The one thing in this file that is not a record.</b> A generated work's id is derived
	 * from its region and an ordinal that region allocates again on every re-run (§S4.5), so nothing
	 * has to be written down for it; a work composed during play happens once, is never re-derived,
	 * and would silently reuse an id if the count were lost. It is a monotone counter and not a size:
	 * removing a record — which §2.7 gives an operator as the way to unpublish a forgery — must never
	 * hand the next author an id that a book already in somebody's inventory points at.
	 */
	private long nextLiveOrdinal;

	/**
	 * What an operator removed (§2.7), keyed by the id the removed work was recorded under.
	 *
	 * <p><b>The one thing here that outlives its record.</b> A removal has to survive the save or the
	 * id becomes registrable again — and the ids of live works are handed out by a counter that never
	 * goes back, so a record re-registered under one would be a second work wearing the id every book
	 * in the world already points at. Small enough to keep forever: four fields per removal, and a
	 * server removes a work by hand or not at all.
	 */
	private final Map<WorkId, ContentRedaction> redactions = new HashMap<>();

	public ContentLedgerData() {
	}

	private ContentLedgerData(List<WrittenContent> entries) {
		this(entries, 0L);
	}

	private ContentLedgerData(List<WrittenContent> entries, long nextLiveOrdinal) {
		this(entries, nextLiveOrdinal, List.of());
	}

	private ContentLedgerData(List<WrittenContent> entries, long nextLiveOrdinal,
			List<ContentRedaction> redacted) {
		for (WrittenContent entry : entries) {
			index(entry);
		}

		if (nextLiveOrdinal < 0) {
			throw new IllegalArgumentException("the live clock has composed " + nextLiveOrdinal
					+ " works; an ordinal counter is not a signed quantity");
		}

		for (ContentRedaction redaction : redacted) {
			// A file holding both a record and a redaction for one id is unrecoverable: the removal
			// either happened or it did not, and guessing which would decide whether a book that is
			// in somebody's inventory still says what it is.
			if (records.containsKey(redaction.work())) {
				throw new IllegalArgumentException("work " + redaction.work().display()
						+ " is both recorded and redacted; a removal drops the record it names");
			}

			redactions.put(redaction.work(), redaction);
		}

		this.nextLiveOrdinal = nextLiveOrdinal;
	}

	/** The record for {@code id}, or a well-formed absence. A map probe, never a load. */
	Optional<WrittenContent> find(WorkId id) {
		return Optional.ofNullable(records.get(Objects.requireNonNull(id, "id")));
	}

	boolean contains(WorkId id) {
		return records.containsKey(Objects.requireNonNull(id, "id"));
	}

	/**
	 * Every work composed at {@code site}, ordered by id.
	 *
	 * <p>Sorted rather than in the order the ledger happened to learn them: in a session that
	 * generated them the order is composition order, and after a reload it is the file's. A caller
	 * drawing one of these with a seeded random would get a different book on either side of a
	 * restart, which is the quiet kind of non-determinism §S5.1 exists to keep out.
	 */
	List<WorkId> composedAt(SiteId site) {
		List<WorkId> works = new ArrayList<>(
				bySite.getOrDefault(Objects.requireNonNull(site, "site"), List.of()));
		works.sort(Comparator.comparing(WorkId::uuid));
		return List.copyOf(works);
	}

	/** How many works the live clock has named here. Persisted, and never decreases. */
	long nextLiveOrdinal() {
		return nextLiveOrdinal;
	}

	/**
	 * Takes the next live ordinal and moves the counter past it.
	 *
	 * <p>Dirties the file on allocation rather than on the register that follows, because an id
	 * handed out and then not used is a gap and an id handed out twice is two books claiming one
	 * record. A gap costs nothing: ordinals are an input to a hash and are never counted (§S3.4 —
	 * allocating is not minting).
	 */
	long allocateLiveOrdinal() {
		long ordinal = nextLiveOrdinal++;
		setDirty();
		return ordinal;
	}

	/** Writes {@code entry}. {@link ContentLedger} is what decides an id may be written at all. */
	void put(WrittenContent entry) {
		index(entry);
		setDirty();
	}

	/**
	 * Drops the record for {@code id} and leaves a redaction in its place, dated {@code year}.
	 *
	 * <p>The record goes out of both maps, which is what makes one removal reach every copy: a
	 * carrier resolves through {@link #find} and a shelf is folded out of {@link #composedAt}, so a
	 * work that is in neither is a work no book can say anything about and no place has. Nothing
	 * hunts down the physical items, and nothing has to.
	 *
	 * <p>Removing what is not there is not an error and not a redaction either: an operator typing an
	 * id twice gets the same answer both times, and a work nobody ever recorded leaves no tombstone
	 * for a removal that removed nothing.
	 */
	Optional<ContentRedaction> remove(WorkId id, int year) {
		WrittenContent removed = records.remove(Objects.requireNonNull(id, "id"));

		if (removed == null) {
			return Optional.empty();
		}

		List<WorkId> composed = bySite.get(removed.composedAt());

		if (composed != null) {
			composed.remove(id);

			if (composed.isEmpty()) {
				bySite.remove(removed.composedAt());
			}
		}

		ContentRedaction redaction = ContentRedaction.of(removed, year);
		redactions.put(id, redaction);
		setDirty();
		return Optional.of(redaction);
	}

	/** Whether an operator removed whatever was recorded under {@code id}. */
	boolean isRedacted(WorkId id) {
		return redactions.containsKey(Objects.requireNonNull(id, "id"));
	}

	/** What was removed under {@code id}, for an operator asking. Never read by a cover or a shelf. */
	Optional<ContentRedaction> redaction(WorkId id) {
		return Optional.ofNullable(redactions.get(Objects.requireNonNull(id, "id")));
	}

	/** Every removal the world remembers, ordered by id so an unchanged ledger encodes the same. */
	public List<ContentRedaction> redactions() {
		List<ContentRedaction> entries = new ArrayList<>(redactions.values());
		entries.sort(Comparator.comparing(entry -> entry.work().uuid()));
		return entries;
	}

	/** Every work the world remembers, including ones no copy of survives. */
	public int size() {
		return records.size();
	}

	/** Every record, ordered by id so an unchanged ledger always encodes to identical bytes. */
	public List<WrittenContent> entries() {
		List<WrittenContent> entries = new ArrayList<>(records.values());
		entries.sort(Comparator.comparing(entry -> entry.id().uuid()));
		return entries;
	}

	/**
	 * Records {@code entry} and files it under the place that wrote it. Re-writing a record the
	 * ledger already holds does not file it twice: {@link ContentLedger#register} only reaches here
	 * for an id nothing is recorded under, and the guard is what keeps a second write from making
	 * one work look like two books on a shelf.
	 */
	private void index(WrittenContent entry) {
		if (records.put(entry.id(), entry) == null) {
			bySite.computeIfAbsent(entry.composedAt(), site -> new ArrayList<>()).add(entry.id());
		}
	}

	/**
	 * Two records under one id is unrecoverable ambiguity — the surviving one would depend on file
	 * order, and every book in the world points at that id. Refuse the save instead.
	 */
	private static DataResult<List<WrittenContent>> rejectDuplicates(List<WrittenContent> entries) {
		Set<WorkId> seen = new HashSet<>(entries.size());

		for (WrittenContent entry : entries) {
			if (!seen.add(entry.id())) {
				return DataResult.error(() -> "duplicate content record for " + entry.id().display());
			}
		}

		return DataResult.success(entries);
	}
}
