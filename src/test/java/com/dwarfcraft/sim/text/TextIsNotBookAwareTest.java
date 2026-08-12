package com.dwarfcraft.sim.text;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * §2.2 says the set loader is generic and reusable by any system needing authored phrasing, not a
 * book feature. A1 kept it that way by discipline. Books, sentence banks, rumours and legends all
 * have a reason to reach in here, and the first one to bring a work type across with it costs
 * nothing at the time and takes the property away for good.
 *
 * <p>So the property is a build failure instead. Everything under {@code sim.text} may name the mod
 * entrypoint and Minecraft, and nothing else in the mod — which also rules out the subtler version,
 * a token vocabulary in here that knows what a content form is.
 *
 * <p>Reading source text is crude on purpose, the way {@code MintCallSiteTest} is: it sees the
 * dependency the way a person reading the diff would, and an indirection does not satisfy it.
 */
class TextIsNotBookAwareTest {
	private static final Path MAIN = Path.of("src/main/java");
	private static final Path TEXT = MAIN.resolve("com/dwarfcraft/sim/text");
	private static final Path WORK = MAIN.resolve("com/dwarfcraft/sim/work");

	/**
	 * The whole of what {@code sim.text} is allowed to depend on inside the mod. {@code DwarfCraft}
	 * is the namespace and the logger; adding to this list is a decision, not a refactor.
	 */
	private static final Set<String> ALLOWED_IMPORTS = Set.of("com.dwarfcraft.DwarfCraft");

	@Test
	void nothingInTextImportsAnotherPartOfTheMod() {
		List<String> offenders = new ArrayList<>();

		for (Path source : sources(TEXT)) {
			for (String line : read(source).lines().toList()) {
				String imported = importedType(line);

				if (imported != null && imported.startsWith("com.dwarfcraft.")
						&& !ALLOWED_IMPORTS.contains(imported)) {
					offenders.add(source.getFileName() + " -> " + imported);
				}
			}
		}

		assertEquals(List.of(), offenders,
				"sim.text reached into the rest of the mod; it is authored phrasing, not a book "
						+ "feature (§2.2)");
	}

	/** And the fully-qualified spelling of a work type, which no import would show. */
	@Test
	void nothingInTextNamesAWorkOrContentType() {
		Set<String> forbidden = new TreeSet<>(names(WORK));
		// Types the book layer has yet to grow. Naming them here means this test fails on the commit
		// that introduces one in the wrong package rather than after it has spread.
		forbidden.addAll(List.of("ContentForm", "ContentType", "Book", "BookForm"));

		List<String> offenders = new ArrayList<>();

		for (Path source : sources(TEXT)) {
			String code = withoutComments(read(source));

			for (String type : forbidden) {
				if (code.matches("(?s).*\\b" + type + "\\b.*")) {
					offenders.add(source.getFileName() + " -> " + type);
				}
			}
		}

		assertEquals(List.of(), offenders, "a book or content type leaked into sim.text (§2.2)");
	}

	/** The scan is worthless if it is looking in the wrong place. */
	@Test
	void theScanSeesTheFilesItClaimsTo() {
		assertTrue(sources(TEXT).size() >= 6, "sim.text sources not found: " + sources(TEXT));
		assertTrue(names(WORK).contains("WrittenContent"), "work types not found: " + names(WORK));
		assertEquals("  int x;  ", withoutComments("/* WrittenContent */ int x; // WrittenContent"),
				"the comment stripper leaves comment text behind, so the scan would fire on prose");
	}

	/**
	 * Comments are stripped because the javadoc in this package talks about books on purpose — it
	 * says what the loader is deliberately not. A scan over raw text would forbid the explanation
	 * along with the dependency.
	 */
	private static String withoutComments(String source) {
		return source.replaceAll("(?s)/\\*.*?\\*/", " ").replaceAll("//[^\n]*", " ");
	}

	/** The imported type on an {@code import} line, or null if this is not one. */
	private static String importedType(String line) {
		String trimmed = line.strip();

		if (!trimmed.startsWith("import ") || !trimmed.endsWith(";")) {
			return null;
		}

		return trimmed.substring("import ".length(), trimmed.length() - 1).replace("static ", "").strip();
	}

	private static List<Path> sources(Path directory) {
		try (Stream<Path> files = Files.list(directory)) {
			return files.filter(path -> path.toString().endsWith(".java")).sorted().toList();
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot list " + directory.toAbsolutePath(), failure);
		}
	}

	/** The simple type names in {@code directory}. */
	private static Set<String> names(Path directory) {
		Set<String> found = new TreeSet<>();

		for (Path source : sources(directory)) {
			String file = source.getFileName().toString();
			found.add(file.substring(0, file.length() - ".java".length()));
		}

		return found;
	}

	private static String read(Path path) {
		try {
			return Files.readString(path);
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + path.toAbsolutePath(), failure);
		}
	}
}
