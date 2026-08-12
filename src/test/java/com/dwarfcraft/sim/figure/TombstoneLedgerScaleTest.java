package com.dwarfcraft.sim.figure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.name.Name;

import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Random;

/**
 * The ledger at the size it is designed for: a million stubs, always resident.
 *
 * <p>A million is not arbitrary. It is roughly what a long-lived world reaches if stripping is ever
 * switched on (§S8.4), and the reference implementation's world files sit in that range — so this
 * is the size at which "always-loaded" either holds or quietly becomes a stall on every save.
 *
 * <p>The test runs inside the suite's ordinary heap. That is deliberate: needing a bigger one would
 * itself be the failure.
 */
class TombstoneLedgerScaleTest {
	private static final Logger LOG = LoggerFactory.getLogger("dwarfcraft-scale");

	private static final int ENTRIES = 1_000_000;
	private static final int PROBES = 200_000;
	private static final int CONCEPTS = 4000;

	private long encodeMillis;

	@Test
	void aMillionStubsLoadQuicklyAndResolveInConstantTime() {
		List<Identifier> concepts = new ArrayList<>(CONCEPTS);

		for (int i = 0; i < CONCEPTS; i++) {
			concepts.add(Identifier.fromNamespaceAndPath("dwarfcraft", "concept_" + i));
		}

		long buildStart = System.nanoTime();
		Tag encoded = encode(build(ENTRIES, concepts));
		long buildMs = millis(buildStart);
		long encodeMs = encodeMillis;

		long decodeStart = System.nanoTime();
		TombstoneLedgerData reloaded = TombstoneLedgerData.CODEC.parse(NbtOps.INSTANCE, encoded).getOrThrow();
		long decodeMs = millis(decodeStart);

		assertEquals(ENTRIES, reloaded.size());

		// Drop the source ledger and the tag: what is left is what a running server actually holds.
		encoded = null;
		long resident = resident();

		// A small ledger and a large one, probed identically: O(1) means the ratio stays flat.
		TombstoneLedgerData small = build(1000, concepts);
		double smallNanos = probe(small, 1000, true);
		double largeNanos = probe(reloaded, ENTRIES, true);
		double smallLookupNanos = probe(small, 1000, false);
		double largeLookupNanos = probe(reloaded, ENTRIES, false);

		LOG.info("{} stubs: build {} ms, encode {} ms, decode {} ms, resident ~{} MB, "
						+ "resolve {} ns at 1k vs {} ns at 1M, index probe {} ns vs {} ns",
				ENTRIES, buildMs, encodeMs, decodeMs, resident / (1024 * 1024),
				Math.round(smallNanos), Math.round(largeNanos),
				Math.round(smallLookupNanos), Math.round(largeLookupNanos));

		assertTrue(decodeMs < 3000, () -> "loading a million stubs took " + decodeMs + " ms");
		assertTrue(resident < 200L * 1024 * 1024,
				() -> "a million resident stubs held " + resident / (1024 * 1024) + " MB");
		assertTrue(largeNanos < smallNanos * 4 + 100,
				() -> "resolve is not O(1): " + smallNanos + " ns at 1k vs " + largeNanos + " ns at 1M");

		// The pure index probe, without materialising a record: this is the part that must not grow
		// with ledger size. What is left in the numbers above is the constant cost of building the
		// returned Tombstone, plus cache misses over a bigger working set.
		assertTrue(largeLookupNanos < smallLookupNanos * 4 + 100,
				() -> "lookup is not O(1): " + smallLookupNanos + " ns at 1k vs "
						+ largeLookupNanos + " ns at 1M");
	}

	/**
	 * Half hits, half misses — a miss must be as cheap as a hit, or lookups degrade on cold ids.
	 * Ids are derived up front: deriving one costs a SHA-256 and would swamp the lookup being timed.
	 */
	private static double probe(TombstoneLedgerData ledger, int rows, boolean materialise) {
		Random random = new Random(99);
		FigureId[] ids = new FigureId[PROBES];

		for (int i = 0; i < PROBES; i++) {
			ids[i] = random.nextBoolean()
					? figureId(random.nextInt(rows))
					: FigureId.of(RegionId.of(2, i % 512, i / 512), i);
		}

		int found = 0;

		for (FigureId id : ids) {
			if (materialise ? ledger.find(id).isPresent() : ledger.contains(id)) {
				found++;
			}
		}

		int warm = found;
		long start = System.nanoTime();

		for (FigureId id : ids) {
			if (materialise ? ledger.find(id).isPresent() : ledger.contains(id)) {
				found++;
			}
		}

		long elapsed = System.nanoTime() - start;
		assertTrue(warm > PROBES / 4, "the probe never hit anything, so it measured nothing");
		return (double) elapsed / PROBES;
	}

	private Tag encode(TombstoneLedgerData ledger) {
		long start = System.nanoTime();
		Tag encoded = TombstoneLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, ledger).getOrThrow();
		encodeMillis = millis(start);
		return encoded;
	}

	private static TombstoneLedgerData build(int entries, List<Identifier> concepts) {
		TombstoneLedgerData ledger = new TombstoneLedgerData();
		Identifier language = Identifier.fromNamespaceAndPath("dwarfcraft", "dwarvish");
		Identifier type = Identifier.fromNamespaceAndPath("dwarfcraft", "person");
		Identifier noun = Identifier.fromNamespaceAndPath("dwarfcraft", "noun");
		Random random = new Random(1);

		for (int i = 0; i < entries; i++) {
			Name name = new Name(language, type, List.of(
					new Name.Part(concepts.get(random.nextInt(CONCEPTS)), noun),
					new Name.Part(concepts.get(random.nextInt(CONCEPTS)), noun)));
			ledger.append(new Tombstone(figureId(i), name, 100 + i % 900,
					OptionalInt.of(1000 + i % 900), Optional.empty()));
		}

		return ledger;
	}

	/** Ids spread across regions and ordinals, so the index sees realistically scattered hashes. */
	private static FigureId figureId(int i) {
		return FigureId.of(RegionId.of(1, i % 512, i / 512), i % 4096);
	}

	private static long resident() {
		Runtime runtime = Runtime.getRuntime();

		for (int i = 0; i < 3; i++) {
			System.gc();
		}

		return runtime.totalMemory() - runtime.freeMemory();
	}

	private static long millis(long startNanos) {
		return (System.nanoTime() - startNanos) / 1_000_000;
	}
}
