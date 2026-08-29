package com.dwarfcraft.sim.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.harness.SourceScan;
import com.dwarfcraft.sim.harness.TestPacks;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * V0.1's guard, and it is written before the office templates it guards (§7.1).
 *
 * <h2>What goes wrong, and why nothing would say so</h2>
 *
 * <p>The residue cascade's entry gate is an {@code else}: <b>if the office declares an appointer,
 * tier 1 runs and tier 2 is never reached.</b> Tier 1 draws its candidates from the appointer's own
 * promises of office, and we have no agreements, no promises and no proxy for either (§9). So an
 * office declaring an appointer in this tree is a seat that is permanently and silently unfillable
 * — filled by nothing, retried every year forever, and indistinguishable from an office whose
 * roster simply never came up.
 *
 * <p>That is the failure this project keeps having to tell apart from "the pass did not run"
 * (§7.5), and it is the failure a template author would introduce by copying a DF raws line. So the
 * guard exists before there is anything for it to catch: the day a template declares an appointer,
 * the build fails rather than the world quietly seating one fewer person a year.
 *
 * <h2>Two scans, because there are two ways in</h2>
 *
 * <p>A template could declare the token, or the code could grow a field for it. Both are checked,
 * and the code scan is the one that also holds tier 1 itself shut: an {@code appointer} identifier
 * anywhere in {@code src/main/java} means somebody has started building the arm, and the arm
 * arrives with an agreement system or not at all.
 *
 * <p>Comments and string literals are stripped by {@link SourceScan}, which is what lets this file
 * and the ones it guards write down <em>why</em> there is no appointer without the guard firing on
 * its own rationale.
 */
class NoOfficeDeclaresAnAppointerTest {
	/** Where a pack declares its offices, under any namespace the shipped root carries. */
	private static final Path OFFICES = TestPacks.SHIPPED.resolve("data");

	private static final Pattern APPOINTER = Pattern.compile("appointer", Pattern.CASE_INSENSITIVE);

	/**
	 * The data half. Scanned as text rather than through the loader on purpose: the loader's field
	 * whitelist is one of the things a change could relax, and a guard that ran through it would be
	 * relaxed by the same edit.
	 */
	@Test
	void noShippedOfficeDeclaresAnAppointer() {
		Set<String> declaring = new TreeSet<>();

		for (Path file : officeFiles()) {
			if (APPOINTER.matcher(read(file)).find()) {
				declaring.add(file.getFileName().toString());
			}
		}

		assertEquals(Set.of(), declaring,
				"an office template declares an appointer. Tier 1 is not built (§7.1) and its entry "
						+ "gate is an else, so that office's seat is filled by nothing, forever, and "
						+ "nothing anywhere reports it. Remove the token, or build tier 1 — which "
						+ "needs an agreement system, not a proxy");
	}

	/** The code half: the arm stays unbuilt, so nothing in the build knows what an appointer is. */
	@Test
	void nothingInTheBuildKnowsWhatAnAppointerIs() {
		assertEquals(Set.of(), SourceScan.filesMatching(APPOINTER),
				"tier 1 of the residue cascade is deliberately absent (§9) and re-arms on an "
						+ "agreement or promise system. A field or a call named for an appointer is "
						+ "half of it, and half of it is the unfillable seat this guard exists for");
	}

	/**
	 * The loader's half, driven as a datapack: the field whitelist is what turns the token into a
	 * load failure, and this is what says the whitelist has not quietly grown the field.
	 */
	@Test
	void aPackDeclaringAnAppointerFailsTheLoad(@TempDir Path pack) throws IOException {
		Path file = pack.resolve("data/dwarfcraft/dwarfcraft/office/castellan.json");
		Files.createDirectories(file.getParent());
		Files.writeString(file, "{\"precedence\": 30, \"population_threshold\": 0, "
				+ "\"appointer\": \"dwarfcraft:monarch\"}");

		IllegalStateException thrown = assertThrows(IllegalStateException.class,
				() -> ShippedOffices.load(List.of(pack)));

		assertTrue(thrown.getMessage().contains("office/castellan.json"), thrown.getMessage());
	}

	/** And the data scan has to be looking at the templates, or it passes by looking nowhere. */
	@Test
	void theScanSeesEveryShippedOffice() {
		assertEquals(ShippedOffices.load().size(), officeFiles().size(),
				"the office files this guard scans are not the ones the loader reads; the scan is "
						+ "reading " + OFFICES.toAbsolutePath());
	}

	private static List<Path> officeFiles() {
		if (!Files.isDirectory(OFFICES)) {
			return List.of();
		}

		try (Stream<Path> files = Files.walk(OFFICES)) {
			return files.filter(path -> path.getParent() != null
					&& path.getParent().getFileName().toString().equals("office"))
					.filter(Files::isRegularFile)
					.toList();
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot walk " + OFFICES.toAbsolutePath(), failure);
		}
	}

	private static String read(Path file) {
		try {
			return Files.readString(file);
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + file.toAbsolutePath(), failure);
		}
	}
}
