package com.dwarfcraft.sim.title;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.figure.Tombstone;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.lexicon.Lexicon;
import com.dwarfcraft.sim.lexicon.PaletteSet;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;
import com.dwarfcraft.sim.name.LexiconWordTables;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.name.NameRenderer;
import com.dwarfcraft.sim.text.ShippedTextSets;
import com.dwarfcraft.sim.text.TextSet;
import com.dwarfcraft.sim.text.TextSets;
import com.dwarfcraft.sim.text.WordTables;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * A3's done-criterion: the title generator never branches on what kind of thing it is naming
 * (§2.2).
 *
 * <p>Asserted twice, because the two failures look nothing alike. The first case is behavioural —
 * one generator, written once, titles a person, a place and a battle with no knowledge of which it
 * has. The second is a source scan, because the property is lost by addition rather than by
 * breakage: nothing fails when somebody adds {@code instanceof FigureSubject} to the shared path to
 * get at a name they know is in there, and by then every later system has copied it.
 */
class TitleGeneratorDoesNotBranchTest {
	private static final Path TITLE = Path.of("src/main/java/com/dwarfcraft/sim/title");

	/**
	 * The files every title passes through regardless of subject. These are what must not know that
	 * figures, sites or events exist; the three subject classes are where knowing is the job.
	 */
	private static final Set<String> SHARED_PATH = Set.of("Binding.java", "TitleSubject.java",
			"NounTables.java", "TitleGenerator.java", "TitleRenderer.java", "TitleTuple.java");

	/** Nameable types, and the ones the book layer has yet to grow (§2.2 names all four). */
	private static final List<String> NAMEABLE =
			List.of("Figure", "Site", "Event", "Artifact", "Faction");

	private static final Lexicon LEXICON = ShippedLexicon.load();
	private static final WordTables WORDS = new LexiconWordTables(LEXICON, PaletteSet.UNRESTRICTED);

	private static final Identifier ART = id("dwarfcraft:book_art");

	private static final NameRenderer NAMES = name -> name.parts().stream()
			.map(part -> part.concept().getPath())
			.collect(Collectors.joining(" "));

	/**
	 * <b>The criterion itself.</b> One production generator — {@link TitleGenerator} — titles a
	 * person, a place and a battle. It takes a {@link TitleSubject} and there is nothing in it, or
	 * in the renderer downstream of it, that could be told which kind it was handed.
	 */
	@Test
	void oneGeneratorTitlesEveryKindOfSubject() {
		ShippedTextSets.withShipped(sets -> {
			RandomSource random = RandomSource.create(2024L);

			for (TitleSubject subject : subjects(sets)) {
				for (int i = 0; i < 100; i++) {
					String title = title(subject, ART, sets, random);

					assertFalse(title.isBlank(), "blank title from " + subject);
					assertFalse(title.contains("["),
							"unfilled slot titling " + subject + ": " + title);
				}
			}
		});
	}

	/**
	 * The subject occupies exactly one slot and nothing is concatenated around it (§2.2). On the
	 * bare {@code [NAME]} line the title <em>is</em> the subject, word for word — for a person, for
	 * a place and for the fallback alike, which is what says the generator adds no phrasing of its
	 * own to any of them.
	 *
	 * <p>Word for word rather than character for character because the renderer cases what it
	 * produces (§2.2) and the subject arrives as the lexicon spells it. That casing is asserted
	 * where it lives, in {@code TitlePipelineTest}.
	 */
	@Test
	void theGeneratorConcatenatesNothingAroundTheSubject() {
		ShippedTextSets.withShipped(sets -> {
			assertTrue(sets.get(ART).orElseThrow().lines().contains("[NAME]"),
					"the shipped set no longer has a bare [NAME] line");

			for (TitleSubject subject : subjects(sets)) {
				Binding binding = subject.titleSubject(ART, RandomSource.create(31L));
				String title = render(
						new TitleTuple(ART, TextSet.keyOf("[NAME]"), binding, 31L), sets);

				if (binding.equals(Binding.FALLBACK)) {
					// The one subject that is not its own text: a token the next pass turns into a
					// random noun. That it goes through the same call is the trick (§2.2).
					assertTrue(shippedNouns().contains(title.toLowerCase(Locale.ROOT)),
							"the fallback produced something other than a noun: " + title);
				} else {
					assertTrue(binding.subject(NAMES, sets).equalsIgnoreCase(title),
							"the title is not just its subject: " + title);
				}
			}
		});
	}

	@Test
	void theSharedPathNamesNoNameableType() {
		List<String> offenders = new ArrayList<>();

		for (Path source : sources()) {
			if (!SHARED_PATH.contains(source.getFileName().toString())) {
				continue;
			}

			String code = withoutComments(read(source));

			for (String type : NAMEABLE) {
				if (code.matches("(?s).*\\b" + type + "\\w*\\b.*")) {
					offenders.add(source.getFileName() + " -> " + type);
				}
			}
		}

		assertEquals(List.of(), offenders,
				"the shared title path learned what kind of thing it is naming (§2.2)");
	}

