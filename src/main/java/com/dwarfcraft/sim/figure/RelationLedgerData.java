package com.dwarfcraft.sim.figure;

import com.dwarfcraft.sim.id.FigureId;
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
 * The stored half of the world's link store: every figure-to-figure relationship the world
 * remembers, in one always-loaded map (§S6.2).
 *
 * <p><b>Always-loaded, for the reason the figure ledger is.</b> A link is a fact about two people
 * who may live in two regions, and a region is evictable — asking who someone's mother is must not
 * load the region she was generated in, and after eviction there would be nothing to load. Holding
 * a link in the region that produced it would mean a marriage lasted exactly as long as the resident
 * set, which is the failure this class exists to prevent.
 *
 * <p><b>Nothing here resolves a {@link FigureId}.</b> A link stores ids and never records, so a link
 * to a figure whose full record has been stripped is untouched by the stripping: the id still
 * resolves through {@link FigureLedger#resolve} to a {@link Tombstone}, and one whose record has
 * gone entirely resolves to a well-formed absence. There is no load-time sweep and no dangling
 * reference to repair, which is the same contract §S2.3 gives every other id in the world.
 *
 * <p>Cheap to keep resident: two uuids, a short name and an int per link.
 *
 * <p>This class holds records and nothing else; {@link RelationLedger} owns the operations, because
 * a {@link SavedData} has to be no-arg constructible.
 *
 * <p>No {@code dataVersion} appears on an entry: entries carry none and the ledger versions its
 * whole file, as every other store does.
 */
public class RelationLedgerData extends SavedData {
	public static final int DATA_VERSION = 1;

	private static final Codec<List<Relationship>> ENTRIES_CODEC =
			Relationship.CODEC.listOf().validate(RelationLedgerData::rejectDuplicates);

	private static final MapCodec<RelationLedgerData> V1 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			ENTRIES_CODEC.optionalFieldOf("relations", List.of()).forGetter(RelationLedgerData::entries))
			.apply(instance, RelationLedgerData::new));

	public static final SaveFormat<RelationLedgerData> FORMAT =
			SaveFormat.writing(DATA_VERSION, V1).build();

	public static final Codec<RelationLedgerData> CODEC = FORMAT.codec();

	/** Iteration order is never observed; {@link #entries()} sorts so encoding is stable. */
	private final Map<Relationship.Bond, Relationship> links = new HashMap<>();

	/**
	 * Derived, never written: every link each figure is party to, from either end.
	 *
	 * <p>Both ends are indexed, which is what makes the read bidirectional without a second record —
	 * a mother is found under her own id against the link her child stored. Rebuilt on load like the
	 * content ledger's by-site index, and for the same reason: a persisted index could disagree with
	 * the records on exactly the reload where it mattered.
	 */
	private final Map<FigureId, List<Relationship>> byFigure = new HashMap<>();

	public RelationLedgerData() {
	}

	private RelationLedgerData(List<Relationship> entries) {
		for (Relationship link : entries) {
			index(link);
		}
	}

	/** Whether this exact link is already recorded. Kind included: a spouse is not a rival. */
	boolean contains(Relationship.Bond bond) {
		return links.containsKey(Objects.requireNonNull(bond, "bond"));
	}

	/**
	 * Every link {@code figure} is party to, ordered by the other party's uuid then by kind.
	 *
	 * <p>Sorted rather than in the order the ledger happened to learn them: in a session that
	 * generated them the order is the pass's, and after a reload it is the file's. A caller drawing
	 * one of these with a seeded random would get a different answer on either side of a restart,
	 * which is the quiet kind of non-determinism §S5.1 exists to keep out.
	 */
	List<Relationship> of(FigureId figure) {
		List<Relationship> theirs =
				new ArrayList<>(byFigure.getOrDefault(Objects.requireNonNull(figure, "figure"), List.of()));
		theirs.sort(Comparator.<Relationship, java.util.UUID>comparing(link -> link.other(figure).uuid())
				.thenComparing(Relationship::kind));
		return List.copyOf(theirs);
	}

	/** Writes {@code link}. {@link RelationLedger} is what decides it may be written at all. */
	void put(Relationship link) {
		index(link);
		setDirty();
	}

	/** The link recorded under {@code bond}, or an absence. */
	Optional<Relationship> get(Relationship.Bond bond) {
		return Optional.ofNullable(links.get(Objects.requireNonNull(bond, "bond")));
	}

	/**
	 * Replaces {@code was} with {@code now}, both parties' index entries included. The only write in
	 * this store that removes anything, and it removes nothing a reader loses: {@code now} is the same
	 * two figures, so every id the record named is still named by the record that replaces it.
	 *
	 * <p>Which is why no tombstone is appended. A tombstone stands for a record that is gone (§S2.3);
	 * this leaves a marriage where a marriage was, retyped. A deletion here would be a couple who
	 * were never married, and nothing in this class can produce one.
	 */
	void replace(Relationship was, Relationship now) {
		Objects.requireNonNull(was, "was");
		Objects.requireNonNull(now, "now");

		if (!links.remove(was.bond(), was)) {
			throw new IllegalStateException("cannot replace " + was + ": this ledger does not hold it, "
					+ "so the caller read it from somewhere else");
		}

		unindex(was);
		index(now);
		setDirty();
	}

	/** How many links the world remembers. */
	public int size() {
		return links.size();
	}

	/** How many figures are party to at least one link. */
	public int linkedFigureCount() {
		return byFigure.size();
	}

	/** Every link, in a fixed order so an unchanged ledger always encodes to identical bytes. */
	public List<Relationship> entries() {
		List<Relationship> entries = new ArrayList<>(links.values());
		entries.sort(Comparator.<Relationship, java.util.UUID>comparing(link -> link.from().uuid())
				.thenComparing(link -> link.to().uuid())
				.thenComparing(Relationship::kind));
		return entries;
	}

	/**
	 * Records {@code link} and files it under both parties. Re-writing a link the ledger already
	 * holds does not file it twice: the map probe is what keeps one relationship from appearing
	 * twice in either figure's list after a region is committed a second time.
	 */
	private void index(Relationship link) {
		if (links.putIfAbsent(link.bond(), link) != null) {
			return;
		}

		byFigure.computeIfAbsent(link.from(), figure -> new ArrayList<>()).add(link);
		byFigure.computeIfAbsent(link.to(), figure -> new ArrayList<>()).add(link);
	}

	/**
	 * Un-files {@code link} from both parties, dropping an emptied entry rather than leaving the id
	 * behind: {@link #linkedFigureCount()} counts the figures party to a link, and a figure left in
	 * this map with an empty list would keep being counted as one.
	 */
	private void unindex(Relationship link) {
		unindex(link.from(), link);
		unindex(link.to(), link);
	}

	private void unindex(FigureId figure, Relationship link) {
		List<Relationship> theirs = byFigure.get(figure);
		theirs.remove(link);

		if (theirs.isEmpty()) {
			byFigure.remove(figure);
		}
	}

	/**
	 * Two links under one bond is unrecoverable ambiguity: the surviving {@code since} would depend
	 * on file order, and the year a marriage began is a fact history is rendered from. Refuse the
	 * save instead.
	 */
	private static DataResult<List<Relationship>> rejectDuplicates(List<Relationship> entries) {
		Set<Relationship.Bond> seen = new HashSet<>(entries.size());

		for (Relationship link : entries) {
			if (!seen.add(link.bond())) {
				return DataResult.error(() -> "duplicate relationship record for " + link);
			}
		}

		return DataResult.success(entries);
	}
}
