package com.dwarfcraft.sim.figure;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.save.SaveFormat;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.stream.IntStream;
import java.util.stream.LongStream;

/**
 * The tombstone ledger: every stripped figure the world remembers, in its own always-resident save
 * file (§S6.2).
 *
 * <p><b>Append-only.</b> A stub is written once and never rewritten or removed. That is what makes
 * the file safe to hold references into — an id that resolved yesterday resolves today — and it is
 * why the on-disk order is simply the order things were remembered in.
 *
 * <p><b>Stored as columns, not as records.</b> This ledger is resident for the life of the server
 * and grows monotonically, so the per-entry object graph is the cost that matters, not the elegance
 * of the storage. A million stubs as {@code Tombstone} objects in a {@code HashMap} measured 249 MB
 * resident and 5.4 s to decode, with a 2.7 GB peak while the NBT tree and the records were both
 * alive — unacceptable for something that must simply exist on a 2 GB server. The same million as
 * parallel primitive arrays with an interned identifier palette loads in 0.26 s and holds ~100 MB,
 * because a load is eleven array reads rather than a million object graphs. {@code
 * TombstoneLedgerScaleTest} re-measures all of this and fails if it regresses.
 *
 * <p>A {@link Tombstone} is therefore materialised on resolve and thrown away — record on disk,
 * instance on demand, exactly the split in §S1. Lookup is an open-addressed probe on the id's
 * bits: O(1), no per-entry node, and no boxing.
 */
public final class TombstoneLedgerData extends SavedData {
	public static final int DATA_VERSION = 1;

	/** Sentinel in the dimension column. Palette indices are non-negative, so this cannot collide. */
	private static final int NO_DEATH_PLACE = -1;

	private static final Codec<int[]> INT_ARRAY = Codec.INT_STREAM.xmap(IntStream::toArray, IntStream::of);
	private static final Codec<long[]> LONG_ARRAY = Codec.LONG_STREAM.xmap(LongStream::toArray, LongStream::of);

	private static final MapCodec<TombstoneLedgerData> V1 = RecordCodecBuilder.<Columns>mapCodec(instance -> instance.group(
			Identifier.CODEC.listOf().optionalFieldOf("palette", List.of()).forGetter(Columns::palette),
			LONG_ARRAY.optionalFieldOf("ids", new long[0]).forGetter(Columns::ids),
			INT_ARRAY.optionalFieldOf("birthYears", new int[0]).forGetter(Columns::birthYears),
			INT_ARRAY.optionalFieldOf("deathYears", new int[0]).forGetter(Columns::deathYears),
			LONG_ARRAY.optionalFieldOf("deathYearPresence", new long[0]).forGetter(Columns::deathYearPresence),
			INT_ARRAY.optionalFieldOf("languages", new int[0]).forGetter(Columns::languages),
			INT_ARRAY.optionalFieldOf("nameTypes", new int[0]).forGetter(Columns::nameTypes),
			INT_ARRAY.optionalFieldOf("nameOffsets", new int[0]).forGetter(Columns::nameOffsets),
			INT_ARRAY.optionalFieldOf("nameParts", new int[0]).forGetter(Columns::nameParts),
			INT_ARRAY.optionalFieldOf("deathDimensions", new int[0]).forGetter(Columns::deathDimensions),
			LONG_ARRAY.optionalFieldOf("deathPositions", new long[0]).forGetter(Columns::deathPositions))
			.apply(instance, Columns::new))
			.flatXmap(TombstoneLedgerData::load, data -> DataResult.success(data.columns()));

	public static final SaveFormat<TombstoneLedgerData> FORMAT = SaveFormat.writing(DATA_VERSION, V1).build();

	public static final Codec<TombstoneLedgerData> CODEC = FORMAT.codec();

	private final List<Identifier> palette = new ArrayList<>();
	private final Map<Identifier, Integer> paletteIndex = new HashMap<>();

	private long[] idBits = new long[0];
	private int[] birthYears = new int[0];
	private int[] deathYears = new int[0];
	private long[] deathYearPresence = new long[0];
	private int[] languages = new int[0];
	private int[] nameTypes = new int[0];
	private int[] nameOffsets = {0};
	private int[] nameParts = new int[0];
	private int[] deathDimensions = new int[0];
	private long[] deathPositions = new long[0];

