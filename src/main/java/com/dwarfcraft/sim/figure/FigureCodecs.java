package com.dwarfcraft.sim.figure;

import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.id.EventId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.save.SaveFormat;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.StringRepresentable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Serialization for the figure hierarchy.
 *
 * <p>Kept apart from the types for the same reason as {@link SimIdCodecs}, and for one more: the
 * dispatch codec names both subtypes, so holding it on {@link FigureView} would have the
 * interface's static initialiser run while {@code Figure} was still initialising.
 *
 * <p>No {@code dataVersion} appears here. These records are entries in a ledger, and the ledger
 * carries the version for its whole file — as {@code RegionSeedData} does — rather than paying
 * for a version int on every one of thousands of 64-byte stubs.
 */
public final class FigureCodecs {
	public static final Codec<FigureView.Kind> KIND = StringRepresentable.fromEnum(FigureView.Kind::values);

	/**
	 * The descent field as saves up to v4 wrote it, and nothing else: it is a shape on disk rather
	 * than a type the mod has. Descent is a link now (§5.2), so this codec appears under the frozen
	 * readers alone and {@link Salvaged} is what every one of them turns it into.
	 */
	private static final MapCodec<StoredParents> STORED_PARENTS = RecordCodecBuilder.mapCodec(instance -> instance.group(
			SimIdCodecs.FIGURE.fieldOf("mother").forGetter(StoredParents::mother),
			SimIdCodecs.FIGURE.fieldOf("father").forGetter(StoredParents::father))
			.apply(instance, StoredParents::new));

	public static final MapCodec<Tombstone.DeathPlace> DEATH_PLACE = RecordCodecBuilder.mapCodec(instance -> instance.group(
			Identifier.CODEC.fieldOf("dimension").forGetter(Tombstone.DeathPlace::dimension),
			BlockPos.CODEC.fieldOf("pos").forGetter(Tombstone.DeathPlace::pos))
			.apply(instance, Tombstone.DeathPlace::new));

	/**
	 * Deed tallies as a sorted list of entries rather than as a map, so that an unchanged figure
	 * always encodes to identical bytes — a map codec would emit whatever order the hash gave it.
	 */
	public static final Codec<DeedCounts> DEEDS = DeedTally.CODEC.listOf()
			.flatXmap(FigureCodecs::toDeeds, FigureCodecs::fromDeeds);

	public static final MapCodec<Figure> FIGURE = RecordCodecBuilder.mapCodec(instance -> instance.group(
			SimIdCodecs.FIGURE.fieldOf("id").forGetter(Figure::id),
			Name.CODEC.fieldOf("name").forGetter(Figure::name),
			Identifier.CODEC.fieldOf("race").forGetter(Figure::race),
			Codec.INT.fieldOf("birthYear").forGetter(Figure::birthYear),
			optionalInt("deathYear").forGetter(Figure::deathYear),
			Identifier.CODEC.optionalFieldOf("deathCause").forGetter(Figure::deathCause),
			Identifier.CODEC.fieldOf("profession").forGetter(Figure::profession),
			SimIdCodecs.SITE.optionalFieldOf("homeSite").forGetter(Figure::homeSite),
			SimIdCodecs.ENTITY.optionalFieldOf("primaryEntity").forGetter(Figure::primaryEntity),
			DEEDS.optionalFieldOf("deeds", DeedCounts.EMPTY).forGetter(Figure::deeds),
			Genome.CODEC.optionalFieldOf("genes", Genome.EMPTY).forGetter(Figure::genes))
			.apply(instance, Figure::restore));

	public static final MapCodec<Tombstone> TOMBSTONE = RecordCodecBuilder.mapCodec(instance -> instance.group(
			SimIdCodecs.FIGURE.fieldOf("id").forGetter(Tombstone::id),
			Name.CODEC.fieldOf("name").forGetter(Tombstone::name),
			Codec.INT.fieldOf("birthYear").forGetter(Tombstone::birthYear),
			optionalInt("deathYear").forGetter(Tombstone::deathYear),
			DEATH_PLACE.codec().optionalFieldOf("deathLocation").forGetter(Tombstone::deathLocation))
			.apply(instance, Tombstone::new));

	/**
	 * The only codec persisters and packets should name. Decoding a ledger entry yields whichever
	 * shape was written, and callers handle both because {@link FigureView} is all they see.
	 */
	public static final Codec<FigureView> VIEW = KIND.dispatch("kind", FigureView::kind, kind -> switch (kind) {
		case FIGURE -> FigureCodecs.FIGURE;
		case TOMBSTONE -> TOMBSTONE;
	});