	/** One implementation per nameable type, and each one names only its own (§2.2). */
	@Test
	void eachSubjectKnowsOnlyItsOwnType() {
		List<String> offenders = new ArrayList<>();

		for (Path source : sources()) {
			String file = source.getFileName().toString();

			if (SHARED_PATH.contains(file)) {
				continue;
			}

			String code = withoutComments(read(source));
			String own = file.substring(0, file.length() - "Subject.java".length());

			for (String type : NAMEABLE) {
				if (!type.equals(own) && code.matches("(?s).*\\b" + type + "\\w*\\b.*")) {
					offenders.add(file + " -> " + type);
				}
			}
		}

		assertEquals(List.of(), offenders, "a subject implementation knows about another type");
	}

	/** The scans are worthless if they are looking in the wrong place. */
	@Test
	void theScanSeesTheFilesItClaimsTo() {
		Set<String> files = sources().stream()
				.map(source -> source.getFileName().toString())
				.collect(Collectors.toSet());

		assertTrue(files.containsAll(SHARED_PATH), "shared path not found: " + files);
		assertEquals(List.of(), files.stream()
				.filter(file -> !SHARED_PATH.contains(file) && !file.endsWith("Subject.java"))
				.sorted().toList(),
				"a file in the title package is neither declared shared nor a subject, so the scans "
						+ "above split it wrong and one of them never looked at it");
		assertTrue(files.containsAll(
				List.of("FigureSubject.java", "SiteSubject.java", "EventSubject.java")),
				"the three subjects A3 asks for are not all here: " + files);
		assertEquals("  int x;  ", withoutComments("/* FigureSubject */ int x; // Site"),
				"the comment stripper leaves comment text behind, so the scan would fire on prose");
	}

	/**
	 * The real pipeline, end to end: {@link TitleGenerator} for the tuple and {@link TitleRenderer}
	 * for the text. It ran against a generator written in this file until A5 built the production
	 * one — a green test guarding a path production never walks, which is worth less than no test.
	 */
	private static String title(TitleSubject subject, Identifier form, TextSets sets,
			RandomSource random) {
		return render(TitleGenerator.title(form, subject, sets, random).orElseThrow(), sets);
	}

	private static String render(TitleTuple title, TextSets sets) {
		return new TitleRenderer(NAMES, WORDS, sets).render(title);
	}

	/** One of each kind, including an event that delegates into the other two. */
	private static List<TitleSubject> subjects(TextSets sets) {
		TitleSubject figure = new FigureSubject(new Tombstone(
				FigureId.of(new RegionId(UUID.nameUUIDFromBytes("a3".getBytes())), 1),
				name("iron", "oath"), 100, OptionalInt.empty(), Optional.empty()));
		TitleSubject named = SiteSubject.of(id("dwarfcraft:fortress"),
				Optional.of(name("crag", "spire")), sets);
		TitleSubject unnamed = SiteSubject.of(id("dwarfcraft:tomb"), Optional.empty(), sets);

		return List.of(figure, named, unnamed,
				EventSubject.of(id("dwarfcraft:battle"), List.of(figure, named), sets),
				// No noun and no participants: the self-referential fallback, through the same call.
				EventSubject.of(id("dwarfcraft:no_such_type"), List.of(), sets));
	}

	/** Every word the language tables can hand a {@code [NOUN]} slot. */
	private static Set<String> shippedNouns() {
		Set<String> words = new java.util.TreeSet<>();

		for (Identifier concept : LEXICON.concepts()) {
			LEXICON.get(concept)
					.flatMap(entry -> entry.form(LexiconWordTables.NOUN))
					.ifPresent(words::add);
		}

		return words;
	}

	private static Name name(String... concepts) {
		return new Name(id("dwarfcraft:dwarvish"), id("dwarfcraft:person"),
				java.util.Arrays.stream(concepts)
						.map(concept -> new Name.Part(id("dwarfcraft:" + concept),
								id("dwarfcraft:noun")))
						.toList());
	}

	private static String withoutComments(String source) {
		return source.replaceAll("(?s)/\\*.*?\\*/", " ").replaceAll("//[^\n]*", " ");
	}

	private static List<Path> sources() {
		try (Stream<Path> files = Files.list(TITLE)) {
			return files.filter(path -> path.toString().endsWith(".java")).sorted().toList();
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot list " + TITLE.toAbsolutePath(), failure);
		}
	}

	private static String read(Path path) {
		try {
			return Files.readString(path);
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + path.toAbsolutePath(), failure);
		}
	}

	private static Identifier id(String id) {
		return Identifier.parse(id);
	}
}
