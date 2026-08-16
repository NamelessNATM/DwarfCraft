package com.dwarfcraft.sim.name;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.harness.SourceScan;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * <b>§S10.16(6), written before the field it fences.</b> The adjective-ordering value is read in
 * the name generator and nowhere else.
 *
 * <p>The design opened by claiming the ordering key "generalises well past names" — one scalar
 * buying correct modifier order anywhere descriptors stack — and closed with <i>take this
 * verbatim</i>. §S10.11 censused that claim against DF and falsified it: four read instructions
 * binary-wide, in two functions, one of which is a Lua export with no consumer. No item
 * description, no artifact descriptor, no engraving, no announcement — DF's item and artifact
 * naming runs through the same generator and never touches the value. The generalisation was the
 * part that did not survive.
 *
 * <p>So the rule is private to {@code sim.name}, and this test is written <em>first</em>, ahead of
 * the field. A fence built after the fact has to remove a reader somebody already needed; a fence
 * built before means the field lands already unreachable, and the second reader is refused on the
 * commit that proposes it rather than argued about later. The reader who would add one is not being
 * careless — a modifier-ordering key is genuinely the right shape for a title or an artifact
 * descriptor, which is exactly why the claim was believed in the first place. What §S10.11
 * establishes is that DF's value is not evidence for it, and the falsified generalisation is what
 * this refuses to have quietly reinstated.
 *
 * <h2>What is allowed to name it</h2>
 *
 * <p>Two places. {@link #GENERATOR} reads it — the swap in §S10.11 is the one consumer there will
 * ever be. {@link #DECLARATION} carries it: §S10.11 puts the value on the concept rather than the
 * language, so {@code LexiconEntry} declares the field, serialises it, and holds its pairing check
 * in both directions. Declaring is not reading, and the rest of the lexicon package is not covered by
 * either — being in the same package as the declaration is not permission.
 *
 * <p>The scan is crude on purpose, and matches a family of spellings rather than one: it sees the
 * read the way a person reading the diff would, and neither a rename nor an accessor wrapped in a
 * helper satisfies it. Comments and string literals are stripped first ({@link SourceScan#code}),
 * because prose explaining why there is no second reader is the opposite of adding one.
 *
 * <p>Its one blind spot, stated rather than papered over: a foreign file could read the JSON key off
 * a raw {@code JsonElement} without ever spelling the identifier, and no source scan catches that.
 * It is uncovered, and that is the whole of what is claimed about it — a javadoc asserting that some
 * other file is the only parser would go on reading as reassurance the day a second parser lands,
 * and a scan is the only form such a claim can take without going stale silently.
 */
class AdjectiveOrderingIsPrivateTest {
	private static final Path MAIN = Path.of("src/main/java");

	/** The one reader: the name generator, where §S10.11's swap lives. */
	private static final Path GENERATOR = MAIN.resolve("com/dwarfcraft/sim/name");

	/** The one declaration: the concept carries the value and validates the pairing (§S10.11). */
	private static final Path DECLARATION = MAIN.resolve("com/dwarfcraft/sim/lexicon/LexiconEntry.java");

	/**
	 * The spellings the value could arrive under: {@code ADJ_DIST} as DF names it, and the
	 * adjective-distance and adjective-ordering readings of what it means. Deliberately wider than
	 * whichever one the field ends up with, because the failure this guards against is a second
	 * reader added in good faith, and somebody adding one names it after the idea rather than after
	 * this test.
	 */
	private static final Pattern ORDERING = Pattern.compile(
			"adj(?:ective)?_?(?:dist(?:ance)?|order(?:ing)?)", Pattern.CASE_INSENSITIVE);

	/** The guard itself. Passes today because the field does not exist yet; that is the point. */
	@Test
	void nothingOutsideTheNameGeneratorReadsTheOrderingValue() {
		assertEquals(List.of(), offenders(mainSources()),
				"the adjective-ordering value is read outside the name generator. §S10.11 censused that "
						+ "generalisation and falsified it — DF's own item and artifact naming never "
						+ "touches the field — so a second consumer here is original work being "
						+ "justified by a precedent that does not exist. Build the ordering it needs "
						+ "on its own terms, or amend §S10.11 and rewrite this guard on purpose");
	}

	/**
	 * The other half of the done criterion: the scan <em>fails</em> when a read is added elsewhere.
	 *
	 * <p>Written against a synthetic file rather than a real one, because proving it means committing
	 * the violation the test forbids. Each line is a shape the second reader would plausibly take —
	 * the field, the accessor, DF's own token, and a helper that launders the read through a local
	 * name — so the guard is shown to catch the thing it claims to catch and not merely to be green.
	 */
	@Test
	void aReadAddedElsewhereIsCaught() {
		Path descriptor = MAIN.resolve("com/dwarfcraft/sim/artifact/ArtifactDescriptor.java");

		List<String> reads = List.of(
				"int adjDist = entry.adjectiveDistance();",
				"return left.adjDistance() - right.adjDistance();",
				"private static final String ADJ_DIST = \"adj_dist\";",
				"words.sort(comparingInt(Descriptor::adjectiveOrdering));");

		for (String read : reads) {
			List<String> caught =
					offenders(Map.of(descriptor, "class ArtifactDescriptor {\n\t" + read + "\n}"));

			assertEquals(1, caught.size(),
					() -> "the guard does not catch a read spelled: " + read);

			// Reported against the file, not just counted — an offender the message cannot name is
			// one nobody can find. The line quoted back has its literals blanked by SourceScan.code.
			assertTrue(caught.getFirst().startsWith(descriptor + " -> "),
					() -> "the offender was not reported against its file: " + caught.getFirst());
		}
	}

	/**
	 * A guard over a path is one typo away from watching nothing and reporting no offenders — the
	 * same green as the property holding. So: the tree is walked, the two allowed places are where
	 * this test says they are, and the scan demonstrably reads the files it is skipping.
	 */
	@Test
	void theGuardIsWatchingTheTreeItThinksItIs() {
		Map<Path, String> sources = mainSources();

		assertTrue(sources.size() >= 100,
				"src/main/java yielded " + sources.size() + " files. Either the tree moved or the walk "
						+ "is reading nothing, and the guard above has been passing on an empty set");

		assertTrue(Files.isDirectory(GENERATOR),
				"the name generator is not at " + GENERATOR + " any more. It is the one package "
						+ "allowed to read the ordering value; find where it went and name it here, "
						+ "rather than leaving the allowance pointed at a directory that is gone");

		assertTrue(Files.exists(DECLARATION),
				"the concept record is not at " + DECLARATION + " any more. §S10.11 puts the ordering "
						+ "value on the concept, so whatever declares one is what this guard exempts");

		// The walk reaches both allowed places and would have reported them if they were not exempt:
		// a pattern that is definitely in each, run through the same matcher.
		assertFalse(matches(sources, Pattern.compile("class NameComposer")).isEmpty(),
				"the walk did not find NameComposer under the generator package — it is not reading "
						+ "what it thinks it is reading");

		assertFalse(matches(sources, Pattern.compile("record LexiconEntry")).isEmpty(),
				"the walk did not find the LexiconEntry declaration — the exemption above is pointed "
						+ "at a file this scan never sees");
	}

	/**
	 * The fence is discriminating, not just restrictive. Drawing an adjective is ordinary work that
	 * happens all over — {@link LexiconWordTables#adjective} does it, titles do it — and a pattern
	 * that fired on the word {@code adjective} would forbid the slot instead of the ordering key,
	 * make every future adjective consumer route around a guard for no reason, and be deleted the
	 * first time it got in somebody's way.
	 */
	@Test
	void drawingAnAdjectiveIsNotReadingTheOrderingValue() {
		Path elsewhere = MAIN.resolve("com/dwarfcraft/sim/title/TitleRenderer.java");

		assertEquals(List.of(), offenders(Map.of(elsewhere,
				"""
				class TitleRenderer {
					Optional<String> adjective(RandomSource random) {
						return tables.adjective(random);
					}
				}
				""")),
				"the guard fires on an ordinary adjective draw. It is meant to fence one ordering "
						+ "scalar (§S10.11), not the adjective slot, which every name and title uses");
	}

	/** Which of {@code sources} name the ordering value in code, outside the two places allowed. */
	private static List<String> offenders(Map<Path, String> sources) {
		List<String> offenders = new ArrayList<>();

		sources.forEach((path, source) -> {
			if (allowed(path)) {
				return;
			}

			for (String line : SourceScan.code(source).lines().toList()) {
				if (ORDERING.matcher(line).find()) {
					offenders.add(path + " -> " + line.strip());
				}
			}
		});

		return offenders;
	}

	/** The same matcher without the allowance, for asserting the walk sees a file at all. */
	private static List<String> matches(Map<Path, String> sources, Pattern pattern) {
		List<String> found = new ArrayList<>();

		sources.forEach((path, source) -> {
			if (pattern.matcher(SourceScan.code(source)).find()) {
				found.add(path.toString());
			}
		});

		return found;
	}

	private static boolean allowed(Path path) {
		return path.startsWith(GENERATOR) || path.equals(DECLARATION);
	}

	private static Map<Path, String> mainSources() {
		Map<Path, String> sources = new LinkedHashMap<>();

		try (Stream<Path> tree = Files.walk(MAIN)) {
			for (Path path : tree.filter(path -> path.toString().endsWith(".java")).toList()) {
				sources.put(path, Files.readString(path));
			}
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot walk " + MAIN.toAbsolutePath(), failure);
		}

		return sources;
	}
}
