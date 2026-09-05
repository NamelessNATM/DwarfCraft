package com.dwarfcraft.sim.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
 *
 * <p><b>This guard is green and says the token is nowhere; its other half is red and says why that
 * has to stay true.</b> {@code TierOneIsHeldOnAnAgreementSystemTest} is V7.1's marker, in the form
 * {@code NothingHeldIsForgottenTest} keeps: the absence of tier 1 is a decision, decisions are
 * invisible in a tree that does not contain them, and the build is what somebody reads six weeks
 * later. Neither guard is the other's spare — a scan that finds nothing reports nothing, and a
 * marker on its own would go on being satisfied by a world that had quietly grown the field.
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
	 *
	 * <p><b>And the refusal names the tier and what closes it</b> (V7.1). This is the only door the
	 * token has — the office record carries no component it could live in, so the cascade's entry
	 * gate has nothing to branch on and this refusal is where §7.1's loud failure had to go. A pack
	 * author copying a DF raws line meets the message here and nowhere else, and "unknown field" is
	 * the wrong sentence for a field that is understood perfectly well and refused on purpose.
	 */
	@Test
	void aPackDeclaringAnAppointerFailsTheLoadNamingWhatClosesTheTier(@TempDir Path pack)
			throws IOException {
		Path file = pack.resolve("data/dwarfcraft/dwarfcraft/office/castellan.json");
		Files.createDirectories(file.getParent());
		Files.writeString(file, "{\"precedence\": 30, \"population_threshold\": 0, "
				+ "\"appointer\": \"dwarfcraft:monarch\"}");

		IllegalStateException thrown = assertThrows(IllegalStateException.class,
				() -> ShippedOffices.load(List.of(pack)));

		assertTrue(thrown.getMessage().contains("office/castellan.json"), thrown.getMessage());
		assertTrue(thrown.getMessage().contains("tier 1"), thrown.getMessage());
		assertTrue(thrown.getMessage().contains("agreement"), thrown.getMessage());
		assertFalse(thrown.getMessage().contains("unknown field"),
				"the token is held, not misspelled, and the two refusals are what keep 'this build "
						+ "does not have that tier' and 'you meant a different word' apart: "
						+ thrown.getMessage());
	}

	/**
	 * And the ordinary case still gets the ordinary sentence, or the split above buys nothing.
	 *
	 * <p>A misspelled field is somebody reaching for a field that exists, and the list of what an
	 * office accepts is the answer. Held-and-refused is a different failure with a different reader,
	 * and a loader that gave both the same message would be a loader where §7.1's ruling was written
	 * down in a place nobody reads.
	 */
	@Test
	void aMisspelledFieldIsStillMerelyUnknown(@TempDir Path pack) throws IOException {
		Path file = pack.resolve("data/dwarfcraft/dwarfcraft/office/castellan.json");
		Files.createDirectories(file.getParent());
		Files.writeString(file, "{\"precedance\": 30, \"population_threshold\": 0}");

		IllegalStateException thrown = assertThrows(IllegalStateException.class,
				() -> ShippedOffices.load(List.of(pack)));

		assertTrue(thrown.getMessage().contains("unknown field"), thrown.getMessage());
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
