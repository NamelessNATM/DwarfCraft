package com.dwarfcraft.sim.figure;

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

	public static final MapCodec<Figure.Parentage> PARENTAGE = RecordCodecBuilder.mapCodec(instance -> instance.group(
			SimIdCodecs.FIGURE.fieldOf("mother").forGetter(Figure.Parentage::mother),
			SimIdCodecs.FIGURE.fieldOf("father").forGetter(Figure.Parentage::father))
			.apply(instance, Figure.Parentage::new));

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
			PARENTAGE.codec().optionalFieldOf("parentage").forGetter(Figure::parentage),
			DEEDS.optionalFieldOf("deeds", DeedCounts.EMPTY).forGetter(Figure::deeds))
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
	public static final Codec<Figure> FIGURE_V1 = FigureV1.CODEC.flatXmap(
			v1 -> DataResult.success(v1.upgrade()),
			figure -> DataResult.error(() -> "the v1 figure layout is a reader; version "
					+ FigureLedgerData.DATA_VERSION + " is what writes"));

	/**
	 * The frozen v2 figure entry (§S6.5). Decode only, for the same reason as {@link #FIGURE_V1}:
	 * v2 recorded that somebody died and not what of.
	 */
	public static final Codec<Figure> FIGURE_V2 = FigureV2.CODEC.flatXmap(
			v2 -> DataResult.success(v2.upgrade()),
			figure -> DataResult.error(() -> "the v2 figure layout is a reader; version "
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
			Optional<Figure.Parentage> parentage,
			List<EventId> deeds) {
		static final Codec<FigureV1> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				SimIdCodecs.FIGURE.fieldOf("id").forGetter(FigureV1::id),
				Name.CODEC.fieldOf("name").forGetter(FigureV1::name),
				Codec.INT.fieldOf("birthYear").forGetter(FigureV1::birthYear),
				optionalInt("deathYear").forGetter(FigureV1::deathYear),
				Identifier.CODEC.fieldOf("profession").forGetter(FigureV1::profession),
				SimIdCodecs.SITE.optionalFieldOf("homeSite").forGetter(FigureV1::homeSite),
				PARENTAGE.codec().optionalFieldOf("parentage").forGetter(FigureV1::parentage),
				SimIdCodecs.EVENT.listOf().optionalFieldOf("deeds", List.of()).forGetter(FigureV1::deeds))
				.apply(instance, FigureV1::new));

		Figure upgrade() {
			// The event ids are dropped, not translated: v1 gave a deed no kind, and no build ever
			// wrote the event ledger they point at. The tally is what actually survives.
			DeedCounts counts = deeds.isEmpty()
					? DeedCounts.EMPTY
					: DeedCounts.of(UNATTRIBUTED_DEED, deeds.size());

			return Figure.restore(id, name, UNRECORDED_RACE, birthYear, deathYear,
					unrecordedCauseFor(deathYear), profession, homeSite, parentage, counts);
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
			Optional<Figure.Parentage> parentage,
			DeedCounts deeds) {
		static final Codec<FigureV2> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				SimIdCodecs.FIGURE.fieldOf("id").forGetter(FigureV2::id),
				Name.CODEC.fieldOf("name").forGetter(FigureV2::name),
				Identifier.CODEC.fieldOf("race").forGetter(FigureV2::race),
				Codec.INT.fieldOf("birthYear").forGetter(FigureV2::birthYear),
				optionalInt("deathYear").forGetter(FigureV2::deathYear),
				Identifier.CODEC.fieldOf("profession").forGetter(FigureV2::profession),
				SimIdCodecs.SITE.optionalFieldOf("homeSite").forGetter(FigureV2::homeSite),
				PARENTAGE.codec().optionalFieldOf("parentage").forGetter(FigureV2::parentage),
				DEEDS.optionalFieldOf("deeds", DeedCounts.EMPTY).forGetter(FigureV2::deeds))
				.apply(instance, FigureV2::new));

		Figure upgrade() {
			return Figure.restore(id, name, race, birthYear, deathYear,
					unrecordedCauseFor(deathYear), profession, homeSite, parentage, deeds);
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
