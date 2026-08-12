package com.dwarfcraft.sim.narrate;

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
 * F1's done criterion, as a build failure.
 *
 * <p>§2.3 says the sentence renderer is machinery rather than part of books: rumours, dialogue and
 * legends want it as much as a page does, and books are the first consumer rather than the owner.
 * The way that property is lost is not a redesign — it is one convenient import of a work type
 * during the week books are being built, which costs nothing at the time and takes the property
 * away for good. {@code TextIsNotBookAwareTest} guards {@code sim.text} the same way and for the
 * same reason.
 *
 * <p>Reading source text is crude on purpose: it sees the dependency the way a person reading the
 * diff would, and an indirection does not satisfy it.
 */
class NarratorIsNotABookFeatureTest {
	private static final Path NARRATE = Path.of("src/main/java/com/dwarfcraft/sim/narrate");

	/** The book layer. Nothing here may name any of it, by import or by qualified name. */
	private static final String BOOKS = "com.dwarfcraft.sim.work";

	@Test
	void nothingInNarrateNamesTheBookLayer() {
		List<String> offenders = new ArrayList<>();

		for (Path source : sources()) {
			String text = read(source);

			for (String line : text.lines().toList()) {
				String code = line.strip();

				// Javadoc may discuss books — the design does, at length. Code may not touch them.
				if (code.startsWith("*") || code.startsWith("//")) {
					continue;
				}

				if (code.contains(BOOKS)) {
					offenders.add(source.getFileName() + " -> " + code);
				}
			}
		}

		assertEquals(List.of(), offenders,
				"sim.narrate reached into the book layer; an event-to-sentence renderer is wanted by "
						+ "rumours, dialogue and legends too, and books are one consumer of it (§2.3)");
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
