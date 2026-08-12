package com.dwarfcraft.sim.journal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * The journal never corrects itself and nothing in it ever closes, as a build failure rather than a
 * promise (§2.5).
 *
 * <p>This is the one rule the section is written around, and it is the one an ordinary refactor
 * would delete without noticing: an entry that could be updated when better information arrives is
 * the obvious implementation, and it turns the journal into an oracle. An oracle answers what is
 * true; the journal answers what you were told, and every signal §2.6 asks the player to weigh —
 * recency, proximity, corroboration — is a comparison between sources that an oracle has already
 * made on their behalf. There would be nothing left to weigh and nothing lost that a reader could
 * see going.
 *
 * <p>Two halves, in the shape {@code Proxied} and {@code Judgement} use. Reflection asserts the
 * stored records cannot be changed at all; a source scan asserts the store grew no door onto them.
 * Reading source text is crude, and that is the point: it sees the method the way a person reading
 * the diff would, and an indirection introduced to satisfy it would be visible as exactly that.
 */
class JournalNeverClosesTest {
	private static final Path JOURNAL = Path.of("src/main/java/com/dwarfcraft/sim/journal");

	/**
	 * Verbs that would mean an entry had been reached and changed, or had acquired a state. Keyed by
	 * what a hit would mean, so a failure names the rule rather than the regex.
	 */
	private static final Map<String, Pattern> DOORS = Map.of(
			"edits an entry already filed (§2.5)",
			Pattern.compile("\\b(update|edit|amend|revise|rewrite|replace|correct)[A-Z(]"),
			"gives an entry a completed state (§2.5)",
			Pattern.compile("\\b(close|complete|resolve|finish|tick|check ?off)[A-Z(]"),
			"removes an entry from the record (§2.5)",
			Pattern.compile("\\b(remove|delete|clear|prune|cull|drop|purge|discard)[A-Z(]"),
			"reconciles entries against each other (§2.5)",
			Pattern.compile("\\b(reconcile|supersede|invalidate|dedupeContradict|freshestWins)"));

	/** Field names that would be a completed state by another name. */
	private static final Set<String> FORBIDDEN_FIELDS = Set.of("done", "closed", "complete",
			"completed", "resolved", "read", "seen", "acknowledged", "current", "superseded",
			"stale", "correct", "accurate", "verified", "confidence", "truth");

	/** The one that matters: nothing in the package can change a row that has been filed. */
	@Test
	void nothingInTheJournalCanBeCorrected() {
		Set<String> offences = new TreeSet<>();

		for (Path source : sources()) {
			String text = read(source);

			for (Map.Entry<String, Pattern> door : DOORS.entrySet()) {
				Matcher matcher = door.getValue().matcher(text);

				while (matcher.find()) {
					// The javadoc says these words constantly, and has to: the rule cannot be
					// explained without naming what it forbids. Only code counts.
					if (!inComment(text, matcher.start())) {
						offences.add(source.getFileName() + " " + door.getKey() + ": '"
								+ matcher.group() + "'");
					}
				}
			}
		}

		assertEquals(Set.of(), offences, "the journal grew a way to correct itself. An entry is "
				+ "what a source said, and learning something contradictory appends a second entry "
				+ "beside the first (§2.5) — if this is deliberate, the design decision being "
				+ "reversed is that the journal is not an oracle");
	}

	/** An entry is a value with no way to change it and no state to be in. */
	@Test
	void everyEntryShapeIsAnImmutableRecordWithNoStateField() {
		List<Class<?>> shapes = List.of(Acquisition.Taught.class, Acquisition.Asserted.class,
				JournalNote.class);

		for (Class<?> shape : shapes) {
			assertTrue(shape.isRecord(), shape.getSimpleName() + " is not a record, so it can hold "
					+ "a field somebody can set");

			for (Field field : shape.getDeclaredFields()) {
				if (field.isSynthetic()) {
					continue;
				}

				assertTrue(Modifier.isFinal(field.getModifiers()),
						shape.getSimpleName() + "." + field.getName() + " is not final");
				assertTrue(!FORBIDDEN_FIELDS.contains(field.getName().toLowerCase(Locale.ROOT)),
						shape.getSimpleName() + "." + field.getName() + " is a completed state by "
								+ "another name; nothing in the journal ever closes (§2.5)");
			}

			for (Method method : shape.getDeclaredMethods()) {
				assertTrue(method.getReturnType() != void.class || method.isSynthetic(),
						shape.getSimpleName() + "." + method.getName() + " returns nothing, so it "
								+ "exists to change something");
			}
		}
	}

	/**
	 * The store's whole surface, listed. Not a ban on names — a list of what may be there at all, so
	 * that a door added in any wording has to be added here too and read by whoever reviews it.
	 */
	@Test
	void theStoreExposesAppendingAndReadingAndNothingElse() {
		Set<String> allowed = Set.of("record", "write", "entries", "notes", "about", "size",
				"noteCount", "journalCount");
		Set<String> found = new TreeSet<>();

		for (Method method : JournalData.class.getDeclaredMethods()) {
			if (Modifier.isPublic(method.getModifiers()) && !method.isSynthetic()) {
				found.add(method.getName());
			}
		}

		found.removeAll(allowed);
		assertEquals(Set.of(), found, "JournalData grew a public method that is neither an append "
				+ "nor a read. Appending is the only operation (§2.5)");
	}

	/** And the entry the reading path files is built where it is filed, never fetched and altered. */
	@Test
	void theReadingPathBuildsItsEntryRatherThanReachingForOne() {
		String reading = read(Path.of("src/main/java/com/dwarfcraft/sim/work/Reading.java"));

		assertTrue(reading.contains("new Acquisition.Taught("),
				"the reading path stopped building its own entry");
		assertTrue(!reading.contains("journal.entries("),
				"the reading path reads the journal back, which is the first half of correcting it");
	}

	private static boolean inComment(String text, int at) {
		int lineStart = text.lastIndexOf('\n', at) + 1;
		String line = text.substring(lineStart, at).stripLeading();

		return line.startsWith("//") || line.startsWith("*") || line.startsWith("/*")
				|| commentDepth(text, at) > 0;
	}

	/** Whether {@code at} sits inside a block comment opened earlier in the file. */
	private static int commentDepth(String text, int at) {
		String before = text.substring(0, at);
		int opened = before.lastIndexOf("/*");
		int closed = before.lastIndexOf("*/");

		return opened > closed ? 1 : 0;
	}

	private static List<Path> sources() {
		try (Stream<Path> files = Files.walk(JOURNAL)) {
			List<Path> java = files.filter(path -> path.toString().endsWith(".java")).sorted().toList();
			assertTrue(java.size() >= 4, "the journal package moved; this test scans " + JOURNAL);
			return java;
		} catch (IOException failure) {
			throw new UncheckedIOException(failure);
		}
	}

	private static String read(Path source) {
		try {
			return Files.readString(source);
		} catch (IOException failure) {
			throw new UncheckedIOException(failure);
		}
	}
}
