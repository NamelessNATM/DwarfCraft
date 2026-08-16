package com.dwarfcraft.sim.work;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.RecordComponent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * §2.4's copying rules as a build failure: <b>copying mints no content record, leaves no mark on the
 * copy, and the count of copies is a query rather than a field.</b>
 *
 * <p><b>None of the three has a symptom.</b> A copy that minted a record would produce a second work
 * with the same title and a different author fact, and nothing would report it — the ledger would
 * simply hold more books than anybody wrote. A scribe mark on the carrier would serialize, round
 * trip and read back perfectly; it would only be wrong in that a player could then tell a copy from
 * an original, which §2.4 says they may not. A stored count would pass every test in this package
 * and disagree with the log for the first time in a save nobody would connect to it. So each is
 * asserted structurally, on the commit that introduces it, in the shape a person reading the diff
 * would see it — the same trade {@code ProxyMintCallSiteTest} makes for locatable proxies.
 */
class CopyIsNotAMintTest {
	private static final Path MAIN = Path.of("src/main/java");
	private static final Path WORK = MAIN.resolve("com/dwarfcraft/sim/work");

	/** The files copying runs through, in both clocks. None of them may compose. */
	private static final List<Path> COPYING = List.of(
			WORK.resolve("CopyEvent.java"),
			WORK.resolve("CopyLedger.java"),
			WORK.resolve("CopyLedgerData.java"),
			WORK.resolve("CopyLedgerStorage.java"),
			WORK.resolve("ScribeCopy.java"),
			MAIN.resolve("com/dwarfcraft/sim/stage/PerSiteStage.java"));

	/** Words for a count of copies, and for the marks a copy must not carry. */
	private static final List<String> FORBIDDEN_FIELDS = List.of("copycount", "copies", "copy",
			"generation", "scribe", "copiedfrom", "rarity", "fame");

	/**
	 * <b>Copying never mints a content record.</b> A work is built by composition and by nothing
	 * else, and enters the world through the calls listed here. Copying reaches neither.
	 *
	 * <p>One file per clock, and that is the whole list: the generation clock composes into a scratch
	 * library and the commit stage installs what it produced (§S7.4), and the live clock composes
	 * straight into the world's ledger because there is no pass to commit (§2.7). A third name
	 * appearing in either set is a third way for a work to come into existence.
	 */
	@Test
	void aWorkIsBuiltWhereItIsComposedAndNowhereElse() {
		assertEquals(Set.of("RegionLibrary.java", "LiveComposition.java"),
			filesMatching(Pattern.compile("new WrittenContent\\(")),
			"something other than composition builds a content record (§2.1)");

		assertEquals(Set.of("RegionCommitter.java", "LiveComposition.java"),
			filesMatching(Pattern.compile("\\.register\\(work\\)")),
			"a work is entered into the content ledger somewhere other than the two composing clocks");
	}

	/** And no file on either clock's copying path can do either of those things. */
	@Test
	void nothingOnTheCopyingPathComposes() {
		for (Path file : COPYING) {
			String source = read(file);
			String name = file.getFileName().toString();

			assertFalse(source.contains("new WrittenContent("),
				name + " builds a content record; copying points at the record that already exists");
			assertFalse(source.contains(".register("),
				name + " registers into a ledger; a copy is an event, not a record (§2.1)");
		}
	}

	/**
	 * <b>The copy carries no mark.</b> A physical object holds excerpts — a work, a volume and what
	 * it has lost — and that is the whole of it — no author of the copy, no scribe, no generation number, no copied-from.
	 * There is no copy depth (§2.4), so an original and a fifth-hand copy are the same bytes.
	 */
	@Test
	void theCarrierHasNothingOnItThatCouldTellACopyFromAnOriginal() {
		assertEquals(List.of("excerpts"), componentNames(WorkCarrier.class));
		assertEquals(List.of("work", "volume", "damage"),
				componentNames(WorkCarrier.Excerpt.class));

		for (Class<?> type : List.of(WorkCarrier.class, WorkCarrier.Excerpt.class, PageRange.class)) {
			for (RecordComponent component : type.getRecordComponents()) {
				String name = component.getName().toLowerCase(Locale.ROOT);

				assertFalse(FORBIDDEN_FIELDS.contains(name),
					type.getSimpleName() + "." + component.getName() + " marks the object a copy was "
							+ "made into; there is no copy depth and no scribe on a book (§2.4)");
			}
		}
	}

	/**
	 * And nothing on the projection path writes one either. Vanilla counts generations on its own
	 * books; §2.4 declines that mechanic rather than adopting it, so the cover a book is given says
	 * nothing about how it came to exist.
	 */
	@Test
	void theProjectedBookIsAlwaysAnOriginal() {
		String projection = read(WORK.resolve("BookProjection.java"));

		assertTrue(projection.contains("new WrittenBookContent("),
			"the projection no longer builds vanilla's component; this scan is looking at the wrong "
					+ "code and would pass however the generation was set");

		assertFalse(Pattern.compile("new WrittenBookContent\\([^;]*?,\\s*[1-9]", Pattern.DOTALL)
				.matcher(projection).find(),
			"a projected book carries a non-zero copy generation; vanilla's copy depth is a mechanic "
					+ "§2.4 disabled rather than adopted");
	}

