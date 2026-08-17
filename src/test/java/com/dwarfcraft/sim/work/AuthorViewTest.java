package com.dwarfcraft.sim.work;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.figure.DeedCounts;
import com.dwarfcraft.sim.figure.Figure;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.figure.Tombstone;
import com.dwarfcraft.sim.figure.TombstoneLedgerData;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.harness.ForbiddenRegionStorage;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.name.NameRenderer;
import com.dwarfcraft.sim.profession.ProfessionMint;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * The author resolution ladder (§2.1): expanded figure, then tombstone stub, then unknown.
 *
 * <p>{@code BookProjectionTest} exercises the same three rungs through the field a player reads.
 * This is about the ladder itself — that the fall-through is written once, that the bottom rung is
 * reachable rather than theoretical, and that a byline costs no region load.
 */
class AuthorViewTest {
	private static final long SEED = 0x1234_5678_9ABC_DEF0L;
	private static final RegionId REGION = RegionId.of(SEED, -3, 42);
	private static final SiteId ORIGIN = SiteId.of(REGION, 0);

	/** Concept paths, so a failure names what went in rather than what the lexicon says. */
	private static final NameRenderer NAMES = rendered -> rendered.parts().stream()
			.map(part -> part.concept().getPath())
			.reduce((a, b) -> a + " " + b)
			.orElseThrow();

	private final FigureLedgerData figureData = new FigureLedgerData();
	private final TombstoneLedgerData tombstones = new TombstoneLedgerData();

	/** The minting ledger: it is allowed to debit a site, because that is what minting does. */
	private final FigureLedger figures = new FigureLedger(figureData, tombstones, (site, race) -> {
	});

	/**
	 * The reading ledger: the same two files behind a storage that fails the test on contact. Every
	 * assertion below resolves through this one, so "a byline never loads a region" (§S6.2) is a
	 * build failure rather than a claim in a comment.
	 */
	private final FigureLedger reader =
			new FigureLedger(figureData, tombstones, ForbiddenRegionStorage.INSTANCE);

	/**
	 * <b>The done criterion.</b> A work whose author's full record is gone still renders a byline
	 * with a name in it, and one whose author was never recorded at all still renders.
	 *
	 * <p>Stripping is the shape eviction leaves behind: the region that expanded this figure is gone
	 * and nothing can answer their profession or their deeds any more, but the work outlives all of
	 * it and the stub is what the byline is made of.
	 */
	@Test
	void theLadderFallsThroughToAStubAndThenToNobody() {
		Figure alive = mint(1, "stonebeard");
		Figure doomed = mint(2, "ironhand");

		assertEquals("stonebeard", byline(alive.id()));

		// Stripped while still alive: stripping is not death (§S8.3), and a live author whose region
		// has gone is the case a byline meets most often. No death place, because there was no death.
		Tombstone stub = figures.strip(doomed.id(), Optional.empty())
				.orElseThrow(() -> new AssertionError("nothing was stripped"));

		assertTrue(reader.resolve(doomed.id()).orElseThrow().isStripped(),
				"the full record survived stripping, so the middle rung is not what answered");
		assertEquals("ironhand, of whom nothing else is remembered", byline(stub.id()));

		// Bottom rung, both ways in: an id nothing ever recorded, and no author at all.
		assertEquals("an unknown hand", byline(FigureId.of(REGION, 404)));
		assertEquals("an unknown hand",
				AuthorView.resolve(reader, Optional.empty()).byline(NAMES).getString());
	}

	/** The rung is derived from what resolved, never asserted by the caller. */
	@Test
	void whatResolvedDecidesTheRungRatherThanTheCaller() {
		Figure figure = mint(1, "stonebeard");
		Tombstone stub = Tombstone.of(figure, Optional.empty());

		assertTrue(AuthorView.of(figure).isRemembered());
		assertFalse(AuthorView.of(stub).isRemembered());
		assertEquals(AuthorView.of(figure).name(), AuthorView.of(stub).name(),
				"stripping changed the name the byline is built from");

		assertFalse(AuthorView.UNKNOWN.isRemembered());
		assertTrue(AuthorView.UNKNOWN.name().isEmpty());

		// The middle rung is a name with nothing behind it. A remembered nobody is not a rung.
		assertThrows(IllegalArgumentException.class,
				() -> new AuthorView(Optional.empty(), true));
	}