	/**
	 * The cause recorded for someone who died in a v1 or v2 save, where the field did not exist.
	 *
	 * <p>A guess would be a fabricated cause of death sitting in the record as though somebody had
	 * written it down. This says nobody did, which is true and which a display can render honestly —
	 * the same choice {@link #UNRECORDED_RACE} makes.
	 */
	public static final Identifier UNRECORDED_CAUSE = Identifier.fromNamespaceAndPath("dwarfcraft", "unrecorded");

	/**
	 * The race recorded for a figure loaded from a v1 save, where the field did not exist.
	 *
	 * <p>A real race would be a guess, and a guess here debits the wrong population pool for the
	 * rest of that world's life. This says "nobody wrote it down", which is true and which a display
	 * can render honestly.
	 */
	public static final Identifier UNRECORDED_RACE = Identifier.fromNamespaceAndPath("dwarfcraft", "unrecorded");

	/**
	 * The deed kind a v1 save's deed list is tallied under. v1 stored deeds as event ids with no
	 * kind attached, so the count survives the upgrade and the classification does not.
	 */
	public static final Identifier UNATTRIBUTED_DEED = Identifier.fromNamespaceAndPath("dwarfcraft", "unattributed");

	/**
	 * The frozen v1 figure entry (§S6.5). Decode only: {@link SaveFormat} never encodes through a
	 * reader, and an encoder here would be a second way to write a figure — the one thing that class
	 * exists to make unrepresentable.
	 *
	 * <p>It is not editable. The bytes it parses are on disk already, so a later change to
	 * {@link Figure} is absorbed by {@link FigureV1#upgrade()}, never by touching the field list.
	 */
	public static final Codec<Salvaged> FIGURE_V1 = FigureV1.CODEC.flatXmap(
			FigureV1::upgrade,
			figure -> DataResult.error(() -> "the v1 figure layout is a reader; version "
					+ FigureLedgerData.DATA_VERSION + " is what writes"));

	/**
	 * The frozen v2 figure entry (§S6.5). Decode only, for the same reason as {@link #FIGURE_V1}:
	 * v2 recorded that somebody died and not what of.
	 */
	public static final Codec<Salvaged> FIGURE_V2 = FigureV2.CODEC.flatXmap(
			FigureV2::upgrade,
			figure -> DataResult.error(() -> "the v2 figure layout is a reader; version "
					+ FigureLedgerData.DATA_VERSION + " is what writes"));

	/**
	 * The frozen v3 figure entry (§S6.5). Decode only, for the same reason as {@link #FIGURE_V1}:
	 * v3 predates genes being stored on the person (§D3).
	 *
	 * <p>Frozen matters more here than the upgrade does. A v3 record and a v4 record with no genes
	 * are the same bytes, so this reader looks redundant today — but the next field added to
	 * {@link Figure} would silently become a field v3 saves were expected to carry if the live codec
	 * were doing the reading. Field lists are what a version is.
	 */
	public static final Codec<Salvaged> FIGURE_V3 = FigureV3.CODEC.flatXmap(
			FigureV3::upgrade,
			figure -> DataResult.error(() -> "the v3 figure layout is a reader; version "
					+ FigureLedgerData.DATA_VERSION + " is what writes"));

	/**
	 * The frozen v4 figure entry (§S6.5): the last layout that stored descent on the person. Decode
	 * only, for the reason the others are.
	 *
	 * <p>This one migrates rather than defaulting a missing field. Every other frozen reader here
	 * supplies what an older save could not have written; this reads a fact the new layout still
	 * keeps and keeps it somewhere else — the mother and father become the two links §5.2 says are
	 * the only record of descent, dated to the child's birth year, and {@link Salvaged} carries them
	 * out to whoever owns the link store. Dropping them instead would delete every lineage in every
	 * world that already exists, silently, on the load that upgraded it.
	 */
	public static final Codec<Salvaged> FIGURE_V4 = FigureV4.CODEC.flatXmap(
			FigureV4::upgrade,
			figure -> DataResult.error(() -> "the v4 figure layout is a reader; version "
					+ FigureLedgerData.DATA_VERSION + " is what writes"));

	/**
	 * The frozen v5 figure entry (§S6.5): the last layout written before a person could belong to
	 * anything (§E4). Decode only, for the reason the others are.
	 *
	 * <p>A v5 record and a v6 record with no affiliation are the same bytes, so this reader is the
	 * case {@link #FIGURE_V3}'s note describes: it is frozen for the field list rather than for the
	 * bytes, so that the next field added to {@link Figure} does not silently become one v5 saves
	 * were expected to carry.
	 */
	public static final Codec<Salvaged> FIGURE_V5 = FigureV5.CODEC.flatXmap(
			FigureV5::upgrade,
			figure -> DataResult.error(() -> "the v5 figure layout is a reader; version "
					+ FigureLedgerData.DATA_VERSION + " is what writes"));