	private int size;
	private int namePartCount;

	/** Row + 1 per slot, 0 for empty. Open addressed, kept at most half full. */
	private int[] buckets = new int[16];

	public TombstoneLedgerData() {
	}

	/**
	 * The stub for {@code id}, or a well-formed absence. One probe and one allocation of the
	 * returned record; nothing else is touched.
	 */
	public Optional<Tombstone> find(FigureId id) {
		int row = row(Objects.requireNonNull(id, "id").uuid());
		return row < 0 ? Optional.empty() : Optional.of(materialise(row));
	}

	public boolean contains(FigureId id) {
		return row(Objects.requireNonNull(id, "id").uuid()) >= 0;
	}

	/**
	 * Remembers {@code stub}. Appending an id the ledger already holds is refused rather than
	 * overwritten: this file is the reason references never dangle, and a rewrite would mean an id
	 * resolving to two different pasts across one save.
	 */
	public void append(Tombstone stub) {
		Objects.requireNonNull(stub, "stub");
		UUID uuid = stub.id().uuid();

		if (row(uuid) >= 0) {
			throw new IllegalArgumentException("tombstone ledger already remembers "
					+ stub.id().display() + "; the ledger is append-only");
		}

		int row = size;
		grow(row + 1);

		idBits[row * 2] = uuid.getMostSignificantBits();
		idBits[row * 2 + 1] = uuid.getLeastSignificantBits();
		birthYears[row] = stub.birthYear();
		deathYears[row] = stub.deathYear().orElse(0);
		languages[row] = intern(stub.name().language());
		nameTypes[row] = intern(stub.name().nameType());

		if (stub.deathYear().isPresent()) {
			deathYearPresence[row >> 6] |= 1L << (row & 63);
		}

		for (Name.Part part : stub.name().parts()) {
			ensureNameCapacity(namePartCount + 2);
			nameParts[namePartCount++] = intern(part.concept());
			nameParts[namePartCount++] = intern(part.partOfSpeech());
		}

		nameOffsets[row + 1] = namePartCount;

		deathDimensions[row] = stub.deathLocation()
				.map(place -> intern(place.dimension()))
				.orElse(NO_DEATH_PLACE);
		deathPositions[row] = stub.deathLocation().map(place -> place.pos().asLong()).orElse(0L);

		size = row + 1;
		index(row);
		setDirty();
	}

	public int size() {
		return size;
	}

	/**
	 * Every stub, in the order they were remembered. Materialises the whole ledger — for debug
	 * commands and tests, never for a tick.
	 */
	public List<Tombstone> entries() {
		List<Tombstone> entries = new ArrayList<>(size);

		for (int row = 0; row < size; row++) {
			entries.add(materialise(row));
		}

		return entries;
	}

	private Tombstone materialise(int row) {
		int start = nameOffsets[row];
		int end = nameOffsets[row + 1];
		List<Name.Part> parts = new ArrayList<>((end - start) / 2);

		for (int i = start; i < end; i += 2) {
			parts.add(new Name.Part(palette.get(nameParts[i]), palette.get(nameParts[i + 1])));
		}

		Name name = new Name(palette.get(languages[row]), palette.get(nameTypes[row]), parts);
		OptionalInt deathYear = (deathYearPresence[row >> 6] & (1L << (row & 63))) != 0
				? OptionalInt.of(deathYears[row])
				: OptionalInt.empty();
		Optional<Tombstone.DeathPlace> place = deathDimensions[row] == NO_DEATH_PLACE
				? Optional.empty()
				: Optional.of(new Tombstone.DeathPlace(palette.get(deathDimensions[row]),
						BlockPos.of(deathPositions[row])));

		return new Tombstone(FigureId.fromUuid(new UUID(idBits[row * 2], idBits[row * 2 + 1])),
				name, birthYears[row], deathYear, place);
	}

	/** The row holding {@code uuid}, or -1. Linear probing over a table kept at most half full. */
	private int row(UUID uuid) {
		return (int) probe(uuid) - 1;
	}