	/**
	 * A dedicated server's {@code Language} loads vanilla's {@code en_us.json} and nothing else, so
	 * a bare key would project the literal string {@code dwarfcraft.book.author.unknown} onto every
	 * anonymous book in a headless world. Each clause carries its own English.
	 */
	@Test
	void everyClauseReadsAsEnglishWithNoLanguageFileLoaded() {
		for (String byline : List.of(byline(mint(1, "stonebeard").id()),
				byline(FigureId.of(REGION, 404)))) {
			assertFalse(byline.contains("dwarfcraft."),
					() -> "a translation key reached the cover: " + byline);
			assertFalse(byline.isBlank());
		}
	}

	/**
	 * <b>The other half of the done criterion: no caller assumes an expanded figure.</b>
	 *
	 * <p>{@link com.dwarfcraft.sim.figure.FigureView} makes the minimal shape the one callers are
	 * written against, but nothing stops a caller from narrowing back to {@link Figure} with a cast
	 * — and a cast is exactly how the dangling-reference bug returns: it works for every author the
	 * world still expands and throws on the first one it has stripped, which is a save old enough
	 * that nobody is testing it any more.
	 *
	 * <p>An exhaustive {@code switch} over the sealed interface is deliberately allowed and is the
	 * sanctioned form, because it cannot silently miss a shape — adding a third one stops compiling
	 * at every branch. What is banned is the form that fails at runtime instead: {@code instanceof},
	 * the cast, and {@code Figure.class} reflection.
	 *
	 * <p>Reading source text is crude on purpose, the way {@code ReadOnlyCommandTest} is: it sees the
	 * narrowing the way a person reading the diff would, and an indirection added to satisfy it is
	 * visible as exactly that.
	 */
	@Test
	void noCallerNarrowsAViewBackToAnExpandedFigure() {
		Map<String, Pattern> narrowings = Map.of(
				"instanceof-checks its way to a full record",
				Pattern.compile("instanceof\\s+Figure\\b"),
				"casts a view to a full record",
				Pattern.compile("\\(\\s*Figure\\s*\\)\\s*\\w"),
				"reflects its way to a full record",
				Pattern.compile("Figure\\.class"));

		Set<String> offences = new TreeSet<>();

		for (Path source : callers()) {
			String text = read(source);

			for (Map.Entry<String, Pattern> narrowing : narrowings.entrySet()) {
				Matcher matcher = narrowing.getValue().matcher(text);

				if (matcher.find()) {
					offences.add(source.getFileName() + " " + narrowing.getKey() + ": "
							+ matcher.group().strip());
				}
			}
		}

		assertTrue(offences.isEmpty(), () -> "a caller assumes an expanded figure, which is the "
				+ "§S2.3 bug — resolve through FigureView, or switch exhaustively over it:\n  "
				+ String.join("\n  ", offences));
	}

	/**
	 * Every main source outside {@code sim.figure} itself, which owns both shapes and is where the
	 * narrowing is the implementation rather than an assumption, and outside the two mint packages,
	 * which hand back a figure they have just built rather than one they resolved.
	 */
	private static List<Path> callers() {
		Path main = Path.of("src/main/java/com/dwarfcraft");
		List<String> owners = List.of("sim/figure", "sim/profession", "sim/quota");

		try (Stream<Path> tree = Files.walk(main)) {
			return tree.filter(path -> path.toString().endsWith(".java"))
					.filter(path -> {
						String relative = main.relativize(path).toString().replace('\\', '/');
						return owners.stream().noneMatch(relative::startsWith);
					})
					.toList();
		} catch (IOException notReadable) {
			throw new UncheckedIOException("the source tree this test reads is not where it was",
					notReadable);
		}
	}

	private static String read(Path source) {
		try {
			return Files.readString(source);
		} catch (IOException notReadable) {
			throw new UncheckedIOException("cannot read " + source, notReadable);
		}
	}

	private String byline(FigureId author) {
		return AuthorView.resolve(reader, Optional.of(author)).byline(NAMES).getString();
	}

	private Figure mint(int ordinal, String concept) {
		return new ProfessionMint(figures).professionTaken(ORIGIN,
				new FigureDraft(FigureId.of(REGION, ordinal), name(concept), id("dwarf"), 1102,
						OptionalInt.empty(), Optional.empty(),
						Identifier.withDefaultNamespace("librarian"), Optional.of(ORIGIN),
						Optional.empty(), DeedCounts.EMPTY, Genome.EMPTY));
	}

	private static Name name(String concept) {
		return new Name(id("dwarvish"), id("person"), List.of(new Name.Part(id(concept), id("noun"))));
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
