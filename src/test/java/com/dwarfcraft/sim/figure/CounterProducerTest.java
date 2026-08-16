package com.dwarfcraft.sim.figure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * F1's done-criterion, second half, as a build failure: <b>no counter exists without a producer</b>
 * (§S8.1).
 *
 * <p>A counter is a denormalized tally, so a declared counter nobody increments is not an empty
 * table waiting to be filled — it is a permanent zero rendered beside real numbers, which reads to
 * a player as a thing every figure in the world failed to do. The registry is data and the writers
 * are Java, and nothing at runtime can notice the two drifting apart: the tally that never appears
 * looks exactly like a world where nobody happened to do it.
 *
 * <p>So this reads both halves off disk and requires them equal, in both directions. A counter file
 * added ahead of the system that would write it fails here, and so does a stage that starts tallying
 * under a name no pack declares.
 *
 * <p>Reading source text is crude, and that is the point — the same discipline
 * {@code MintCallSiteTest} keeps. It sees the call site the way a person reading the diff would, and
 * cannot be satisfied by an indirection.
 */
class CounterProducerTest {
	private static final Path MAIN = Path.of("src/main/java");
	private static final Path DECLARED =
			Path.of("src/main/resources/data/dwarfcraft/dwarfcraft/counter");

	/**
	 * The two files that touch a tally without choosing one. {@link DeedCounts} is the tally type and
	 * {@link FigureDraft} applies whatever counter it was handed; neither names a counter, and a
	 * scan that read them would find a parameter called {@code deed} and learn nothing.
	 */
	private static final Set<String> NOT_WRITERS = Set.of("DeedCounts.java", "FigureDraft.java");

	/** {@code static final Identifier NAME = ...} — how a counter gets a name a call site can use. */
	private static final Pattern CONSTANT = Pattern.compile(
			"static\\s+final\\s+Identifier\\s+(\\w+)\\s*=\\s*(?:DwarfCraft\\.id\\(\"([^\"]+)\"\\)"
					+ "|Identifier\\.fromNamespaceAndPath\\(\"([^\"]+)\",\\s*\"([^\"]+)\"\\))");

	/** The ways a tally goes up: the ledger's recorder, and the two constructors of a count. */
	private static final Pattern WRITE = Pattern.compile(
			"\\.recordDeed\\([^,()]*,\\s*([\\w.]+)\\s*\\)"
					+ "|DeedCounts\\.of\\(\\s*([\\w.]+)\\s*,"
					+ "|\\.plus\\(\\s*([\\w.]+)\\s*,");

	/** Every call the scan above must have understood. A missed one would pass by being invisible. */
	private static final Pattern WRITE_CALL =
			Pattern.compile("\\.recordDeed\\(|DeedCounts\\.of\\(|\\.plus\\(");

	/** What makes a file worth scanning at all. {@code plus} means nothing outside these. */
	private static final Pattern TALLY_AWARE = Pattern.compile("recordDeed|DeedCounts");

	@Test
	void everyDeclaredCounterIsWrittenBySomethingAndEveryWriteIsDeclared() {
		Set<Identifier> declared = declaredCounters();
		Set<Identifier> written = writtenCounters();

		assertTrue(!declared.isEmpty(), "no counter files found under " + DECLARED.toAbsolutePath()
				+ "; the scan is looking in the wrong place and would pass whatever was declared");

		assertEquals(declared, written,
				"the counter registry and its writers disagree (§S8.1). Declared and unwritten is a "
						+ "tally that renders as a permanent zero; written and undeclared is a world "
						+ "counting under a name no pack knows");
	}

	/**
	 * And every write is one this scan could read. A counter passed as an inline
	 * {@code DwarfCraft.id("...")} would be a producer the check above never sees, so the strict form
	 * — a named constant — is required rather than preferred.
	 */
	@Test
	void everyWriteNamesItsCounterByAConstant() {
		forEachWriter((file, source) -> {
			long calls = WRITE_CALL.matcher(source).results().count();
			long understood = WRITE.matcher(source).results().count();

			assertEquals(calls, understood, file + " increments a tally in a form this scan cannot "
					+ "read; name the counter by a constant (see " + Deeds.class.getSimpleName()
					+ ") so that the registry check can see the call site");
		});
	}

	/** The registry: one file per counter, and the filename is the id. */
	private static Set<Identifier> declaredCounters() {
		Set<Identifier> declared = new TreeSet<>();

		try (Stream<Path> files = Files.list(DECLARED)) {
			files.filter(path -> path.toString().endsWith(".json")).forEach(path -> {
				String name = path.getFileName().toString();
				declared.add(Identifier.fromNamespaceAndPath("dwarfcraft",
						name.substring(0, name.length() - ".json".length())));
			});
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot list " + DECLARED.toAbsolutePath(), failure);
		}

		return declared;
	}

	/** The producers: every counter some shipped system actually increments. */
	private static Set<Identifier> writtenCounters() {
		Map<String, Identifier> named = constants();
		Set<Identifier> written = new TreeSet<>();

		forEachWriter((file, source) -> {
			Matcher writes = WRITE.matcher(source);

			while (writes.find()) {
				String reference = firstGroup(writes);
				String constant = reference.substring(reference.lastIndexOf('.') + 1);
				Identifier counter = named.get(constant);

				assertTrue(counter != null, file + " tallies under '" + reference
						+ "', which is not a constant this scan can resolve to an id");
				written.add(counter);
			}
		});

		return written;
	}

	/** Every {@code Identifier} constant in the mod, by simple name. The call sites use these. */
	private static Map<String, Identifier> constants() {
		Map<String, Identifier> named = new HashMap<>();

		forEachSource((file, source) -> {
			Matcher declarations = CONSTANT.matcher(source);

			while (declarations.find()) {
				String path = declarations.group(2);
				Identifier id = path != null
						? Identifier.fromNamespaceAndPath("dwarfcraft", path)
						: Identifier.fromNamespaceAndPath(declarations.group(3), declarations.group(4));

				named.put(declarations.group(1), id);
			}
		});

		return named;
	}

	private static void forEachWriter(SourceCheck check) {
		forEachSource((file, source) -> {
			if (!NOT_WRITERS.contains(file) && TALLY_AWARE.matcher(source).find()) {
				check.accept(file, source);
			}
		});
	}

	private static void forEachSource(SourceCheck check) {
		try (Stream<Path> sources = Files.walk(MAIN)) {
			sources.filter(path -> path.toString().endsWith(".java"))
					.forEach(path -> check.accept(path.getFileName().toString(), read(path)));
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + MAIN.toAbsolutePath(), failure);
		}
	}

	/** The one group of an alternation that matched. */
	private static String firstGroup(Matcher matcher) {
		for (int group = 1; group <= matcher.groupCount(); group++) {
			if (matcher.group(group) != null) {
				return matcher.group(group);
			}
		}

		throw new AssertionError("matched " + matcher.group() + " with no capture");
	}

	private static String read(Path path) {
		try {
			return Files.readString(path);
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + path.toAbsolutePath(), failure);
		}
	}

	private interface SourceCheck {
		void accept(String file, String source);
	}
}