	private FigureCodecs() {
	}

	private static DataResult<DeedCounts> toDeeds(List<DeedTally> tallies) {
		Map<Identifier, Integer> counts = new HashMap<>(tallies.size());

		for (DeedTally tally : tallies) {
			if (tally.count() <= 0) {
				return DataResult.error(() -> "deed " + tally.deed() + " is tallied at " + tally.count()
						+ "; a deed nobody did is written as no entry at all");
			}

			if (counts.putIfAbsent(tally.deed(), tally.count()) != null) {
				return DataResult.error(() -> "deed " + tally.deed() + " is tallied twice");
			}
		}

		return DataResult.success(new DeedCounts(counts));
	}

	private static DataResult<List<DeedTally>> fromDeeds(DeedCounts deeds) {
		List<DeedTally> tallies = new ArrayList<>();

		for (Identifier deed : deeds.kinds()) {
			tallies.add(new DeedTally(deed, deeds.count(deed)));
		}

		return DataResult.success(tallies);
	}

	/**
	 * An absent year is an absent field, not a sentinel. {@code -1} for "still alive" would be a
	 * legal year in a world that can run before year zero.
	 */
	private static MapCodec<OptionalInt> optionalInt(String field) {
		return Codec.INT.optionalFieldOf(field).xmap(
				optional -> optional.map(OptionalInt::of).orElseGet(OptionalInt::empty),
				optionalInt -> optionalInt.isPresent() ? Optional.of(optionalInt.getAsInt()) : Optional.empty());
	}

	/**
	 * A figure read out of a save that stored descent on the record, and the links that descent
	 * becomes. {@code descent} is empty for everybody who had none and for every figure in a save
	 * written since (§5.2).
	 *
	 * <p>Two values rather than a mutated ledger: a codec decodes, and installing a link is a write
	 * into a different file that a decode has no business reaching. {@link FigureLedgerData} collects
	 * these and the migration drains them once, at load.
	 */
	public record Salvaged(Figure figure, List<Relationship> descent) {
		public Salvaged {
			descent = List.copyOf(descent);
		}

		/** A figure with no descent to move, which is what every reader newer than v4 produces. */
		public static Salvaged of(Figure figure) {
			return new Salvaged(figure, List.of());
		}
	}

	/** The mother and father as v1 through v4 wrote them. A disk shape, not a record. */
	private record StoredParents(FigureId mother, FigureId father) {
	}

	/**
	 * {@code figure} plus the two links their stored parents become, dated to the year they were
	 * born — which is the year the descent was true, and the only year an old save can offer.
	 *
	 * <p>A self-parent or a single figure recorded as both parents is refused as a decode error
	 * rather than thrown out of the constructor: the file is what is wrong, and a save whose lineage
	 * cannot be expressed as links is one §S6.5 stops the server over rather than guesses at.
	 */
	private static DataResult<Salvaged> salvage(Figure figure, Optional<StoredParents> parents) {
		if (parents.isEmpty()) {
			return DataResult.success(Salvaged.of(figure));
		}

		StoredParents stored = parents.get();

		try {
			return DataResult.success(new Salvaged(figure, List.of(
					new Relationship(figure.id(), stored.mother(), LinkKind.MOTHER, figure.birthYear()),
					new Relationship(figure.id(), stored.father(), LinkKind.FATHER, figure.birthYear()))));
		} catch (IllegalArgumentException malformed) {
			return DataResult.error(() -> "figure " + figure.id().display() + " was saved descended from "
					+ stored.mother().display() + " and " + stored.father().display()
					+ ", which is not a lineage that can be written as links: " + malformed.getMessage());
		}
	}

