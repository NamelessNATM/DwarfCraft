package com.dwarfcraft.sim.narrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * F2's structural done criterion: <b>the narrator cannot reach the event log</b>.
 *
 * <p>DF's legends narrator is omniscient, and it is omniscient for a structural reason rather than
 * a design one — its renderer reads the record, so every sentence it produces is true. §2.3's
 * narrator must not be able to, because stale and secondhand wrongness are supposed to arrive as
 * ordinary output of the ordinary path: an account assembled from what one figure believes
 * ({@code Recollection}) is wrong exactly when that figure is, and nothing downstream can quietly
 * check it against what happened.
 *
 * <p>The way that property is lost is not a redesign. It is one convenient lookup — a year that
 * would read better if it were the real one, a name the account did not bind — added by somebody
 * who has the ledger in front of them and does not think of it as omniscience. So the reach is
 * refused rather than discouraged, and this test is what refuses it.
 *
 * <p><b>{@code sim.recall} is on the list too</b>, and it is the one that matters most day to day:
 * it is the package that <em>does</em> read beliefs, it sits directly above this one, and a narrator
 * that called back into it would be a renderer fetching its own input. The dependency points one
 * way — assembler over renderer — and this is where that is stated.
 *
 * <p>{@code NarratorIsNotABookFeatureTest} guards the same package against {@code sim.work} for a
 * different reason (books are one consumer of this renderer, not its owner), and reads source text
 * the same crude way: it sees the dependency as a person reading the diff would, and an indirection
 * does not satisfy it.
 */
class NarratorReadsNoRecordTest {
	private static final Path NARRATE = Path.of("src/main/java/com/dwarfcraft/sim/narrate");

	/**
	 * Every package holding what actually happened, plus the assembler that stands between them and
	 * this one.
	 *
	 * <p>{@code sim.event} is named ahead of existing: §S6.2 says events are global, persisted
	 * records, and when that ledger lands it must land already unreachable from here. A guard added
	 * afterwards is a guard added after the week somebody needed one lookup.
	 */
	private static final List<String> RECORD = List.of(
			"com.dwarfcraft.sim.event",
			"com.dwarfcraft.sim.recall",
			"com.dwarfcraft.sim.claim",
			"com.dwarfcraft.sim.history",
			"com.dwarfcraft.sim.legends",
			"com.dwarfcraft.sim.figure",
			"com.dwarfcraft.sim.artifact",
			"com.dwarfcraft.sim.journal",
			"com.dwarfcraft.sim.region");

	@Test
	void nothingInNarrateNamesTheRecord() {
		List<String> offenders = new ArrayList<>();

		for (Path source : sources()) {
			for (String line : read(source).lines().toList()) {
				String code = line.strip();

				// Javadoc may discuss any of it — the design does, at length. Code may not touch it.
				if (code.startsWith("*") || code.startsWith("//")) {
					continue;
				}

				for (String package_ : RECORD) {
					if (code.contains(package_)) {
						offenders.add(source.getFileName() + " -> " + code);
					}
				}
			}
		}

		assertEquals(List.of(), offenders,
				"sim.narrate reached what actually happened. The renderer is handed one knower's "
						+ "account and renders it; a renderer that could look the event up would be "
						+ "omniscient, and every kind of wrongness §2.6 asks a player to weigh would "
						+ "have to be implemented on purpose instead (§2.3)");
	}

	/** The guard is worth nothing if it is watching an empty directory or a moved package. */
	@Test
	void theGuardedPackageIsTheOneThatExists() {
		assertTrue(sources().size() >= 5,
				"sim.narrate has fewer sources than the narrator is made of — moved, or this path "
						+ "is stale and the scan above has been passing on nothing");
	}

	private static List<Path> sources() {
		try (Stream<Path> tree = Files.walk(NARRATE)) {
			return tree.filter(path -> path.toString().endsWith(".java")).toList();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static String read(Path source) {
		try {
			return Files.readString(source);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
