package com.dwarfcraft.sim.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.figure.TombstoneLedgerData;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.seed.RegionSeedData;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;

import org.junit.jupiter.api.Test;

import java.util.List;

class SaveFormatTest {
	/**
	 * A worked example of §S6.5 rather than a toy: v1 stored one population number under
	 * {@code population}, v2 stores a per-year list under {@code populations}. The v1 reader is
	 * frozen exactly as it shipped and adapted onto the current record with {@code xmap}.
	 */
	private record Settlement(String name, List<Integer> populations) {
	}

	private static final MapCodec<Settlement> V1 = RecordCodecBuilder.<V1Settlement>mapCodec(instance -> instance.group(
			Codec.STRING.fieldOf("name").forGetter(V1Settlement::name),
			Codec.INT.fieldOf("population").forGetter(V1Settlement::population))
			.apply(instance, V1Settlement::new))
			.xmap(old -> new Settlement(old.name(), List.of(old.population())),
					current -> new V1Settlement(current.name(), current.populations().getFirst()));

	private static final MapCodec<Settlement> V2 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			Codec.STRING.fieldOf("name").forGetter(Settlement::name),
			Codec.INT.listOf().fieldOf("populations").forGetter(Settlement::populations))
			.apply(instance, Settlement::new));

	private static final SaveFormat<Settlement> FORMAT = SaveFormat.writing(2, V2)
			.alsoReading(1, V1)
			.build();

	/** The done-criterion: an old file opens, and the next save is written in the new layout. */
	@Test
	void aV1FileLoadsUnderAV2WriterAndReSavesAsV2() {
		CompoundTag onDisk = new CompoundTag();
		onDisk.putInt(SaveFormat.VERSION_KEY, 1);
		onDisk.putString("name", "Goldhelm");
		onDisk.putInt("population", 42);

		Settlement loaded = FORMAT.codec().parse(NbtOps.INSTANCE, onDisk).getOrThrow();

		assertEquals(new Settlement("Goldhelm", List.of(42)), loaded);

		CompoundTag reSaved = (CompoundTag) FORMAT.codec().encodeStart(NbtOps.INSTANCE, loaded).getOrThrow();

		assertEquals(2, reSaved.getIntOr(SaveFormat.VERSION_KEY, -1));
		assertTrue(reSaved.contains("populations"), "the new layout was not written");
		assertFalse(reSaved.contains("population"), "the old field survived the upgrade");

		// And the upgraded file still reads, without going near the v1 reader.
		assertEquals(loaded, FORMAT.codec().parse(NbtOps.INSTANCE, reSaved).getOrThrow());
	}

	/** Exactly one writer: whichever version came in, the same version goes out. */
	@Test
	void everyValueIsWrittenAtTheCurrentVersion() {
		CompoundTag v1 = new CompoundTag();
		v1.putInt(SaveFormat.VERSION_KEY, 1);
		v1.putString("name", "Goldhelm");
		v1.putInt("population", 42);

		Settlement fromV1 = FORMAT.codec().parse(NbtOps.INSTANCE, v1).getOrThrow();
		Settlement fresh = new Settlement("Ironvein", List.of(3, 4, 5));

		for (Settlement value : List.of(fromV1, fresh)) {
			CompoundTag written = (CompoundTag) FORMAT.codec().encodeStart(NbtOps.INSTANCE, value).getOrThrow();
			assertEquals(FORMAT.writeVersion(), written.getIntOr(SaveFormat.VERSION_KEY, -1));
		}

		assertEquals(List.of(1, 2), FORMAT.readableVersions());
	}

	@Test
	void aVersionThisBuildCannotReadFailsWithAReason() {
		CompoundTag future = new CompoundTag();
		future.putInt(SaveFormat.VERSION_KEY, 3);
		future.putString("name", "Goldhelm");
		future.putIntArray("populations", new int[] {1});

		String error = FORMAT.codec().parse(NbtOps.INSTANCE, future).error().orElseThrow().message();

		assertTrue(error.contains("newer build"), () -> "unhelpful error: " + error);
		assertTrue(error.contains("[1, 2]"), () -> "error does not say what it can read: " + error);

		CompoundTag unversioned = new CompoundTag();
		unversioned.putString("name", "Goldhelm");

		assertTrue(FORMAT.codec().parse(NbtOps.INSTANCE, unversioned).error().isPresent(),
				"a file with no version must not be guessed at");
	}

	/** A v1 file whose payload is corrupt must fail as corruption, not silently as a version miss. */
	@Test
	void anOldFileThatIsMalformedStillFailsLoudly() {
		CompoundTag broken = new CompoundTag();
		broken.putInt(SaveFormat.VERSION_KEY, 1);
		broken.putString("name", "Goldhelm");

		assertTrue(FORMAT.codec().parse(NbtOps.INSTANCE, broken).error().isPresent());
	}

	@Test
	void aSecondWriterCannotBeRegistered() {
		assertThrows(IllegalArgumentException.class, () -> SaveFormat.writing(2, V2).alsoReading(2, V2));
		assertThrows(IllegalArgumentException.class, () -> SaveFormat.writing(2, V2).alsoReading(3, V2));
		assertThrows(IllegalArgumentException.class,
				() -> SaveFormat.writing(3, V2).alsoReading(1, V1).alsoReading(1, V1));
		assertThrows(IllegalArgumentException.class, () -> SaveFormat.writing(0, V2));
	}

	/**
	 * Every persisted format in the mod goes through this class. A new save file that hand-rolls its
	 * own version check is the thing §S6.5 is meant to stop, so every format and the readers it
	 * carries stay listed here — a reader can never be deleted, so the cost of adding one is a
	 * deliberate decision and this is where it is visible.
	 */
	@Test
	void theModsOwnFormatsCarryTheReadersTheyDeclare() {
		// v2 added race and swapped the deed list for tallies; v3 added the cause of death (§A7.1);
		// v4 stores the genes that used to be derived from a walk up the line (§D3); v5 took descent
		// off the record entirely, and its reader migrates the old field into links (§5.2); v6 added
		// the primary-entity slot, which no earlier world could have filled because none of them had
		// anything to belong to (§E4). Worlds written under any of the five still load through §S6.5.
		assertEquals(List.of(1, 2, 3, 4, 5, 6), FigureLedgerData.FORMAT.readableVersions());
		assertEquals(List.of(1), TombstoneLedgerData.FORMAT.readableVersions());
		assertEquals(List.of(1), RegionSeedData.FORMAT.readableVersions());
		assertEquals(List.of(1, 2), PopulationPoolData.FORMAT.readableVersions());

		assertEquals(FigureLedgerData.DATA_VERSION, FigureLedgerData.FORMAT.writeVersion());
		assertEquals(TombstoneLedgerData.DATA_VERSION, TombstoneLedgerData.FORMAT.writeVersion());
		assertEquals(RegionSeedData.DATA_VERSION, RegionSeedData.FORMAT.writeVersion());
		assertEquals(PopulationPoolData.DATA_VERSION, PopulationPoolData.FORMAT.writeVersion());
	}

	/** A save that goes out and comes back unchanged, through the real ledger formats. */
	@Test
	void theLedgerFormatsStampTheVersionTheyWrite() {
		Tag figures = FigureLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, new FigureLedgerData()).getOrThrow();
		Tag stubs = TombstoneLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, new TombstoneLedgerData()).getOrThrow();

		assertEquals(FigureLedgerData.DATA_VERSION, ((CompoundTag) figures).getIntOr(SaveFormat.VERSION_KEY, -1));
		assertEquals(TombstoneLedgerData.DATA_VERSION, ((CompoundTag) stubs).getIntOr(SaveFormat.VERSION_KEY, -1));
	}

	/** The v1 layout as it shipped. Never edited again — the bytes it reads are already on disks. */
	private record V1Settlement(String name, int population) {
	}
}