	/**
	 * How many slots a lookup of {@code id} visits — the quantity that is O(1) here, and the one
	 * {@code TombstoneLedgerScaleTest} asserts on.
	 *
	 * <p><b>It is counted by the probe itself rather than by a copy of it.</b> A second loop written
	 * beside {@link #probe} could agree with it today and drift, and a test asserting a complexity
	 * class against a re-implementation of the thing measures the re-implementation.
	 */
	int probeLength(FigureId id) {
		return (int) (probe(Objects.requireNonNull(id, "id").uuid()) >>> 32);
	}

	/**
	 * One linear probe: {@code row + 1} in the low half — {@code 0} for a miss — and the number of
	 * slots visited in the high half.
	 *
	 * <p>Packed rather than returned as two values because this is the read every resolve in the
	 * world goes through, and a lookup that allocated a pair per call would be the cost the columnar
	 * layout exists to avoid. The step counter is an increment on a register: it is here because the
	 * property this table promises is a bound on <em>steps</em>, and a promise nothing can read is a
	 * promise nothing can check.
	 */
	private long probe(UUID uuid) {
		long msb = uuid.getMostSignificantBits();
		long lsb = uuid.getLeastSignificantBits();
		int mask = buckets.length - 1;
		int slot = mix(msb ^ lsb) & mask;
		long steps = 0;

		while (true) {
			int entry = buckets[slot];
			steps++;

			if (entry == 0) {
				return steps << 32;
			}

			int row = entry - 1;

			if (idBits[row * 2] == msb && idBits[row * 2 + 1] == lsb) {
				return (steps << 32) | (row + 1);
			}

			slot = (slot + 1) & mask;
		}
	}

	private void index(int row) {
		if ((size + 1) * 2 > buckets.length) {
			rebuildIndex(Math.max(16, Integer.highestOneBit(size * 4 - 1) << 1));
			return;
		}

		insert(buckets, row);
	}

	private void rebuildIndex(int capacity) {
		buckets = new int[capacity];

		for (int row = 0; row < size; row++) {
			insert(buckets, row);
		}
	}

	private void insert(int[] table, int row) {
		int mask = table.length - 1;
		int slot = mix(idBits[row * 2] ^ idBits[row * 2 + 1]) & mask;

		while (table[slot] != 0) {
			slot = (slot + 1) & mask;
		}

		table[slot] = row + 1;
	}

	private int intern(Identifier identifier) {
		Integer existing = paletteIndex.get(identifier);

		if (existing != null) {
			return existing;
		}

		int index = palette.size();
		palette.add(identifier);
		paletteIndex.put(identifier, index);
		return index;
	}

	private void grow(int rows) {
		if (rows <= birthYears.length) {
			return;
		}

		int capacity = Math.max(16, Integer.highestOneBit(rows - 1) << 1);
		idBits = Arrays.copyOf(idBits, capacity * 2);
		birthYears = Arrays.copyOf(birthYears, capacity);
		deathYears = Arrays.copyOf(deathYears, capacity);
		deathYearPresence = Arrays.copyOf(deathYearPresence, (capacity + 63) >> 6);
		languages = Arrays.copyOf(languages, capacity);
		nameTypes = Arrays.copyOf(nameTypes, capacity);
		nameOffsets = Arrays.copyOf(nameOffsets, capacity + 1);
		deathDimensions = Arrays.copyOf(deathDimensions, capacity);
		deathPositions = Arrays.copyOf(deathPositions, capacity);
	}

	private void ensureNameCapacity(int ints) {
		if (ints > nameParts.length) {
			nameParts = Arrays.copyOf(nameParts, Math.max(32, Integer.highestOneBit(ints - 1) << 1));
		}
	}

	private static int mix(long value) {
		long hash = value * 0xFF51_AFD7_ED55_8CCDL;
		hash ^= hash >>> 32;
		return (int) hash;
	}

	private Columns columns() {
		return new Columns(List.copyOf(palette),
				Arrays.copyOf(idBits, size * 2),
				Arrays.copyOf(birthYears, size),
				Arrays.copyOf(deathYears, size),
				Arrays.copyOf(deathYearPresence, (size + 63) >> 6),
				Arrays.copyOf(languages, size),
				Arrays.copyOf(nameTypes, size),
				Arrays.copyOf(nameOffsets, size + 1),
				Arrays.copyOf(nameParts, namePartCount),
				Arrays.copyOf(deathDimensions, size),
				Arrays.copyOf(deathPositions, size));
	}

