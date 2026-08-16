package com.dwarfcraft.sim.narrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
 * <h2>Why this guards a path and not a package (C2)</h2>
 *
 * <p>Until C2 the guarded set was "every file under {@code sim/narrate}", and that was the same set
 * as the narration path because nothing else lived there. §2.4's subject choice broke the
 * coincidence: composition scans the event log to decide what a work is <em>about</em>, which is a
 * read of the record that has to be allowed, and it lives in {@code sim.work} — the same package as
 * {@link com.dwarfcraft.sim.work.Pages}, which assembles what goes <em>on</em> the pages and must
 * never see the record for exactly the reason above. One package, two sides of the line, so the line
 * cannot be drawn at a package any more.
 *
 * <p>It is named as a path instead: the renderer, plus the book-side file that feeds it. Widening
 * the guard rather than renaming past it is the point — a design change that makes a guard wrong is
 * a reason to rewrite the guard and say so, and {@code Pages} is precisely where the convenient
 * lookup would have gone once the ledger existed and the file next door was reading it.
 *
 * <p>What is <em>not</em> guarded is composition. {@link com.dwarfcraft.sim.work.NarrativeReferences}
 * reads the event log deliberately: what a book may be about is a fact about the world, and what a
 * book says is a fact about its author. §2.6 keeps those orthogonal, and this test is the second
 * half of that sentence.
 *
 * <p>{@code NarratorIsNotABookFeatureTest} guards {@code sim.narrate} against {@code sim.work} for a
 * different reason (books are one consumer of this renderer, not its owner), and reads source text
 * the same crude way: it sees the dependency as a person reading the diff would, and an indirection
 * does not satisfy it.
 */
class NarratorReadsNoRecordTest {
	private static final Path NARRATE = Path.of("src/main/java/com/dwarfcraft/sim/narrate");

	/**
	 * The book layer's narration file: what a work says on its pages, assembled per author against
	 * their beliefs and never against the event log — its own javadoc says so, and this is what holds
	 * it to it. It sits beside composition, which may read the ledger; being in the same package as
	 * something allowed is not being allowed.
	 */
	private static final Path PAGES = Path.of("src/main/java/com/dwarfcraft/sim/work/Pages.java");

	/**
	 * Every package holding what actually happened, plus the assembler that stands between them and
	 * the renderer.
	 *
	 * <p>{@code sim.event} is first because it is the one this test was written ahead of: §S6.2 says
	 * events are global, persisted records, and the guard existed before the package so that the
	 * ledger would land already unreachable from here rather than be walled off afterwards, in the
	 * week somebody needed one lookup. C2 landed the record and the read seam, and nothing below
	 * changed to admit them.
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

	/**
	 * What {@link #PAGES} may not name.
	 *
	 * <p>Narrower than {@link #RECORD} by necessity rather than by leniency: the pages are assembled
	 * <em>by</em> asking the figure ledger, the claim ledger and the recollection assembler, so most
	 * of that list is this file's ordinary work. The event log is the one it must never reach, and it
	 * is the whole of what "the account is not checked against what happened" means on this path.
	 */
	private static final List<String> EVENT_LOG = List.of("com.dwarfcraft.sim.event");

	@Test
	void theRendererDoesNotNameTheRecord() {
		assertEquals(List.of(), offenders(sources(), RECORD),
				"sim.narrate reached what actually happened. The renderer is handed one knower's "
						+ "account and renders it; a renderer that could look the event up would be "
						+ "omniscient, and every kind of wrongness §2.6 asks a player to weigh would "
						+ "have to be implemented on purpose instead (§2.3)");
	}

	@Test
	void thePagesDoNotNameTheEventLog() {
		assertEquals(List.of(), offenders(List.of(PAGES), EVENT_LOG),
				"Pages reached the event log. Every account on a page is assembled against the "
						+ "author's holder id — an author who never heard of a battle writes nothing "
						+ "about it, and one who heard a stale version writes the stale version. A "
						+ "lookup here would correct exactly the accounts §2.3 exists to leave wrong. "
						+ "Choosing what a work is about is the other question and belongs to §2.4's "
						+ "composition, next door");
	}

	/** The guard is worth nothing if it is watching an empty directory or a moved package. */
	@Test
	void theGuardedFilesAreTheOnesThatExist() {
		assertTrue(sources().size() >= 5,
				"sim.narrate has fewer sources than the narrator is made of — moved, or this path "
						+ "is stale and the scan above has been passing on nothing");

		assertTrue(Files.exists(PAGES),
				"the book-side narration path is not at " + PAGES + " any more. Whatever assembles "
						+ "what a work says on its pages is what this guard is for; find it and name "
						+ "it here rather than leaving the scan pointed at a file that is gone");

		// The scan fires on this file for something that is definitely in it. Without this, a guard
		// over one named file is one typo away from watching nothing and reporting no offenders —
		// which is the same green as the property holding.
		assertFalse(offenders(List.of(PAGES), List.of("com.dwarfcraft.sim.recall")).isEmpty(),
				"the scan found no mention of sim.recall in Pages, which assembles its accounts "
						+ "through it. The scan is not reading what it thinks it is reading, and the "
						+ "event-log guard above has been passing on an empty file");
	}

	/** Which of {@code files} name any of {@code packages} in code, as a person reading a diff would. */
	private static List<String> offenders(List<Path> files, List<String> packages) {
		List<String> offenders = new ArrayList<>();

		for (Path source : files) {
			for (String line : read(source).lines().toList()) {
				String code = line.strip();

				// Javadoc may discuss any of it — the design does, at length. Code may not touch it.
				if (code.startsWith("*") || code.startsWith("//")) {
					continue;
				}

				for (String package_ : packages) {
					if (code.contains(package_)) {
						offenders.add(source.getFileName() + " -> " + code);
					}
				}
			}
		}

		return offenders;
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
