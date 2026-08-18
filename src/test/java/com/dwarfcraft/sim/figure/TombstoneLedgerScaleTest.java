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
 *
 * <h2>The O(1) claim is counted, not timed</h2>
 *
 * <p>This test used to assert that a lookup at a million rows took no more wall-clock than one at a
 * thousand, within a factor. <b>That assertion measured the machine.</b> It passed run alone and
 * failed under a full parallel suite, on the same tree, for eight consecutive runs where nothing
 * touched the ledger — and the numbers it failed on (70 ns at 1k against 454 ns at 1M) are not a
 * complexity signal at all: a thousand rows fit in L2 and a million do not, so the ratio is the
 * memory hierarchy's and would be there for a table with a mathematically perfect O(1) probe.
 *
 * <p>What the table actually promises is a bound on the number of <b>slots a lookup visits</b>, and
 * that is load-independent — it is a function of the fill factor, which this table holds at or below
 * a half at every size. So that is what is asserted, read off {@link TombstoneLedgerData#probeLength}
 * — the probe's own counter, not a re-implementation of it. The timings are still measured and still
 * logged, because they are worth reading; nothing fails on one.
 */
class TombstoneLedgerScaleTest {
	private static final Logger LOG = LoggerFactory.getLogger("dwarfcraft-scale");

	private static final int ENTRIES = 1_000_000;
	private static final int PROBES = 200_000;
	private static final int CONCEPTS = 4000;

	/**
	 * The most slots an average lookup may visit. A table kept at or below half full needs about 1.5
	 * on a hit and 2.5 on a miss; this is measured against that with room for the hash to be less
	 * than perfect, and it does not move with the ledger's size because nothing about it should.
	 */
	private static final double PROBE_CEILING = 4.0;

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

		// A small ledger and a large one, probed identically: O(1) means the slots a lookup visits
		// stay flat as the table grows. Counted rather than timed — see the class note.
		TombstoneLedgerData small = build(1000, concepts);
		double smallSteps = steps(small, 1000);
		double largeSteps = steps(reloaded, ENTRIES);
		double smallNanos = probe(small, 1000, true);
		double largeNanos = probe(reloaded, ENTRIES, true);
		double smallLookupNanos = probe(small, 1000, false);
		double largeLookupNanos = probe(reloaded, ENTRIES, false);

		LOG.info("{} stubs: build {} ms, encode {} ms, decode {} ms, resident ~{} MB, "
						+ "probe {} slots at 1k vs {} at 1M; timings (not asserted) resolve {} ns "
						+ "vs {} ns, index {} ns vs {} ns",
				ENTRIES, buildMs, encodeMs, decodeMs, resident / (1024 * 1024),
				String.format("%.2f", smallSteps), String.format("%.2f", largeSteps),
				Math.round(smallNanos), Math.round(largeNanos),
				Math.round(smallLookupNanos), Math.round(largeLookupNanos));

		assertTrue(decodeMs < 3000, () -> "loading a million stubs took " + decodeMs + " ms");
		assertTrue(resident < 200L * 1024 * 1024,
				() -> "a million resident stubs held " + resident / (1024 * 1024) + " MB");

		// Flat, and flat under a ceiling. The ratio alone would pass a table whose probes had grown
		// long at both sizes; the ceiling alone would pass one that had doubled from very short.
		assertTrue(largeSteps < smallSteps * 1.5 + 0.5,
				() -> "lookup is not O(1): a probe visits " + smallSteps + " slots at 1k and "
						+ largeSteps + " at 1M, so its cost grows with the ledger");
		assertTrue(largeSteps < PROBE_CEILING,
				() -> "a lookup at a million rows visits " + largeSteps + " slots on average, over "
						+ "the " + PROBE_CEILING + " a table kept at most half full should need; the "
						+ "fill factor or the hash has moved");
	}

	/**
	 * The average number of slots a lookup visits — the load-independent quantity, and the one this
	 * test fails on.
	 *
	 * <p>Over the same half-hit, half-miss id set the timings use, because a miss is the expensive
	 * case for linear probing: it walks to the first empty slot instead of stopping at a match.
	 */
	private static double steps(TombstoneLedgerData ledger, int rows) {
		FigureId[] ids = ids(rows);
		long visited = 0;

		for (FigureId id : ids) {
			visited += ledger.probeLength(id);
		}

		return (double) visited / ids.length;
	}

	/**
	 * Half hits, half misses — a miss must be as cheap as a hit, or lookups degrade on cold ids.
	 * Ids are derived up front: deriving one costs a SHA-256 and would swamp the lookup being timed.
	 */
	private static double probe(TombstoneLedgerData ledger, int rows, boolean materialise) {
		FigureId[] ids = ids(rows);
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

	/** The id set both readings use: half of them in the ledger, half of them never written. */
	private static FigureId[] ids(int rows) {
		Random random = new Random(99);
		FigureId[] ids = new FigureId[PROBES];

		for (int i = 0; i < PROBES; i++) {
			ids[i] = random.nextBoolean()
					? figureId(random.nextInt(rows))
					: FigureId.of(RegionId.of(2, i % 512, i / 512), i);
		}

		return ids;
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