	/** One deed kind and its tally, as written. */
	private record DeedTally(Identifier deed, int count) {
		static final Codec<DeedTally> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				Identifier.CODEC.fieldOf("deed").forGetter(DeedTally::deed),
				Codec.INT.fieldOf("count").forGetter(DeedTally::count))
				.apply(instance, DeedTally::new));
	}

	/**
	 * The v1 figure, exactly as v1 wrote it: no race, and deeds as a list of event ids. Frozen.
	 */
	private record FigureV1(
			FigureId id,
			Name name,
			int birthYear,
			OptionalInt deathYear,
			Identifier profession,
			Optional<SiteId> homeSite,
			Optional<StoredParents> parents,
			List<EventId> deeds) {
		static final Codec<FigureV1> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				SimIdCodecs.FIGURE.fieldOf("id").forGetter(FigureV1::id),
				Name.CODEC.fieldOf("name").forGetter(FigureV1::name),
				Codec.INT.fieldOf("birthYear").forGetter(FigureV1::birthYear),
				optionalInt("deathYear").forGetter(FigureV1::deathYear),
				Identifier.CODEC.fieldOf("profession").forGetter(FigureV1::profession),
				SimIdCodecs.SITE.optionalFieldOf("homeSite").forGetter(FigureV1::homeSite),
				STORED_PARENTS.codec().optionalFieldOf("parentage").forGetter(FigureV1::parents),
				SimIdCodecs.EVENT.listOf().optionalFieldOf("deeds", List.of()).forGetter(FigureV1::deeds))
				.apply(instance, FigureV1::new));

		DataResult<Salvaged> upgrade() {
			// The event ids are dropped, not translated: v1 gave a deed no kind, and no build ever
			// wrote the event ledger they point at. The tally is what actually survives.
			DeedCounts counts = deeds.isEmpty()
					? DeedCounts.EMPTY
					: DeedCounts.of(UNATTRIBUTED_DEED, deeds.size());

			return salvage(Figure.restore(id, name, UNRECORDED_RACE, birthYear, deathYear,
					unrecordedCauseFor(deathYear), profession, homeSite, Optional.empty(), counts,
					Genome.EMPTY), parents);
		}
	}

	/** The v2 figure, exactly as v2 wrote it: a death year with no cause beside it. Frozen. */
	private record FigureV2(
			FigureId id,
			Name name,
			Identifier race,
			int birthYear,
			OptionalInt deathYear,
			Identifier profession,
			Optional<SiteId> homeSite,
			Optional<StoredParents> parents,
			DeedCounts deeds) {
		static final Codec<FigureV2> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				SimIdCodecs.FIGURE.fieldOf("id").forGetter(FigureV2::id),
				Name.CODEC.fieldOf("name").forGetter(FigureV2::name),
				Identifier.CODEC.fieldOf("race").forGetter(FigureV2::race),
				Codec.INT.fieldOf("birthYear").forGetter(FigureV2::birthYear),
				optionalInt("deathYear").forGetter(FigureV2::deathYear),
				Identifier.CODEC.fieldOf("profession").forGetter(FigureV2::profession),
				SimIdCodecs.SITE.optionalFieldOf("homeSite").forGetter(FigureV2::homeSite),
				STORED_PARENTS.codec().optionalFieldOf("parentage").forGetter(FigureV2::parents),
				DEEDS.optionalFieldOf("deeds", DeedCounts.EMPTY).forGetter(FigureV2::deeds))
				.apply(instance, FigureV2::new));

		DataResult<Salvaged> upgrade() {
			return salvage(Figure.restore(id, name, race, birthYear, deathYear,
					unrecordedCauseFor(deathYear), profession, homeSite, Optional.empty(), deeds,
					Genome.EMPTY), parents);
		}
	}

	/** The v3 figure, exactly as v3 wrote it: a person with no genes on the record. Frozen. */
	private record FigureV3(
			FigureId id,
			Name name,
			Identifier race,
			int birthYear,
			OptionalInt deathYear,
			Optional<Identifier> deathCause,
			Identifier profession,
			Optional<SiteId> homeSite,
			Optional<StoredParents> parents,
			DeedCounts deeds) {
		static final Codec<FigureV3> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				SimIdCodecs.FIGURE.fieldOf("id").forGetter(FigureV3::id),
				Name.CODEC.fieldOf("name").forGetter(FigureV3::name),
				Identifier.CODEC.fieldOf("race").forGetter(FigureV3::race),
				Codec.INT.fieldOf("birthYear").forGetter(FigureV3::birthYear),
				optionalInt("deathYear").forGetter(FigureV3::deathYear),
				Identifier.CODEC.optionalFieldOf("deathCause").forGetter(FigureV3::deathCause),
				Identifier.CODEC.fieldOf("profession").forGetter(FigureV3::profession),
				SimIdCodecs.SITE.optionalFieldOf("homeSite").forGetter(FigureV3::homeSite),
				STORED_PARENTS.codec().optionalFieldOf("parentage").forGetter(FigureV3::parents),
				DEEDS.optionalFieldOf("deeds", DeedCounts.EMPTY).forGetter(FigureV3::deeds))
				.apply(instance, FigureV3::new));

		/**
		 * Their genes are empty, not rolled. Rolling here would hand a figure born in a v3 world an
		 * appearance derived from their id — the derivation §D3 replaced — and it would be a different
		 * appearance from the one their descendants were mixed from, because those descendants have
		 * theirs on disk already. Nobody wrote these down, and that is what the record says.
		 */
		DataResult<Salvaged> upgrade() {
			return salvage(Figure.restore(id, name, race, birthYear, deathYear, deathCause, profession,
					homeSite, Optional.empty(), deeds, Genome.EMPTY), parents);
		}
	}

	/** The v4 figure, exactly as v4 wrote it: descent as a field on the person. Frozen. */
	private record FigureV4(
			FigureId id,
			Name name,
			Identifier race,
			int birthYear,
			OptionalInt deathYear,
			Optional<Identifier> deathCause,
			Identifier profession,
			Optional<SiteId> homeSite,
			Optional<StoredParents> parents,
			DeedCounts deeds,
			Genome genes) {
		static final Codec<FigureV4> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				SimIdCodecs.FIGURE.fieldOf("id").forGetter(FigureV4::id),
				Name.CODEC.fieldOf("name").forGetter(FigureV4::name),
				Identifier.CODEC.fieldOf("race").forGetter(FigureV4::race),
				Codec.INT.fieldOf("birthYear").forGetter(FigureV4::birthYear),
				optionalInt("deathYear").forGetter(FigureV4::deathYear),
				Identifier.CODEC.optionalFieldOf("deathCause").forGetter(FigureV4::deathCause),
				Identifier.CODEC.fieldOf("profession").forGetter(FigureV4::profession),
				SimIdCodecs.SITE.optionalFieldOf("homeSite").forGetter(FigureV4::homeSite),
				STORED_PARENTS.codec().optionalFieldOf("parentage").forGetter(FigureV4::parents),
				DEEDS.optionalFieldOf("deeds", DeedCounts.EMPTY).forGetter(FigureV4::deeds),
				Genome.CODEC.optionalFieldOf("genes", Genome.EMPTY).forGetter(FigureV4::genes))
				.apply(instance, FigureV4::new));

		DataResult<Salvaged> upgrade() {
			return salvage(Figure.restore(id, name, race, birthYear, deathYear, deathCause, profession,
					homeSite, Optional.empty(), deeds, genes), parents);
		}
	}

	/** The v5 figure, exactly as v5 wrote it: a person with no affiliation on the record. Frozen. */
	private record FigureV5(
			FigureId id,
			Name name,
			Identifier race,
			int birthYear,
			OptionalInt deathYear,
			Optional<Identifier> deathCause,
			Identifier profession,
			Optional<SiteId> homeSite,
			DeedCounts deeds,
			Genome genes) {
		static final Codec<FigureV5> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				SimIdCodecs.FIGURE.fieldOf("id").forGetter(FigureV5::id),
				Name.CODEC.fieldOf("name").forGetter(FigureV5::name),
				Identifier.CODEC.fieldOf("race").forGetter(FigureV5::race),
				Codec.INT.fieldOf("birthYear").forGetter(FigureV5::birthYear),
				optionalInt("deathYear").forGetter(FigureV5::deathYear),
				Identifier.CODEC.optionalFieldOf("deathCause").forGetter(FigureV5::deathCause),
				Identifier.CODEC.fieldOf("profession").forGetter(FigureV5::profession),
				SimIdCodecs.SITE.optionalFieldOf("homeSite").forGetter(FigureV5::homeSite),
				DEEDS.optionalFieldOf("deeds", DeedCounts.EMPTY).forGetter(FigureV5::deeds),
				Genome.CODEC.optionalFieldOf("genes", Genome.EMPTY).forGetter(FigureV5::genes))
				.apply(instance, FigureV5::new));

		/**
		 * Unaffiliated, and that is what the save says rather than a default standing in for what it
		 * does not say. Nothing in a v5 world could be belonged to: no civilization is founded outside
		 * a test, so every figure on that disk genuinely belonged to nothing, and the slot's empty
		 * state is the honest reading rather than a lossy one.
		 */
		DataResult<Salvaged> upgrade() {
			return DataResult.success(Salvaged.of(Figure.restore(id, name, race, birthYear, deathYear,
					deathCause, profession, homeSite, Optional.empty(), deeds, genes)));
		}
	}

	/**
	 * A death read from a save older than the cause field carries {@link #UNRECORDED_CAUSE}, and
	 * someone still alive carries nothing — the record invariant is that the two travel together.
	 */
	private static Optional<Identifier> unrecordedCauseFor(OptionalInt deathYear) {
		return deathYear.isPresent() ? Optional.of(UNRECORDED_CAUSE) : Optional.empty();
	}
}