	/**
	 * <b>The count is a query.</b> The record of a work holds no number about copies, and neither
	 * does the event. The only stored thing is the log itself.
	 */
	@Test
	void nothingPersistedHoldsACountOfCopies() {
		for (Class<?> type : List.of(WrittenContent.class, CopyEvent.class, Judgement.class)) {
			for (RecordComponent component : type.getRecordComponents()) {
				String name = component.getName().toLowerCase(Locale.ROOT);

				if (type == CopyEvent.class && (name.equals("scribe") || name.equals("work"))) {
					// The event is where the hand belongs: it is a fact about an act, and the reason
					// a live copy can be attributed at all without the book saying anything.
					continue;
				}

				assertFalse(FORBIDDEN_FIELDS.contains(name),
					type.getSimpleName() + "." + component.getName() + " is a stored answer to a "
							+ "question the copy log already answers (§2.1)");
			}
		}

		// And the store writes the log and nothing beside it — a cached total would be the same
		// defect one level down, and would survive a reload disagreeing with the events it summarises.
		assertEquals(Set.of("copies"), fieldNames(read(WORK.resolve("CopyLedgerData.java"))),
			"the copy log persists something other than its events");
	}

	/** The number a library works toward is stated once, where the seam that uses it is (§2.4). */
	@Test
	void theDesiredCountLivesInExactlyOnePlace() {
		assertEquals(Set.of("Library.java"), filesMatching(Pattern.compile("DESIRED_COPIES\\s*=")),
			"the desired-copies count is declared in more than one place, and the two can disagree");
	}

	/**
	 * <b>The generation clock consults no desired count (§2.4, D8b), and this is what stops it coming
	 * back.</b> §2.4 gives the two clocks different budgets: generation scales attempts off what the
	 * destination holds, and the per-work target belongs to the live census that diffs what a place
	 * wants against what is physically there.
	 *
	 * <p><b>No symptom, like the three above.</b> A refusal reinstated in {@code wanted} would read as
	 * a library sensibly declining to make a third copy, and every test in the package would pass; the
	 * cost is only visible four centuries later, as every place in a region saturating at everything
	 * that region ever wrote and then copying nothing for two hundred years. So it is asserted where a
	 * reviewer would see it: the constant is declared and read by nobody in {@code src/main}, and the
	 * files copying runs through do not name it at all.
	 *
	 * <p>When the live census lands it will read the count, and this test will need the file it reads
	 * it in added to the first set — which is the point. Adding {@code RegionLibrary} or
	 * {@code PerSiteStage} to it instead is putting the live clock's rule back on the generation one.
	 */
	@Test
	void nothingOnTheGenerationClockConsultsTheDesiredCount() {
		assertEquals(Set.of("Library.java"),
			filesMatching(Pattern.compile("DESIRED_COPIES|desiredCopies")),
			"a desired-copies count is read outside the interface that declares it; §2.4 puts it on "
					+ "the live clock's census and nothing else has one");

		// And in that file it is only declared, never used: a default method reading it would be the
		// refusal living one level up from where it used to be, and the scan above cannot see that.
		assertEquals(List.of("int DESIRED_COPIES = 2;"), code(read(WORK.resolve("Library.java")))
				.filter(line -> line.contains("DESIRED_COPIES") || line.contains("desiredCopies"))
				.toList(),
			"the generation seam reads a number the live clock owns; §2.4's desired count is declared "
					+ "here and consulted by the census, not by this interface");

		for (Path file : COPYING) {
			assertTrue(code(read(file))
					.noneMatch(line -> line.toLowerCase(Locale.ROOT).contains("desired")),
				file.getFileName() + " weighs a copy against a desired count; the generation budget is "
						+ "a function of what the destination holds and of nothing else (§2.4)");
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

	/**
	 * The lines of {@code source} that are code, trimmed: javadoc and comments dropped, because what
	 * a file says about a rule is not the file applying it.
	 */
	private static Stream<String> code(String source) {
		return source.lines()
				.map(String::strip)
				.filter(line -> !line.startsWith("*") && !line.startsWith("/*")
						&& !line.startsWith("//"));
	}

	private static Set<String> fieldNames(String source) {
		Set<String> fields = new TreeSet<>();
		Pattern.compile("(?:optionalF|f)ieldOf\\(\"([a-z_]+)\"").matcher(source).results()
				.forEach(match -> fields.add(match.group(1)));
		return fields;
	}

	private static List<String> componentNames(Class<?> type) {
		return Stream.of(type.getRecordComponents()).map(RecordComponent::getName).toList();
	}

	private static String read(Path path) {
		try {
			return Files.readString(path);
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + path.toAbsolutePath(), failure);
		}
	}
}
