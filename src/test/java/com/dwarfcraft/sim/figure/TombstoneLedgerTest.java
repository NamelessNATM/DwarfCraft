package com.dwarfcraft.sim.figure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.name.Name;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Random;

class TombstoneLedgerTest {
	private static final RegionId REGION = RegionId.of(0x1234_5678_9ABC_DEF0L, -3, 42);

	@Test
	void aStubComesBackExactlyAsItWentIn() {
		TombstoneLedgerData ledger = new TombstoneLedgerData();
		Tombstone plain = stub(1, 1102, OptionalInt.empty(), Optional.empty(), 1);
		Tombstone located = stub(2, 1102, OptionalInt.of(1140), Optional.of(new Tombstone.DeathPlace(
				Identifier.withDefaultNamespace("the_nether"), new BlockPos(-12, 64, 30))), 4);

		ledger.append(plain);
		ledger.append(located);

		assertEquals(plain, ledger.find(plain.id()).orElseThrow());
		assertEquals(located, ledger.find(located.id()).orElseThrow());
		assertTrue(ledger.contains(plain.id()));
		assertFalse(ledger.contains(FigureId.of(REGION, 99)));
		assertTrue(ledger.find(FigureId.of(REGION, 99)).isEmpty());
		assertEquals(2, ledger.size());
	}

	/** Append-only means append-only: a second write for one id is a defect, not an update. */
	@Test
	void rememberingSomeoneTwiceIsRefused() {
		TombstoneLedgerData ledger = new TombstoneLedgerData();
		ledger.append(stub(1, 1102, OptionalInt.of(1140), Optional.empty(), 2));

		assertThrows(IllegalArgumentException.class,
				() -> ledger.append(stub(1, 1102, OptionalInt.of(1140), Optional.empty(), 2)));
		assertThrows(IllegalArgumentException.class,
				() -> ledger.append(stub(1, 900, OptionalInt.empty(), Optional.empty(), 3)));
		assertEquals(1, ledger.size());
	}

	@Test
	void thousandsOfStubsSurviveASaveAndReloadUnchanged() {
		TombstoneLedgerData ledger = new TombstoneLedgerData();
		Map<FigureId, Tombstone> expected = new HashMap<>();
		Random random = new Random(7);

		for (int i = 0; i < 5000; i++) {
			OptionalInt deathYear = random.nextBoolean()
					? OptionalInt.of(1300 + random.nextInt(200))
					: OptionalInt.empty();
			Tombstone stub = stub(i,
					900 + random.nextInt(300),
					deathYear,
					deathYear.isPresent() && random.nextInt(10) == 0
							? Optional.of(new Tombstone.DeathPlace(Identifier.withDefaultNamespace("overworld"),
									new BlockPos(random.nextInt(2000) - 1000, 64, random.nextInt(2000) - 1000)))
							: Optional.empty(),
					1 + random.nextInt(4));
			ledger.append(stub);
			expected.put(stub.id(), stub);
		}

		Tag encoded = TombstoneLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, ledger).getOrThrow();
		TombstoneLedgerData reloaded = TombstoneLedgerData.CODEC.parse(NbtOps.INSTANCE, encoded).getOrThrow();

		assertEquals(ledger.entries(), reloaded.entries());
		assertEquals(encoded, TombstoneLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, reloaded).getOrThrow());

		for (Map.Entry<FigureId, Tombstone> entry : expected.entrySet()) {
			assertEquals(entry.getValue(), reloaded.find(entry.getKey()).orElseThrow());
		}

		// Append order is the file order: this ledger records the sequence things were forgotten in.
		assertEquals(expected.size(), reloaded.size());
	}

	/** A ledger that has remembered nobody writes nothing, and still answers. */
	@Test
	void anEmptyLedgerRoundTrips() {
		TombstoneLedgerData empty = new TombstoneLedgerData();
		Tag encoded = TombstoneLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, empty).getOrThrow();
		TombstoneLedgerData reloaded = TombstoneLedgerData.CODEC.parse(NbtOps.INSTANCE, encoded).getOrThrow();

		assertEquals(0, reloaded.size());
		assertTrue(reloaded.find(FigureId.of(REGION, 1)).isEmpty());

		reloaded.append(stub(1, 1102, OptionalInt.empty(), Optional.empty(), 1));
		assertEquals(1, reloaded.size());
	}

	/**
	 * A hand-edited or truncated file must fail the load with a reason. Silently accepting columns
	 * that disagree would hand one figure another's name, which no later check could detect.
	 */
	@Test
	void inconsistentColumnsAreRefusedAtLoad() {
		TombstoneLedgerData ledger = new TombstoneLedgerData();

		for (int i = 0; i < 4; i++) {
			ledger.append(stub(i, 1000 + i, OptionalInt.of(1100 + i), Optional.empty(), 2));
		}

		CompoundTag good = (CompoundTag) TombstoneLedgerData.CODEC
				.encodeStart(NbtOps.INSTANCE, ledger).getOrThrow();

		assertTrue(parseWith(good, "birthYears", new int[] {1000, 1001}).error().isPresent(),
				"a column short of rows must not load");
		assertTrue(parseWith(good, "nameParts", new int[] {0, 1}).error().isPresent(),
				"truncated name storage must not load");
		assertTrue(parseWith(good, "languages", new int[] {99, 99, 99, 99}).error().isPresent(),
				"a palette index outside the palette must not load");
		assertTrue(parseWith(good, "ids", new long[] {1, 1, 1, 1, 1, 1, 1, 1}).error().isPresent(),
				"two rows under one id must not load");
		assertTrue(TombstoneLedgerData.CODEC.parse(NbtOps.INSTANCE, good).result().isPresent(),
				"the unedited file must still load");
	}

	@Test
	void aFutureVersionIsRefusedRatherThanMisread() {
		TombstoneLedgerData ledger = new TombstoneLedgerData();
		ledger.append(stub(1, 1102, OptionalInt.empty(), Optional.empty(), 1));

		CompoundTag encoded = (CompoundTag) TombstoneLedgerData.CODEC
				.encodeStart(NbtOps.INSTANCE, ledger).getOrThrow();
		encoded.putInt("dataVersion", TombstoneLedgerData.DATA_VERSION + 1);

		assertTrue(TombstoneLedgerData.CODEC.parse(NbtOps.INSTANCE, encoded).error().isPresent());
	}

	private static com.mojang.serialization.DataResult<TombstoneLedgerData> parseWith(
			CompoundTag original, String field, Object replacement) {
		CompoundTag edited = original.copy();

		if (replacement instanceof int[] ints) {
			edited.putIntArray(field, ints);
		} else {
			edited.putLongArray(field, (long[]) replacement);
		}

		return TombstoneLedgerData.CODEC.parse(NbtOps.INSTANCE, edited);
	}

	private static Tombstone stub(int ordinal, int birthYear, OptionalInt deathYear,
			Optional<Tombstone.DeathPlace> place, int nameParts) {
		List<Name.Part> parts = new ArrayList<>(nameParts);

		for (int i = 0; i < nameParts; i++) {
			parts.add(new Name.Part(id("concept_" + (ordinal + i) % 200), id(i % 2 == 0 ? "noun" : "adjective")));
		}

		return new Tombstone(FigureId.of(REGION, ordinal), new Name(id("dwarvish"), id("person"), parts),
				birthYear, deathYear, place);
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