	/**
	 * Rebuilds the ledger from stored columns. Every cross-column invariant is checked here rather
	 * than trusted: a truncated or hand-edited file must fail the load with a reason, not surface
	 * later as one figure wearing another's name.
	 */
	private static DataResult<TombstoneLedgerData> load(Columns columns) {
		int rows = columns.birthYears().length;

		DataResult<TombstoneLedgerData> lengths = checkLengths(columns, rows);

		if (lengths != null) {
			return lengths;
		}

		TombstoneLedgerData data = new TombstoneLedgerData();
		data.palette.addAll(columns.palette());

		for (int i = 0; i < data.palette.size(); i++) {
			data.paletteIndex.putIfAbsent(data.palette.get(i), i);
		}

		int paletteSize = data.palette.size();

		for (int i = 0; i < columns.nameParts().length; i++) {
			if (columns.nameParts()[i] < 0 || columns.nameParts()[i] >= paletteSize) {
				return DataResult.error(() -> "tombstone ledger name part references palette entry "
						+ "outside the palette");
			}
		}

		for (int row = 0; row < rows; row++) {
			if (columns.languages()[row] < 0 || columns.languages()[row] >= paletteSize
					|| columns.nameTypes()[row] < 0 || columns.nameTypes()[row] >= paletteSize
					|| columns.deathDimensions()[row] < NO_DEATH_PLACE
					|| columns.deathDimensions()[row] >= paletteSize) {
				return DataResult.error(() -> "tombstone ledger row references palette entry outside "
						+ "the palette");
			}

			if (columns.nameOffsets()[row] > columns.nameOffsets()[row + 1]
					|| (columns.nameOffsets()[row + 1] - columns.nameOffsets()[row]) % 2 != 0) {
				return DataResult.error(() -> "tombstone ledger name offsets are not a run of "
						+ "concept/part-of-speech pairs");
			}
		}

		if (rows > 0 && columns.nameOffsets()[rows] != columns.nameParts().length) {
			return DataResult.error(() -> "tombstone ledger name storage is truncated");
		}

		data.idBits = columns.ids().clone();
		data.birthYears = columns.birthYears().clone();
		data.deathYears = columns.deathYears().clone();
		data.deathYearPresence = Arrays.copyOf(columns.deathYearPresence(), Math.max(1, (rows + 63) >> 6));
		data.languages = columns.languages().clone();
		data.nameTypes = columns.nameTypes().clone();
		data.nameOffsets = columns.nameOffsets().length == 0 ? new int[] {0} : columns.nameOffsets().clone();
		data.nameParts = columns.nameParts().clone();
		data.deathDimensions = columns.deathDimensions().clone();
		data.deathPositions = columns.deathPositions().clone();
		data.size = rows;
		data.namePartCount = columns.nameParts().length;
		data.rebuildIndex(Math.max(16, Integer.highestOneBit(Math.max(1, rows) * 4 - 1) << 1));

		for (int row = 0; row < rows; row++) {
			UUID uuid = new UUID(data.idBits[row * 2], data.idBits[row * 2 + 1]);

			if (data.row(uuid) != row) {
				return DataResult.error(() -> "tombstone ledger holds two records for " + uuid);
			}
		}

		return DataResult.success(data);
	}

	private static DataResult<TombstoneLedgerData> checkLengths(Columns columns, int rows) {
		if (columns.ids().length != rows * 2
				|| columns.deathYears().length != rows
				|| columns.languages().length != rows
				|| columns.nameTypes().length != rows
				|| columns.deathDimensions().length != rows
				|| columns.deathPositions().length != rows
				|| columns.deathYearPresence().length != (rows + 63) >> 6
				|| (columns.nameOffsets().length != rows + 1
						&& !(rows == 0 && columns.nameOffsets().length == 0))) {
			return DataResult.error(() -> "tombstone ledger columns disagree on how many rows they hold");
		}

		if (columns.nameParts().length % 2 != 0) {
			return DataResult.error(() -> "tombstone ledger name storage is not a run of pairs");
		}

		return null;
	}

	private record Columns(
			List<Identifier> palette,
			long[] ids,
			int[] birthYears,
			int[] deathYears,
			long[] deathYearPresence,
			int[] languages,
			int[] nameTypes,
			int[] nameOffsets,
			int[] nameParts,
			int[] deathDimensions,
			long[] deathPositions) {
	}
}
