package com.dwarfcraft.sim.harness;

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
 * Which shipped source files match a pattern, looking at the code only.
 *
 * <p>The structural tests that assert an absence — no lifespan, no age field, no second reader of a
 * derived death year — all need the same crude thing: a grep over {@code src/main/java} that a
 * rename cannot quietly satisfy. This is that grep, in one place, so the guards agree about what
 * counts as code.
 *
 * <p><b>Comments and string literals are stripped first</b>, so that documenting why there is no
 * lifespan does not read as one. The scan is about what the build does, and prose explaining a
 * rejected design is the opposite of reintroducing it — a guard that fired on its own rationale
 * would train everyone to stop writing the rationale down.
 */
public final class SourceScan {
	private static final Path MAIN = Path.of("src/main/java");

	private SourceScan() {
	}

	/** The file names under {@code src/main/java} whose code matches {@code pattern}. */
	public static Set<String> filesMatching(Pattern pattern) {
		Set<String> matched = new TreeSet<>();

		for (Path source : sources()) {
			if (pattern.matcher(code(read(source))).find()) {
				matched.add(source.getFileName().toString());
			}
		}

		return matched;
	}

	/** {@code source} with block comments, line comments and string literals removed. */
	public static String code(String source) {
		return source
				.replaceAll("(?s)/\\*.*?\\*/", " ")
				.replaceAll("(?m)//.*$", " ")
				.replaceAll("\"(\\\\.|[^\"\\\\])*\"", "\"\"");
	}

	private static List<Path> sources() {
		try (Stream<Path> files = Files.walk(MAIN)) {
			return files.filter(path -> path.toString().endsWith(".java")).toList();
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot walk " + MAIN.toAbsolutePath(), failure);
		}
	}

	private static String read(Path path) {
		try {
			return Files.readString(path);
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + path.toAbsolutePath(), failure);
		}
	}
}
