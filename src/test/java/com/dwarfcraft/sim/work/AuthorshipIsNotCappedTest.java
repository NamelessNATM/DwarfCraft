package com.dwarfcraft.sim.work;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.harness.SourceScan;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * §2.4 as a build failure: no composition path consults a count of an author's works.
 *
 * <p><b>What this guards is a deletion, not a threshold.</b> {@code MAX_WORKS_PER_AUTHOR = 3} was
 * adopted as DF's own bound and was a misreading of it — DF counts the artifacts a figure is
 * <em>carrying</em>, of any kind, so three inherited trinkets block composition as hard as three
 * books and a scholar who shelves what they write is never blocked at all. The constant modelled
 * carried inventory rather than authorship, and production is bounded at the eligibility gate
 * instead, which is where DF bounds it.
 *
 * <p><b>It is therefore a cap of any size that must not come back, not a cap of three.</b> A
 * re-tuned constant is the failure this test exists for: the number was never wrong, the quantity
 * was, and a cap of five reads as a solved problem exactly as a cap of three did. There is nothing
 * for a reviewer to notice — a threshold on a tally of works looks like ordinary bookkeeping in a
 * diff — so it is noticed here.
 *
 * <p>The tally itself stays and is read: {@code practice} is what §2.6's judgement rolls against.
 * What must not exist is a comparison of it, which is why the scans below look for the operator and
 * not for the read. Comments are stripped first ({@link SourceScan}), so the prose above and the
 * rationale in the composition path do not read as the thing they argue against.
 */
class AuthorshipIsNotCappedTest {
	private static final Path MAIN = Path.of("src/main/java");

	/** The files that decide whether a work is composed at all. */
	private static final List<Path> COMPOSITION_PATH = List.of(
			MAIN.resolve("com/dwarfcraft/sim/worklist/ScribeListProducer.java"),
			MAIN.resolve("com/dwarfcraft/sim/stage/CompositionStage.java"),
			MAIN.resolve("com/dwarfcraft/sim/work/LiveComposition.java"));

	/**
	 * <b>The constant is gone and no successor names itself.</b> Deliberately matched by shape
	 * rather than by its old spelling: {@code MAX_BOOKS_PER_AUTHOR} or {@code WORK_CAP} would be the
	 * same mistake under a name a search for the old one would miss.
	 */
	@Test
	void noConstantBoundsHowMuchOnePersonMayWrite() {
		assertEquals(
				Set.of(),
				SourceScan.filesMatching(Pattern.compile(
						"MAX_(WORKS|BOOKS)|(WORKS?|BOOKS?)_(PER_AUTHOR|CAP)|AUTHOR_(WORK|BOOK)")),
				"a per-author work cap is back (§2.4); it modelled DF's carried-artifact count and "
						+ "not authorship, so a re-tuned one is the same error at a new number — "
						+ "production is bounded at the eligibility gate instead");
	}

	/**
	 * <b>And nothing compares the tally.</b> The cap did not need a constant to come back: an
	 * inlined {@code < 3} against {@code composed_work} is the same gate without the name this
	 * test's first scan would catch.
	 */
	@Test
	void noComposedWorkTallyIsComparedAgainstAnything() {
		assertEquals(
				Set.of(),
				SourceScan.filesMatching(Pattern.compile(
						"count\\(\\s*[\\w.]*COMPOSED_WORK\\s*\\)\\s*[<>=!]"
								+ "|[<>]=?\\s*[\\w.]*\\s*\\.?count\\(\\s*[\\w.]*COMPOSED_WORK\\s*\\)")),
				"an author's work tally is being compared against something (§2.4); it is the "
						+ "quality input §2.6 rolls against and never a threshold, and a cap "
						+ "written inline is still a cap");

		// And the tally under the name it travels by. One comparison of it is legal and it is not a
		// cap: a negative practice is a caller bug, refused as an argument rather than as an
		// author. Anything else weighs how much somebody has written, which is the deleted rule.
		for (Path source : COMPOSITION_PATH) {
			String code = SourceScan.code(read(source));

			List<String> compared = Pattern.compile("\\bpractice\\s*([<>]=?)\\s*(-?\\w+)")
					.matcher(code)
					.results()
					.map(match -> match.group(1) + " " + match.group(2))
					.filter(comparison -> !comparison.equals("< 0"))
					.toList();

			assertEquals(List.of(), compared,
					source.getFileName() + " weighs how much somebody has written against a bound "
							+ "(§2.4); the cap was deleted rather than re-tuned, and practice is "
							+ "what §2.6's judgement rolls against");

			assertEquals(0,
					Pattern.compile("(?<![\\w>])\\s*[<>]=?\\s*practice\\b").matcher(code).results()
							.count(),
					source.getFileName() + " compares something against how much somebody has "
							+ "written (§2.4); a bound written the other way round is the same cap");
		}
	}

	/**
	 * <b>The list admits the living, unconditionally.</b> The strongest form the guard can take, and
	 * the one that outlives the spellings above: the producer has no branch in it at all, so there
	 * is nowhere for a rule about anybody's works to be reintroduced.
	 */
	@Test
	void theScribeListHasNoMembershipTestLeftToPutACapIn() {
		String producer = SourceScan.code(read(COMPOSITION_PATH.getFirst()));

		assertTrue(producer.contains("book.living()"), "the scribe list stopped reading the living; "
				+ "this scan is looking at the wrong file and would pass whatever gate was added");

		assertFalse(producer.contains("Deeds"),
				"the scribe list reads a deed tally again (§2.4); the only rule it may apply is "
						+ "being alive");

		assertEquals(0, Pattern.compile("\\bif\\b|\\?").matcher(producer).results().count(),
				"the scribe list grew a condition (§2.4); the cap it used to hold was a misreading "
						+ "of DF's carried-artifact count, and a new membership test here is where "
						+ "it would come back");
	}

	private static String read(Path path) {
		try {
			return Files.readString(path);
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + path.toAbsolutePath(), failure);
		}
	}
}
