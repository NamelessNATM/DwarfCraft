package com.dwarfcraft.sim.figure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.harness.TestPacks;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * F1's done-criterion, first half: the counter registry is data, and malformed hard-fails.
 *
 * <p>Driven through the loader the server runs, with the failure cases written as datapacks rather
 * than hand-built tables — a check that only fires when a test calls a constructor is not a check
 * the load performs. The second half — that nothing is declared without a live writer — is
 * {@link CounterProducerTest}, which reads the source rather than the resource manager.
 */
class CounterLoaderTest {
	@Test
	void theShippedCountersLoad() {
		Counters counters = ShippedCounters.load();

		assertTrue(counters.isDeclared(Deeds.SLEW_BEAST));
		assertTrue(counters.isDeclared(Deeds.COMPOSED_WORK));
		assertTrue(counters.isDeclared(FigureCodecs.UNATTRIBUTED_DEED));

		assertEquals(List.of(Deeds.COMPOSED_WORK, Deeds.SLEW_BEAST, FigureCodecs.UNATTRIBUTED_DEED),
				counters.ids(), "sorted, so the same world reads the same on any JVM");
	}

	/** A name no pack declares is not a declared counter, whatever a save may have on it. */
	@Test
	void anUndeclaredNameIsNotDeclared() {
		assertFalse(ShippedCounters.load().isDeclared(Identifier.parse("dwarfcraft:held_office")));
	}

	/**
	 * A counter entry is its name and nothing else. The field a pack writes in good faith is the
	 * dangerous case: nothing reads a counter's body, so tuning that never took effect would look
	 * exactly like tuning that did.
	 */
	@Test
	void aFieldFailsTheLoadNamingFileAndToken(@TempDir Path pack) throws IOException {
		write(pack, "held_office", "{\"threshold\": 3}");

		IllegalStateException thrown = assertThrows(IllegalStateException.class, () -> load(pack));

		assertTrue(thrown.getMessage().contains("counter/held_office.json"), thrown.getMessage());
		assertTrue(thrown.getMessage().contains("threshold"), thrown.getMessage());
	}

	/** And a body that is not an object at all. */
	@Test
	void aNonObjectFailsTheLoad(@TempDir Path pack) throws IOException {
		write(pack, "held_office", "[]");

		IllegalStateException thrown = assertThrows(IllegalStateException.class, () -> load(pack));

		assertTrue(thrown.getMessage().contains("not a JSON object"), thrown.getMessage());
	}

	/** A pack adds a counter by adding a file, which is the whole point of the table being data. */
	@Test
	void aPackAddsACounterByAddingAFile(@TempDir Path pack) throws IOException {
		write(pack, "held_office", "{}");

		Counters counters = ShippedCounters.load(List.of(TestPacks.SHIPPED, pack));

		assertEquals(ShippedCounters.load().size() + 1, counters.size());
		assertTrue(counters.isDeclared(Identifier.parse("dwarfcraft:held_office")));
	}

	/**
	 * A pack with no counters at all fails rather than loading an empty table. The shipped systems
	 * tally unconditionally, so an empty registry is every writer incrementing a name nothing
	 * declares.
	 */
	@Test
	void aPackWithNoCountersFailsTheLoad(@TempDir Path pack) throws IOException {
		Files.createDirectories(pack);

		IllegalArgumentException thrown =
				assertThrows(IllegalArgumentException.class, () -> load(pack));

		assertTrue(thrown.getMessage().contains("no counters loaded"), thrown.getMessage());
	}

	private static Counters load(Path pack) {
		return ShippedCounters.load(List.of(pack));
	}

	private static void write(Path pack, String counter, String json) throws IOException {
		Path file = pack.resolve("data/dwarfcraft/dwarfcraft/counter/" + counter + ".json");
		Files.createDirectories(file.getParent());
		Files.writeString(file, json);
	}
}
