package com.dwarfcraft.sim.artifact;

import com.dwarfcraft.sim.id.ArtifactId;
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
 * The stored half of the artifact ledger: every locatable object the world has minted (§2.4).
 *
 * <p>Resident like the content ledger, and for a smaller reason than that one has: this table is
 * the bounded set the belief layer hangs off, so it is smaller than the content ledger by
 * construction and is the thing that keeps beliefs bounded at all.
 *
 * <p>The by-work index is rebuilt from the records rather than written beside them. It answers the
 * only question anyone asks of this table from outside — "is this book findable" — and a persisted
 * second copy of it could disagree with the records on exactly the reload where it mattered.
 *
 * <p><b>The displacement log lives here rather than in a store of its own</b>, which is the one
 * thing in this file that is not a table of records. A move is a slot rewritten <em>and</em> a row
 * appended, and the two are one operation ({@link ArtifactLedger#displace}) — in two saved-data
 * types they would be two files that a crash between two writes could leave a version apart, and
 * the visible result would be a book somewhere with no record of how it got there, which is exactly
 * the provenance the slot gave up storing. The log grows with simulated time where the records are
 * a bounded set, so this file is no longer bounded by the belief layer's set alone; it is bounded
 * by that set times how often the world moves things, which today is once per work at most.
 *
 * <p>This class holds records and events and nothing else; {@link ArtifactLedger} owns the
 * operations, because a {@link SavedData} has to be no-arg constructible.
 */
public class ArtifactLedgerData extends SavedData {
	public static final int DATA_VERSION = 10;

	private static final Codec<List<ArtifactRecord>> ENTRIES_CODEC =
			ArtifactRecord.CODEC.listOf().validate(ArtifactLedgerData::rejectDuplicates);

	/** Frozen: entries as v1 wrote them, before a proxy had anywhere to be. */
	private static final Codec<List<ArtifactRecord>> V1_ENTRIES_CODEC =
			ArtifactRecord.V1_CODEC.listOf().validate(ArtifactLedgerData::rejectDuplicates);

	/** Frozen: entries as v2 and v3 wrote them, before an object could be wanted or written down. */
	private static final Codec<List<ArtifactRecord>> V3_ENTRIES_CODEC =
			ArtifactRecord.V3_CODEC.listOf().validate(ArtifactLedgerData::rejectDuplicates);

	/** Frozen: entries as v4 wrote them, when the only thing the world could name was a book. */
	private static final Codec<List<ArtifactRecord>> V4_ENTRIES_CODEC =
			ArtifactRecord.V4_CODEC.listOf().validate(ArtifactLedgerData::rejectDuplicates);

	/** Frozen: entries as v5 wrote them, before a mint stamped how the object came to be. */
	private static final Codec<List<ArtifactRecord>> V5_ENTRIES_CODEC =
			ArtifactRecord.V5_CODEC.listOf().validate(ArtifactLedgerData::rejectDuplicates);

	/** Frozen: entries as v6 and v7 wrote them, before a thing at a site said how it got left there. */
	private static final Codec<List<ArtifactRecord>> V7_ENTRIES_CODEC =
			ArtifactRecord.V7_CODEC.listOf().validate(ArtifactLedgerData::rejectDuplicates);

	/** Frozen: entries as v8 wrote them, before a record could outlive the object it describes. */
	private static final Codec<List<ArtifactRecord>> V8_ENTRIES_CODEC =
			ArtifactRecord.V8_CODEC.listOf().validate(ArtifactLedgerData::rejectDuplicates);

	/** Frozen: rows as every version up to v7 wrote them, with the same field missing at both ends. */
	private static final Codec<List<Displacement>> V7_LOG_CODEC = Displacement.V7_CODEC.listOf();

	/** One claim per claimant per object: the second would be a claimant wanting a thing twice. */
	private static final Codec<List<ArtifactClaim>> CLAIMS_CODEC =
			ArtifactClaim.CODEC.listOf().validate(ArtifactLedgerData::rejectDuplicateClaims);

	private static final MapCodec<ArtifactLedgerData> V1 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			V1_ENTRIES_CODEC.optionalFieldOf("artifacts", List.of()).forGetter(ArtifactLedgerData::entries))
			.apply(instance, ArtifactLedgerData::new));

	/**
	 * Frozen: records with a slot, and no log — the shape saves wrote while the mint was the slot's
	 * only writer.
	 *
	 * <p>Everything it reads comes back with an empty history, which is the honest reading rather
	 * than a gap: a v2 world moved nothing, because nothing in it could. The books are where they
	 * are and no row claims they got there any other way.
	 */
	private static final MapCodec<ArtifactLedgerData> V2 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			V3_ENTRIES_CODEC.optionalFieldOf("artifacts", List.of()).forGetter(ArtifactLedgerData::entries))
			.apply(instance, ArtifactLedgerData::new));

	private static final MapCodec<ArtifactLedgerData> V3 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			V3_ENTRIES_CODEC.optionalFieldOf("artifacts", List.of()).forGetter(ArtifactLedgerData::entries),
			V7_LOG_CODEC.optionalFieldOf("displacements", List.of())
					.forGetter(ArtifactLedgerData::displacements))
			.apply(instance, ArtifactLedgerData::beforePlacement));

	/**
	 * Records that can say who wants them and what the world last heard about them. Nothing about
	 * the table changed: this is two blocks added to an entry, so a v3 file loads through the frozen
	 * reader above and writes back through here the first time the world saves.
	 */
	private static final MapCodec<ArtifactLedgerData> V4 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			V4_ENTRIES_CODEC.optionalFieldOf("artifacts", List.of()).forGetter(ArtifactLedgerData::entries),
			V7_LOG_CODEC.optionalFieldOf("displacements", List.of())
					.forGetter(ArtifactLedgerData::displacements))
			.apply(instance, ArtifactLedgerData::beforePlacement));

	/**
	 * Frozen: records that could name something other than a book (Artifacts §1), and could say
	 * nothing about how they came to be. Its entries load uncreated, which is what a file written
	 * before AR4 actually holds.
	 */
	private static final MapCodec<ArtifactLedgerData> V5 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			V5_ENTRIES_CODEC.optionalFieldOf("artifacts", List.of()).forGetter(ArtifactLedgerData::entries),
			V7_LOG_CODEC.optionalFieldOf("displacements", List.of())
					.forGetter(ArtifactLedgerData::displacements))
			.apply(instance, ArtifactLedgerData::beforePlacement));

	/**
	 * Records that say how they came to be (Artifacts §3.1). Nothing about the table changed: this is
	 * one block added to an entry, so a v5 file loads through the frozen reader above — its objects
	 * uncreated, which is what those files say — and writes back through here the first time the
	 * world saves.
	 *
	 * <p>The creation event is on the entry rather than in a log beside the displacements, and the
	 * difference is the one AR4 turns on: a log admits an object with two creations and one with
	 * none, and both would have to be checked for. A move is a row because an object has many; a
	 * creation is a field because it has one.
	 */
	private static final MapCodec<ArtifactLedgerData> V6 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			V7_ENTRIES_CODEC.optionalFieldOf("artifacts", List.of()).forGetter(ArtifactLedgerData::entries),
			V7_LOG_CODEC.optionalFieldOf("displacements", List.of())
					.forGetter(ArtifactLedgerData::displacements))
			.apply(instance, ArtifactLedgerData::beforePlacement));

	/**
	 * The claimant side of every claim, beside the records the claims are mirrored onto (Artifacts
	 * §4).
	 *
	 * <p><b>A third section of this file rather than a store of its own</b>, and it is the
	 * displacement argument again: filing a claim is a row written <em>and</em> an id mirrored onto a
	 * record, the two are one operation ({@link ArtifactLedger#claim}), and in two saved-data types a
	 * crash between two writes would leave them a version apart. What that looks like is a claimant
	 * who wants something nothing knows is wanted, or a record listing a claimant with no claim to
	 * read off them — an outward walk that resolves to silence, which Artifacts §3.2 says is the
	 * correct reading of a claimant who is merely not loaded. The failure would be indistinguishable
	 * from the ordinary case, which is what makes it worth one file.
	 *
	 * <p>Frozen at v8, when a thing lying at a site began to say whether the site was keeping it: only
	 * the slot changed, so this differs from the writer below in the two readers it names and in
	 * nothing else.
	 */
	private static final MapCodec<ArtifactLedgerData> V7 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			V7_ENTRIES_CODEC.optionalFieldOf("artifacts", List.of()).forGetter(ArtifactLedgerData::entries),
			V7_LOG_CODEC.optionalFieldOf("displacements", List.of())
					.forGetter(ArtifactLedgerData::displacements),
			CLAIMS_CODEC.optionalFieldOf("claims", List.of()).forGetter(ArtifactLedgerData::claims))
			.apply(instance, ArtifactLedgerData::beforePlacement));

	/**
	 * Objects at a site say how they came to be lying there (Artifacts §5.2). The table is the same
	 * three sections it has been since v7; what changed is one field inside a slot, so an older file
	 * loads through the frozen reader above and writes back through here the first time the world
	 * saves.
	 */
	private static final MapCodec<ArtifactLedgerData> V8 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			V8_ENTRIES_CODEC.optionalFieldOf("artifacts", List.of()).forGetter(ArtifactLedgerData::entries),
			Displacement.CODEC.listOf().optionalFieldOf("displacements", List.of())
					.forGetter(ArtifactLedgerData::displacements),
			CLAIMS_CODEC.optionalFieldOf("claims", List.of()).forGetter(ArtifactLedgerData::claims))
			.apply(instance, ArtifactLedgerData::new));

	/**
	 * Records that can say the object they describe is gone (Artifacts §7.2). The table is the same
	 * three sections it has been since v7; what changed is one block added to an entry, so a v8 file
	 * loads through the frozen reader above — its objects all still existing, which is what those
	 * files say — and writes back through here the first time the world saves.
	 *
	 * <p>The destruction is on the entry rather than in a log beside the displacements, for the reason
	 * v6 put the creation there: an object ends once, and a log admits two accounts of the one moment.
	 */
	private static final MapCodec<ArtifactLedgerData> V9 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			ENTRIES_CODEC.optionalFieldOf("artifacts", List.of()).forGetter(ArtifactLedgerData::entries),
			Displacement.CODEC.listOf().optionalFieldOf("displacements", List.of())
					.forGetter(ArtifactLedgerData::displacements),
			CLAIMS_CODEC.optionalFieldOf("claims", List.of()).forGetter(ArtifactLedgerData::claims))
			.apply(instance, ArtifactLedgerData::new));

	/**
	 * Records whose form can change under them (Artifacts §8.2). Four sections rather than three;
	 * everything else is untouched, so a v9 file loads through the frozen reader above with an empty
	 * transformation log — which is what those worlds have, since nothing in them could reforge
	 * anything.
	 *
	 * <p><b>A second log rather than rows added to the first.</b> A move and a transformation are two
	 * different slots being rewritten, and one log holding both would either need a discriminator on
	 * every row or would answer provenance questions with rows that are not moves. The cost is one
	 * more block per save and one more index in memory; the alternative costs every reader of the
	 * displacement log a filter it would have to remember to write.
	 */
	private static final MapCodec<ArtifactLedgerData> V10 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			ENTRIES_CODEC.optionalFieldOf("artifacts", List.of()).forGetter(ArtifactLedgerData::entries),
			Displacement.CODEC.listOf().optionalFieldOf("displacements", List.of())
					.forGetter(ArtifactLedgerData::displacements),
			CLAIMS_CODEC.optionalFieldOf("claims", List.of()).forGetter(ArtifactLedgerData::claims),
			Transformation.CODEC.listOf().optionalFieldOf("transformations", List.of())
					.forGetter(ArtifactLedgerData::transformations))
			.apply(instance, ArtifactLedgerData::new));

	public static final SaveFormat<ArtifactLedgerData> FORMAT = SaveFormat.writing(DATA_VERSION, V10)
			.alsoReading(1, V1)
			.alsoReading(2, V2)
			.alsoReading(3, V3)
			.alsoReading(4, V4)
			.alsoReading(5, V5)
			.alsoReading(6, V6)
			.alsoReading(7, V7)
			.alsoReading(8, V8)
			.alsoReading(9, V9)
			.build();

	public static final Codec<ArtifactLedgerData> CODEC = FORMAT.codec();

	/** Iteration order is never observed; {@link #entries()} sorts so encoding is stable. */
	private final Map<ArtifactId, ArtifactRecord> records = new HashMap<>();

	/**
	 * Derived, never written: which objects carry a given work.
	 *
	 * <p><b>Many, since a copy is its own object (Artifacts §8.1).</b> This held one id while the only
	 * record a work could have was the manuscript worldgen composed; a copy now mints a record of its
	 * own, and three copies of a chronicle are three objects in three places rather than one book the
	 * index had to pick between. Nothing here says which of them was first — that is what the copy log
	 * is for, and a lineage field is the one thing §8.1 refuses.
	 */
	private final Map<WorkId, List<ArtifactId>> byWork = new HashMap<>();

	/**
	 * Every move anything ever made, in the order it was made. Append-only and never pruned (§1.9):
	 * where an object came from is a fold over this and is stored nowhere else.
	 *
	 * <p>Not sorted on the way out, unlike the records: this is a sequence rather than a set, so an
	 * unchanged log already encodes to identical bytes.
	 */
	private final List<Displacement> log = new ArrayList<>();

	/** Derived, never written: one object's history, which is what its provenance is a fold over. */
	private final Map<ArtifactId, List<Displacement>> byArtifact = new HashMap<>();

	/**
	 * Every form anything has ever taken, in the order it took them (Artifacts §8.2). Append-only and
	 * never pruned, like the moves: what an object used to be is a fold over this and is stored
	 * nowhere else, since {@link ArtifactRecord#item} holds the current form and nothing else.
	 */
	private final List<Transformation> forms = new ArrayList<>();

	/** Derived, never written: one object's forms, oldest first. */
	private final Map<ArtifactId, List<Transformation>> formsByArtifact = new HashMap<>();

	/**
	 * What each claimant wants, keyed by claimant and then by object (Artifacts §3.2).
	 *
	 * <p>Keyed this way round because that is the direction the claim is <em>held</em> in: the other
	 * direction is the mirror on the record, and a second index from object to claimant here would be
	 * a second answer to a question the record already answers — one that could disagree with it on
	 * exactly the reload where it mattered, the way a persisted by-work index could.
	 */
	private final Map<ClaimantId, Map<ArtifactId, ArtifactClaim>> byClaimant = new HashMap<>();

	public ArtifactLedgerData() {
	}

	private ArtifactLedgerData(List<ArtifactRecord> entries) {
		this(entries, List.of());
	}

	private ArtifactLedgerData(List<ArtifactRecord> entries, List<Displacement> displacements) {
		this(entries, displacements, List.of());
	}

	private ArtifactLedgerData(List<ArtifactRecord> entries, List<Displacement> displacements,
			List<ArtifactClaim> claims) {
		this(entries, displacements, claims, List.of());
	}

	private ArtifactLedgerData(List<ArtifactRecord> entries, List<Displacement> displacements,
			List<ArtifactClaim> claims, List<Transformation> transformations) {
		for (ArtifactRecord entry : entries) {
			index(entry);
		}

		for (Displacement move : displacements) {
			index(move);
		}

		for (ArtifactClaim claim : claims) {
			index(claim);
		}

		for (Transformation change : transformations) {
			index(change);
		}
	}

	/**
	 * A file from before an object at a site said how it got left there, read with the flag worked out
	 * from the evidence the file does hold (Artifacts §5.2).
	 *
	 * <p><b>The log is the evidence, which is why this is done here and not in a codec.</b> An entry
	 * on its own says a crown is at a hold and cannot say whether it is on the hold's altar or under
	 * the man who carried it there; the row that put it there says which. In every version this reads,
	 * <em>a displacement to a site is a death</em> — {@link com.dwarfcraft.sim.region.RegionScratch} is
	 * the only writer any of those saves had, and it writes where somebody fell (§5.4). So a row
	 * ending at a site is scattered, and an object still lying where its last row left it is scattered
	 * with it.
	 *
	 * <p>Everything else stays kept, which is not a guess either: the only other writer of a site in
	 * those files is the mint, and it shelves a book in a place that keeps books.
	 *
	 * <p><b>Both halves, or the two would disagree.</b> Upgrading the entries and leaving the log
	 * saying a book was moved to a place that kept it would leave a save whose history contradicts its
	 * present, and a fold over the log is how provenance is answered at all.
	 */
	private static ArtifactLedgerData beforePlacement(List<ArtifactRecord> entries,
			List<Displacement> displacements) {
		return beforePlacement(entries, displacements, List.of());
	}

	private static ArtifactLedgerData beforePlacement(List<ArtifactRecord> entries,
			List<Displacement> displacements, List<ArtifactClaim> claims) {
		Map<ArtifactId, SiteId> dropped = new HashMap<>();
		List<Displacement> moves = new ArrayList<>();

		for (Displacement move : displacements) {
			if (move.to() instanceof Whereabouts.AtSite grave) {
				dropped.put(move.artifact(), grave.site());
				moves.add(new Displacement(move.artifact(), move.from(),
						Whereabouts.scattered(grave.site()), move.year()));
			} else {
				// Carried or lost since, so wherever it lies now is not where this row left it.
				dropped.remove(move.artifact());
				moves.add(move);
			}
		}

		List<ArtifactRecord> placed = new ArrayList<>();

		for (ArtifactRecord entry : entries) {
			placed.add(entry.where() instanceof Whereabouts.AtSite lying
					&& lying.site().equals(dropped.get(entry.id()))
					? entry.movedTo(Whereabouts.scattered(lying.site()))
					: entry);
		}

		return new ArtifactLedgerData(placed, moves, claims);
	}

	/** The record for {@code id}, or a well-formed absence. A map probe, never a load. */
	Optional<ArtifactRecord> find(ArtifactId id) {
		return Optional.ofNullable(records.get(Objects.requireNonNull(id, "id")));
	}

	/**
	 * Every object carrying {@code work}, ordered by id, or the silence that means none was ever
	 * recorded (§2.4).
	 *
	 * <p>Ordered because the answer is a set and the index is a hash: a caller that draws from this —
	 * a realisation picking which volume is in the chest — must draw the same one twice, and the
	 * insertion order of a map rebuilt from a save is an accident that changes across a reload.
	 */
	List<ArtifactRecord> findObjects(WorkId work) {
		List<ArtifactId> carried = byWork.get(Objects.requireNonNull(work, "work"));

		if (carried == null) {
			return List.of();
		}

		List<ArtifactRecord> found = new ArrayList<>(carried.size());

		for (ArtifactId id : carried) {
			found.add(records.get(id));
		}

		found.sort(Comparator.comparing(record -> record.id().uuid()));
		return List.copyOf(found);
	}

	boolean contains(ArtifactId id) {
		return records.containsKey(Objects.requireNonNull(id, "id"));
	}

	/** Writes {@code entry}. {@link ArtifactLedger} is what decides an id may be written at all. */
	void put(ArtifactRecord entry) {
		index(entry);
		setDirty();
	}

	/**
	 * Appends {@code move}. {@link ArtifactLedger#displace} is what decides an object may move at
	 * all, and is what rewrites the slot this row is the account of.
	 */
	void append(Displacement move) {
		index(move);
		setDirty();
	}

	/**
	 * Appends {@code change}. {@link ArtifactLedger#transform} is what decides an object may take
	 * another form at all, and is what rewrites the slot this row is the account of.
	 */
	void append(Transformation change) {
		index(change);
		setDirty();
	}

	/**
	 * Writes {@code claim}, replacing whatever that claimant last held about that object.
	 * {@link ArtifactLedger#claim} is what decides a claim may be filed and what mirrors it back onto
	 * the record.
	 */
	void put(ArtifactClaim claim) {
		index(claim);
		setDirty();
	}

	/** What {@code claimant} holds about {@code artifact}, whether or not they still hold it. */
	Optional<ArtifactClaim> claimOf(ClaimantId claimant, ArtifactId artifact) {
		Objects.requireNonNull(artifact, "artifact");

		return Optional.ofNullable(byClaimant.get(Objects.requireNonNull(claimant, "claimant")))
				.map(held -> held.get(artifact));
	}

	/** Everything {@code claimant} has ever claimed, ordered by object so the answer is stable. */
	List<ArtifactClaim> claimsBy(ClaimantId claimant) {
		List<ArtifactClaim> claims = new ArrayList<>(
				byClaimant.getOrDefault(Objects.requireNonNull(claimant, "claimant"), Map.of()).values());

		claims.sort(Comparator.comparing(claim -> claim.artifact().uuid()));
		return List.copyOf(claims);
	}

	/** Everywhere {@code id} has been since it was minted, oldest first. */
	List<Displacement> movesOf(ArtifactId id) {
		return List.copyOf(byArtifact.getOrDefault(Objects.requireNonNull(id, "id"), List.of()));
	}

	/** Every form {@code id} has taken since it was minted, oldest first. */
	List<Transformation> formsOf(ArtifactId id) {
		return List.copyOf(formsByArtifact.getOrDefault(Objects.requireNonNull(id, "id"), List.of()));
	}

	/** How many locatable objects the world holds. The bound on the belief layer, as a number. */
	public int size() {
		return records.size();
	}

	/** How many times anything has moved. What a world that never displaced anything answers 0 to. */
	public int displacementCount() {
		return log.size();
	}

	/** The whole log, oldest first. */
	public List<Displacement> displacements() {
		return List.copyOf(log);
	}

	/** How many times anything has changed form. A world that never reforged anything answers 0. */
	public int transformationCount() {
		return forms.size();
	}

	/** The whole transformation log, oldest first. Not sorted, for the displacement log's reason. */
	public List<Transformation> transformations() {
		return List.copyOf(forms);
	}

	/** Every record, ordered by id so an unchanged ledger always encodes to identical bytes. */
	public List<ArtifactRecord> entries() {
		List<ArtifactRecord> entries = new ArrayList<>(records.values());
		entries.sort(Comparator.comparing(entry -> entry.id().uuid()));
		return entries;
	}

	/** How many claims have ever been filed, held and renounced alike. */
	public int claimCount() {
		return byClaimant.values().stream().mapToInt(Map::size).sum();
	}

	/**
	 * Every claim, ordered by claimant and then by object so an unchanged table always encodes to
	 * identical bytes.
	 */
	public List<ArtifactClaim> claims() {
		List<ArtifactClaim> claims = new ArrayList<>();

		for (Map<ArtifactId, ArtifactClaim> held : byClaimant.values()) {
			claims.addAll(held.values());
		}

		claims.sort(Comparator.<ArtifactClaim, String>comparing(claim -> claim.claimant().kind().name())
				.thenComparing(claim -> claim.claimant().uuid())
				.thenComparing(claim -> claim.artifact().uuid()));
		return List.copyOf(claims);
	}

	private void index(ArtifactRecord entry) {
		records.put(entry.id(), entry);
		// Only a text has a work to be found by. A named thing is looked up by its own id and by
		// nothing else — there is no by-item index, because two crowns are two objects.
		//
		// A re-index of an id already held replaces the record and must not enter it twice: a
		// displacement rewrites the slot and calls through here again, and the second call would
		// otherwise leave the work carrying the same object twice over.
		entry.proxies().ifPresent(work -> {
			List<ArtifactId> carried = byWork.computeIfAbsent(work, held -> new ArrayList<>());

			if (!carried.contains(entry.id())) {
				carried.add(entry.id());
			}
		});
	}

	private void index(Displacement move) {
		log.add(move);
		byArtifact.computeIfAbsent(move.artifact(), artifact -> new ArrayList<>()).add(move);
	}

	private void index(Transformation change) {
		forms.add(change);
		formsByArtifact.computeIfAbsent(change.artifact(), artifact -> new ArrayList<>()).add(change);
	}

	private void index(ArtifactClaim claim) {
		byClaimant.computeIfAbsent(claim.claimant(), claimant -> new HashMap<>())
				.put(claim.artifact(), claim);
	}

	/**
	 * Two records under one id: ambiguity the reader would resolve by file order. Refuse the save
	 * instead.
	 *
	 * <p><b>Two records carrying one work is not a duplicate</b> (Artifacts §8.1). It used to be —
	 * a work had one object, so a second record naming it was a book with two places to be — and
	 * copying is what made that false: a copy is a wholly separate artifact carrying the same text,
	 * and three copies of a chronicle are three objects the way two named crowns are two objects,
	 * told apart by the ids this loop does still check.
	 */
	private static DataResult<List<ArtifactRecord>> rejectDuplicates(List<ArtifactRecord> entries) {
		Set<ArtifactId> seenIds = new HashSet<>(entries.size());

		for (ArtifactRecord entry : entries) {
			if (!seenIds.add(entry.id())) {
				return DataResult.error(() -> "duplicate artifact record for " + entry.id().display());
			}
		}

		return DataResult.success(entries);
	}

	/**
	 * One claimant with two claims on one object: two reasons for wanting a thing, of which the
	 * reader would pick whichever the file happened to list second. A claimant who wants something
	 * again holds one claim whose span was reopened (Artifacts §4), and that is a state this table
	 * can express — so a duplicate here is a corrupt or hand-edited file rather than a history.
	 */
	private static DataResult<List<ArtifactClaim>> rejectDuplicateClaims(List<ArtifactClaim> claims) {
		Set<String> seen = new HashSet<>(claims.size());

		for (ArtifactClaim claim : claims) {
			if (!seen.add(claim.claimant() + "/" + claim.artifact().uuid())) {
				return DataResult.error(() -> "duplicate claim: " + claim.claimant() + " claims "
						+ claim.artifact().display() + " twice");
			}
		}

		return DataResult.success(claims);
	}
}
