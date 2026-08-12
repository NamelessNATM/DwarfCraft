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
 * The stored half of the global figure ledger: every full figure record the world has minted, in
 * one always-loaded map (§S6.2). Stubs live next door in {@link TombstoneLedgerData} — its own
 * file, because it is append-only and outgrows this one by orders of magnitude.
 *
 * <p>Always-loaded is the point. Resolving a sword's "belonged to King X" must answer without
 * loading X's home region, and a {@link FigureId} is a hash — it does not carry its region, so
 * there is nothing to load even if a caller wanted to. Completeness here is what makes §S2.3's
 * never-fails contract true rather than aspirational.
 *
 * <p>This class holds records and nothing else. {@link FigureLedger} owns the operations, because
 * minting has to reach region storage and a {@link SavedData} has to be no-arg constructible.
 */
public class FigureLedgerData extends SavedData {
	public static final int DATA_VERSION = 3;

	private static final Codec<List<Figure>> ENTRIES_CODEC =
			FigureCodecs.FIGURE.codec().listOf().validate(FigureLedgerData::rejectDuplicates);

	/** Frozen (§S6.5): v1 figures carried no race and stored deeds as event ids. */
	private static final Codec<List<Figure>> V1_ENTRIES_CODEC =
			FigureCodecs.FIGURE_V1.listOf().validate(FigureLedgerData::rejectDuplicates);

	/** Frozen (§S6.5): v2 figures recorded that somebody died and not what of (§A7.1). */
	private static final Codec<List<Figure>> V2_ENTRIES_CODEC =
			FigureCodecs.FIGURE_V2.listOf().validate(FigureLedgerData::rejectDuplicates);

	private static final MapCodec<FigureLedgerData> V1 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			V1_ENTRIES_CODEC.optionalFieldOf("figures", List.of()).forGetter(FigureLedgerData::entries))
			.apply(instance, FigureLedgerData::new));

	private static final MapCodec<FigureLedgerData> V2 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			V2_ENTRIES_CODEC.optionalFieldOf("figures", List.of()).forGetter(FigureLedgerData::entries))
			.apply(instance, FigureLedgerData::new));

	private static final MapCodec<FigureLedgerData> V3 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			ENTRIES_CODEC.optionalFieldOf("figures", List.of()).forGetter(FigureLedgerData::entries))
			.apply(instance, FigureLedgerData::new));

	public static final SaveFormat<FigureLedgerData> FORMAT = SaveFormat.writing(DATA_VERSION, V3)
			.alsoReading(1, V1)
			.alsoReading(2, V2)
			.build();

	public static final Codec<FigureLedgerData> CODEC = FORMAT.codec();

	/** Iteration order is never observed; {@link #entries()} sorts so encoding is stable. */
	private final Map<FigureId, Figure> records = new HashMap<>();

	public FigureLedgerData() {
	}

	private FigureLedgerData(List<Figure> entries) {
		for (Figure entry : entries) {
			records.put(entry.id(), entry);
		}
	}

	/**
	 * The record for {@code id}, or a well-formed absence. Never null, and never a load: this is a
	 * map lookup and nothing more.
	 */
	Optional<Figure> find(FigureId id) {
		return Optional.ofNullable(records.get(Objects.requireNonNull(id, "id")));
	}

	boolean contains(FigureId id) {
		return records.containsKey(Objects.requireNonNull(id, "id"));
	}

	/** Writes {@code entry}, replacing any record under the same id. */
	void put(Figure entry) {
		records.put(entry.id(), entry);
		setDirty();
	}

	/**
	 * Drops the full record for {@code id}, which is only legal once its stub is in the tombstone
	 * ledger — the record moves file, it is never lost. Returns whether there was one.
	 */
	boolean remove(FigureId id) {
		if (records.remove(id) == null) {
			return false;
		}

		setDirty();
		return true;
	}

	public int size() {
		return records.size();
	}

	/** Every record, ordered by id so an unchanged ledger always encodes to identical bytes. */
	public List<Figure> entries() {
		List<Figure> entries = new ArrayList<>(records.values());
		entries.sort(Comparator.comparing(entry -> entry.id().uuid()));
		return entries;
	}

	/**
	 * Two records under one id is unrecoverable ambiguity — the surviving one would depend on file
	 * order, and every reference in the world points at that id. Refuse the save instead.
	 */
	private static DataResult<List<Figure>> rejectDuplicates(List<Figure> entries) {
		Set<FigureId> seen = new HashSet<>(entries.size());

		for (Figure entry : entries) {
			if (!seen.add(entry.id())) {
				return DataResult.error(() -> "duplicate figure record for " + entry.id().display());
			}
		}

		return DataResult.success(entries);
	}
}
