package com.dwarfcraft.sim.work;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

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
 * §2.7's gate as a build failure: <b>writing alone enters nothing into the world, and a scribe is
 * what makes a work travel.</b>
 *
 * <p><b>The failure has no symptom, and it is the one that matters most on a server.</b> A live
 * composition that also bound its volumes, or projected a book, or logged a copy of itself, would
 * look exactly right from the author's side — they wrote a book and got a book. What it would
 * silently delete is the bound: propagation would stop being a function of how many scribes the
 * world has and start being a function of how much a player is willing to type, which is the
 * unbounded-content worry §2.7 disposes of and the whole reason the gate exists. Nothing counts
 * works, so nobody would be short of anything they knew to expect.
 *
 * <p>Reading source text is crude, and that is the point: it sees the call site the way a person
 * reading the diff would, and cannot be satisfied by an indirection. Same trade
 * {@code ProxyMintCallSiteTest} and {@code CopyIsNotAMintTest} make.
 */
class WritingIsNotPropagationTest {
	private static final Path MAIN = Path.of("src/main/java");
	private static final Path WORK = MAIN.resolve("com/dwarfcraft/sim/work");

	private static final Path LIVE_COMPOSITION = WORK.resolve("LiveComposition.java");

	/**
	 * <b>Composing produces a record and nothing physical.</b> Binding volumes, projecting a vanilla
	 * book and building an item stack are all downstream of a scribe; a live composition that did any
	 * of them would put a book in the world at the moment of writing.
	 */
	@Test
	void composingDuringPlayBuildsNoBook() {
		String source = read(LIVE_COMPOSITION);

		assertTrue(source.contains("content.register(work)"),
			"the live door no longer registers a content record; this scan is looking at the wrong "
					+ "code and would pass however much it built");

		for (String propagation : List.of("Volumes.bind(", "BookProjection", "ItemStackTemplate",
				"ItemStack", "WorkCarrier")) {
			assertFalse(source.contains(propagation),
				"LiveComposition names " + propagation + "; writing produces a record, and the book "
						+ "is a scribe's to make (§2.7)");
		}
	}

	/**
	 * <b>And it logs no copy of itself.</b> The copy that writing implies is not an act anybody
	 * performed — it is the one every count in §2.1 starts from — so a composition that appended an
	 * event would make every work born already wanted, and would put a player's book on a shelf the
	 * moment it was written.
	 */
	@Test
	void composingDuringPlayLogsNoCopy() {
		String source = read(LIVE_COMPOSITION);

		for (String logging : List.of("CopyEvent", "CopyLedger", "copies.record(")) {
			assertFalse(source.contains(logging),
				"LiveComposition names " + logging + "; the copy count is a query over acts of "
						+ "copying, and composing is not one (§2.1)");
		}
	}

	/**
	 * <b>The scribe is the only door.</b> A live copy is recorded in exactly one place, and that place
	 * demands a figure to stamp the event with — so nothing can propagate a work during play without
	 * somebody having done it, and the event says who (§2.7's attributability).
	 */
	@Test
	void theOnlyLiveRouteIntoTheWorldIsAScribe() {
		assertEquals(Set.of("ScribeCopy.java"), filesMatching(Pattern.compile("CopyEvent\\.byScribe\\(")),
			"something other than a scribe records a live copy; propagation would stop being capped "
					+ "by how many scribes the world has (§2.7)");

		String scribe = read(WORK.resolve("ScribeCopy.java"));

		assertTrue(Pattern.compile("public List<WorkCarrier> copy\\([^)]*FigureId scribe\\)")
				.matcher(scribe).find(),
			"the live copy no longer names the hand that made it; a propagated work must stay fully "
					+ "attributable, which is the whole of §2.7's griefing answer");
	}

	/**
	 * <b>Writing is unbounded and propagation is capped, so the cap is not on this path.</b> The
	 * per-author limit is the generation clock's list membership rule (§2.4), stated once. A second
	 * one on the live door would be the wrong half of §2.7's sentence, and would be invisible: a
	 * player would simply find that their later books did not exist.
	 */
	@Test
	void theLiveDoorCapsNothing() {
		String source = read(LIVE_COMPOSITION);

		for (String cap : List.of("MAX_BOOKS", "MAX_WORKS", "bookCountFor", "static final int MAX")) {
			assertFalse(source.contains(cap),
				"LiveComposition declares " + cap + "; §2.7 bounds propagation rather than writing");
		}
	}

	/** Every {@code .java} under {@code src/main/java} whose text matches, by file name. */
	private static Set<String> filesMatching(Pattern pattern) {
		Set<String> matched = new TreeSet<>();

		try (Stream<Path> sources = Files.walk(MAIN)) {
			sources.filter(path -> path.toString().endsWith(".java"))
					.filter(path -> pattern.matcher(read(path)).find())
					.forEach(path -> matched.add(path.getFileName().toString()));
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + MAIN.toAbsolutePath(), failure);
		}

		assertFalse(matched.isEmpty(), "nothing matched " + pattern + "; the scan is looking in the "
				+ "wrong place and would pass however many call sites existed");
		return matched;
	}

	private static String read(Path path) {
		try {
			return Files.readString(path);
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + path.toAbsolutePath(), failure);
		}
	}
}
