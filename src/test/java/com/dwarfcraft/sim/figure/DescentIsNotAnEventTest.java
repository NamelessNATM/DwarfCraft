package com.dwarfcraft.sim.figure;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * E3's done criterion, as a build failure.
 *
 * <p>§5.2 says there is no birth event: descent lives in a two-way link and the prose is rendered
 * from the link type at read time. The way that is lost is not a redesign — it is one convenient
 * {@code EventAccount} during the week the narrator is being wired, which would put the same fact in
 * two places and leave the sentence rendered from the copy rather than from the record.
 *
 * <p>The other half is the field. {@code Figure.Parentage} is gone, so a re-added one would not
 * compile against anything here; what this catches is the name coming back somewhere else — a
 * parentage record on a draft, a helper that rebuilds one — which is how a second source of descent
 * gets in without anybody deciding to add one.
 *
 * <p>Reading source text is crude on purpose: it sees the dependency the way a person reading the
 * diff would, and an indirection does not satisfy it.
 * {@code NarratorIsNotABookFeatureTest} guards {@code sim.narrate} the same way.
 */
class DescentIsNotAnEventTest {
	/** Where descent is written, read and rendered. Nothing on this path may reach an event. */
	private static final List<Path> NARRATION_PATH = List.of(
			Path.of("src/main/java/com/dwarfcraft/sim/figure/Descent.java"),
			Path.of("src/main/java/com/dwarfcraft/sim/figure/LinkKind.java"),
			Path.of("src/main/java/com/dwarfcraft/sim/figure/Relationship.java"),
			Path.of("src/main/java/com/dwarfcraft/sim/birth"));

	/** The event tier, by every name it goes under. */
	private static final List<String> EVENTS = List.of(
			"com.dwarfcraft.sim.narrate", "EventAccount", "EventNarrator", "EventTokens", "EventId");

	private static final Path MAIN = Path.of("src/main/java/com/dwarfcraft");

	@Test
	void theParentageNarrationPathReachesNoEventPackage() {
		List<String> offenders = new ArrayList<>();

		for (Path source : NARRATION_PATH.stream().flatMap(DescentIsNotAnEventTest::sources).toList()) {
			for (String code : codeLines(source)) {
				for (String event : EVENTS) {
					if (code.contains(event)) {
						offenders.add(source.getFileName() + " -> " + code);
					}
				}
			}
		}

		assertEquals(List.of(), offenders,
				"descent reached the event tier; §5.2 renders the sentence from the link at read "
						+ "time, and an event beside the link would be the second copy");
	}

	/** There is no birth event type, so no identifier anywhere may name one. */
	@Test
	void noEventTypeNamesABirth() {
		List<String> offenders = new ArrayList<>();

		for (Path source : sources(MAIN).toList()) {
			for (String code : codeLines(source)) {
				if (code.matches(".*fromNamespaceAndPath\\([^)]*[Bb]irth.*")) {
					offenders.add(source.getFileName() + " -> " + code);
				}
			}
		}

		assertEquals(List.of(), offenders,
				"something declared a birth identifier; a birth is a pair of links and has no type "
						+ "for a bank to be keyed by (§5.2)");
	}

	/** And nothing reads or writes a parentage field, because there is no longer one to read. */
	@Test
	void nothingNamesAParentageField() {
		List<String> offenders = new ArrayList<>();

		for (Path source : sources(MAIN).toList()) {
			for (String code : codeLines(source)) {
				// The on-disk field name survives inside the frozen readers, which is the whole of
				// the migration: they are the only place the word may appear in a string.
				if (code.contains("Parentage") || code.matches(".*\\bparentage\\(\\).*")) {
					offenders.add(source.getFileName() + " -> " + code);
				}
			}
		}

		assertEquals(List.of(), offenders,
				"descent came back as a field beside the links it is supposed to be (§5.2)");
	}

	private static Stream<Path> sources(Path root) {
		if (!Files.isDirectory(root)) {
			return Stream.of(root);
		}

		try (Stream<Path> tree = Files.walk(root)) {
			return tree.filter(path -> path.toString().endsWith(".java")).toList().stream();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** Code only. Javadoc may discuss events and parentage at length; the design does. */
	private static List<String> codeLines(Path source) {
		List<String> code = new ArrayList<>();

		for (String line : read(source).lines().toList()) {
			String stripped = line.strip();

			if (!stripped.startsWith("*") && !stripped.startsWith("//") && !stripped.startsWith("/*")) {
				code.add(stripped);
			}
		}

		return code;
	}

	private static String read(Path source) {
		try {
			return Files.readString(source);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
