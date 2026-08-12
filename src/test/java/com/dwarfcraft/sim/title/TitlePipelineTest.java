package com.dwarfcraft.sim.title;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.harness.TestPacks;
import com.dwarfcraft.sim.lexicon.Lexicon;
import com.dwarfcraft.sim.lexicon.PaletteSet;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;
import com.dwarfcraft.sim.name.LexiconWordTables;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.name.NameRenderer;
import com.dwarfcraft.sim.text.ShippedTextSets;
import com.dwarfcraft.sim.text.StandardTokens;
import com.dwarfcraft.sim.text.TextSet;
import com.dwarfcraft.sim.text.TextSets;
import com.dwarfcraft.sim.text.TokenSubstituter;
import com.dwarfcraft.sim.text.WordTables;

import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.lang.reflect.WildcardType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * A5: the pipeline end to end — form to set, set to line, line and bindings to a tuple, tuple to
 * text at display.
 *
 * <p>Two of these guard a decision rather than a behaviour. Storing the rendered string passes every
 * functional case here and fails {@link #noSlotOfATitleTupleCanHoldText} and
 * {@link #rewritingASetRetitlesAStoredTitle}, which is the pair that says a title is choices rather
 * than English.
 */
class TitlePipelineTest {
	private static final Identifier ART = id("dwarfcraft:book_art");
	private static final Identifier FORTRESS_NOUNS = id("dwarfcraft:site_noun/fortress");

	/** No pack ships a set for this, which is how §2.2 spells "this form is not titled". */
	private static final Identifier UNTITLED_FORM = id("dwarfcraft:no_such_form");

	/** The bare subject line, and a line whose every other word is drawn or authored. */
	private static final String SUBJECT_LINE = "[NAME]";
	private static final String AGE_LINE = "[NAME], [ANY_AGE] and [ADJ]";

	/** The line of the fortress table this fixture titles about, by what it says. */
	private static final Binding FORTRESS =
			new Binding.OfNoun(FORTRESS_NOUNS, TextSet.keyOf("the Fortress"));

	private static final Lexicon LEXICON = ShippedLexicon.load();
	private static final WordTables WORDS = new LexiconWordTables(LEXICON, PaletteSet.UNRESTRICTED);

	/** Concept paths, so a failure names what went in rather than what the lexicon says. */
	private static final NameRenderer NAMES = name -> name.parts().stream()
			.map(part -> part.concept().getPath())
			.collect(Collectors.joining(" "));

	@Test
	void aFormMatchingNoSetProducesNoTitle() {
		ShippedTextSets.withShipped(sets -> assertEquals(Optional.empty(),
				TitleGenerator.title(UNTITLED_FORM, fortress(sets), sets, RandomSource.create(7L)),
				"a form with no set was given a title anyway; not every written thing is titled"));
	}

	@Test
	void aTitleNamesTheSetAndALineOfIt() {
		ShippedTextSets.withShipped(sets -> {
			RandomSource random = RandomSource.create(11L);
			TextSet lines = sets.get(ART).orElseThrow();

			for (int i = 0; i < 200; i++) {
				TitleTuple title = TitleGenerator.title(ART, fortress(sets), sets, random)
						.orElseThrow();

				assertEquals(ART, title.set());
				assertTrue(lines.byKey(title.lineKey()).isPresent(),
						"key " + title.lineKey() + " is not a line of " + ART);
			}
		});
	}

	/**
	 * <b>A line is referred to by what it says, not by where it sits.</b> Inserting one line at the
	 * top of a shipped set is an editorial change; storing the position would make it a save-rewrite
	 * that retitles every book below it, reports nothing and is invisible until somebody rereads a
	 * book they had read before. The insert is at the top so that a positional key could not
	 * accidentally survive it.
	 */
	@Test
	void insertingALineDoesNotRetitleTheBooksBelowIt(@TempDir Path pack) throws IOException {
		TitleTuple title = new TitleTuple(ART, TextSet.keyOf(AGE_LINE), FORTRESS, 42L);

		String before = render(List.of(TestPacks.SHIPPED), title);

		writeSet(pack, "book_art", "A Line Nobody Wrote Yet\n" + String.join("\n", shipped(ART)));
		String after = render(List.of(TestPacks.SHIPPED, pack), title);

		assertTrue(before.startsWith("The Fortress, "), "wrong line to begin with: " + before);
		assertEquals(before, after, "an inserted line retitled a book that was already written");
	}

	/**
	 * The other half of the same guarantee: an author who moves lines around has changed which line
	 * <em>future</em> titles draw, and nothing about the ones already written. Reversal rather than a
	 * swap, so no line keeps its position and a positional key could not survive by luck.
	 */
	@Test
	void reorderingASetDoesNotRetitleTheBooksThatDrewFromIt(@TempDir Path pack) throws IOException {
		TitleTuple title = new TitleTuple(ART, TextSet.keyOf(AGE_LINE), FORTRESS, 42L);

		String before = render(List.of(TestPacks.SHIPPED), title);

		writeSet(pack, "book_art", String.join("\n", reversed(shipped(ART))));
		String after = render(List.of(TestPacks.SHIPPED, pack), title);

		assertTrue(before.startsWith("The Fortress, "), "wrong line to begin with: " + before);
		assertEquals(before, after, "a reordered set retitled a book that was already written");
	}

	/**
	 * <b>Noun tables are authored sets too.</b> A binding into one is a key for exactly the reason a
	 * title line is: a pack that adds a fortress noun would otherwise re-point every fortress in
	 * every save at the next word down the file, silently. Inserted at the top <em>and</em> reversed,
	 * because either edit alone is one a positional key might survive.
	 */
	@Test
	void editingANounTableDoesNotRenameWhatWasTitledAfterIt(@TempDir Path pack) throws IOException {
		TitleTuple title = new TitleTuple(ART, TextSet.keyOf(SUBJECT_LINE), FORTRESS, 8L);

		String before = render(List.of(TestPacks.SHIPPED), title);

		writeSet(pack, "site_noun/fortress", "the Noun Nobody Wrote Yet\n"
				+ String.join("\n", reversed(shipped(FORTRESS_NOUNS))));
		String after = render(List.of(TestPacks.SHIPPED, pack), title);

		assertEquals("The Fortress", before, "wrong noun to begin with: " + before);
		assertEquals(before, after, "editing a noun table renamed a subject already titled after");
	}

	/**
	 * The self-referential fallback, through the stored tuple (§2.2): what is kept is the token, and
	 * a random noun is what the display pass makes of it. Storing the noun would be one field
	 * shorter and would pick that noun once, in English, forever.
	 */
	@Test
	void theMissingSubjectIsStoredAsTheLiteralNounToken() {
		ShippedTextSets.withShipped(sets -> {
			TitleSubject nothing = EventSubject.of(id("dwarfcraft:no_such_type"), List.of(), sets);
			TitleTuple title = TitleGenerator.title(ART, nothing, sets, RandomSource.create(3L))
					.orElseThrow();

			assertEquals(Binding.FALLBACK, title.subject(),
					"a work with nothing to be titled after stored something other than the token");

			String text = renderer(sets).render(new TitleTuple(ART, keyOf(sets, SUBJECT_LINE),
					Binding.FALLBACK, 5L));

			assertFalse(text.contains("["), "the token survived to the page: " + text);
			assertTrue(shippedNouns().contains(text.toLowerCase(Locale.ROOT)),
					"the fallback produced something other than a noun: " + text);
		});
	}

	/**
	 * <b>Casing is the renderer's, not the substituter's.</b> The substituted line is what the
	 * lexicon and the author wrote — {@code the Fortress, Young and fiery} — and the same string
	 * cased is what a reader sees. Asserted as a pair, because a substituter that had quietly taken
	 * the job over would still produce a well-cased title.
	 */
	@Test
	void theRendererCasesTheLineAndTheSubstituterDoesNot() {
		ShippedTextSets.withShipped(sets -> {
			int key = keyOf(sets, AGE_LINE);
			TitleTuple title = new TitleTuple(ART, key, FORTRESS, 42L);

			String substituted = TokenSubstituter.substitute(AGE_LINE,
					new StandardTokens(title.subject().subject(NAMES, sets), WORDS, sets),
					RandomSource.create(title.seed()));
			String rendered = renderer(sets).render(title);

			assertTrue(substituted.startsWith("the Fortress, "),
					"the substituter cased its output: " + substituted);
			assertTrue(rendered.startsWith("The Fortress, "), "uncased title: " + rendered);
			assertNotEquals(substituted, rendered, "nothing cased the finished line");
			assertTrue(rendered.equalsIgnoreCase(substituted),
					"casing changed the words: " + substituted + " -> " + rendered);
			assertTrue(rendered.contains(" and "),
					"a minor word was capitalised mid-title: " + rendered);
			assertTrue(rendered.matches("The Fortress, [A-Z][^ ]* and [A-Z].*"),
					"a drawn word reached the page uncased: " + rendered);
		});
	}

	/** A book whose title changed every time it was looked at would not have a title. */
	@Test
	void aTitleReadsTheSameEveryTimeItIsRendered() {
		ShippedTextSets.withShipped(sets -> {
			RandomSource random = RandomSource.create(19L);
			TitleRenderer renderer = renderer(sets);

			for (int i = 0; i < 200; i++) {
				TitleTuple title = TitleGenerator.title(ART, fortress(sets), sets, random)
						.orElseThrow();

				assertEquals(renderer.render(title), renderer.render(title),
						"the same tuple rendered two different titles");
			}
		});
	}

	/** §2.2's promise to packs: rewrite the set, retitle every book, migrate nothing. */
	@Test
	void rewritingASetRetitlesAStoredTitle(@TempDir Path pack) throws IOException {
		TitleTuple title = new TitleTuple(ART, TextSet.keyOf(SUBJECT_LINE), FORTRESS, 8L);

		String before = render(List.of(TestPacks.SHIPPED), title);

		writeSet(pack, "book_art", "Concerning [NAME]\n");
		String after = render(List.of(TestPacks.SHIPPED, pack), title);

		assertEquals("The Fortress", before);
		assertEquals("Concerning the Fortress", after,
				"the stored title kept its old text; the string was baked in");
	}

	/**
	 * A pack may reword the line a stored title drew. <b>It re-rolls within the same set</b> rather
	 * than falling back to the bare subject: the set is the register — an art book does not phrase
	 * things like an instruction manual — and a title reduced to its subject has kept the one part
	 * that was never in doubt and lost the part the title system exists to produce. The re-roll is
	 * off the tuple's own seed, so it is one title, not a new one per reader.
	 */
	@Test
	void aTitleWhoseLineVanishedReRollsWithinItsSet(@TempDir Path pack) throws IOException {
		writeSet(pack, "book_art", "Concerning [NAME]\nOn [NAME] and the [NOUN]\n");

		TitleTuple title = new TitleTuple(ART, TextSet.keyOf(AGE_LINE), FORTRESS, 8L);
		String rendered = render(List.of(TestPacks.SHIPPED, pack), title);

		assertTrue(rendered.startsWith("Concerning the Fortress")
						|| rendered.startsWith("On the Fortress and the "),
				"the re-roll left the set it was meant to stay in: " + rendered);
		assertNotEquals("The Fortress", rendered,
				"the title fell back to its bare subject and lost its register");
		assertEquals(rendered, render(List.of(TestPacks.SHIPPED, pack), title),
				"the re-roll is not reproducible, so the book has no one title");
	}

	/**
	 * The one case with nothing to re-roll from: the set itself is gone. Then the subject alone
	 * (§S10.4), which survives because it is on the tuple rather than in the file that went.
	 */
	@Test
	void aTitleWhoseSetVanishedWidensToItsSubject() {
		ShippedTextSets.withShipped(sets -> assertEquals("The Fortress", renderer(sets)
				.render(new TitleTuple(id("dwarfcraft:no_such_set"), 0, FORTRESS, 8L))));
	}

	/**
	 * <b>The structural criterion.</b> The obvious implementation of a title is a {@code String},
	 * and it is wrong for the reason a baked first name is wrong (§S10.1): a save that holds the
	 * English can never be read in anything else, and the mistake is a field rather than a call, so
	 * reflection is the check.
	 */
	@Test
	void noSlotOfATitleTupleCanHoldText() {
		Deque<Class<?>> queue = new ArrayDeque<>(List.of(TitleTuple.class));
		Set<Class<?>> seen = new HashSet<>(queue);

		while (!queue.isEmpty()) {
			Class<?> type = queue.pop();

			for (Class<?> part : partsOf(type)) {
				String slot = type.getSimpleName() + "." + part.getSimpleName();

				assertFalse(CharSequence.class.isAssignableFrom(part), slot + " holds text; a title "
						+ "is stored as the set, the line and its bindings (§2.2), and the string is "
						+ "made at display by TitleRenderer.");

				// Our own records and sealed shapes are part of the tuple. Identifier is an id whose
				// internal strings are the id itself, and descending into it is a false positive.
				if (part.getName().startsWith("com.dwarfcraft.")
						&& (part.isRecord() || part.isSealed()) && seen.add(part)) {
					queue.push(part);
				}
			}
		}

		assertTrue(seen.containsAll(List.of(Binding.class, Binding.OfName.class,
				Binding.OfNoun.class, Name.class, Name.Part.class)),
				"the walk never reached the bindings, so it would pass on a tuple it never "
						+ "inspected: " + seen);
	}

	@Test
	void everyBindingShapeRoundTripsThroughTheCodec() {
		List<TitleTuple> titles = List.of(
				new TitleTuple(ART, 0, new Binding.OfName(name("crag", "spire")), 8L),
				new TitleTuple(ART, 3, new Binding.OfNoun(FORTRESS_NOUNS, -7), -1L),
				new TitleTuple(ART, 9, Binding.FALLBACK, 0L));

		for (TitleTuple title : titles) {
			Tag encoded = TitleTuple.CODEC.encodeStart(NbtOps.INSTANCE, title).getOrThrow();

			assertEquals(title, TitleTuple.CODEC.parse(NbtOps.INSTANCE, encoded).getOrThrow());
			assertFalse(encoded.toString().contains("Fortress"),
					"rendered text reached the save: " + encoded);
		}
	}

	/** The subject slot the renderer fills, for a fortress that is titled by what it is. */
	private static TitleSubject fortress(TextSets sets) {
		return SiteSubject.of(id("dwarfcraft:fortress"), Optional.empty(), sets);
	}

	private static TitleRenderer renderer(TextSets sets) {
		return new TitleRenderer(NAMES, WORDS, sets);
	}

	private static String render(List<Path> roots, TitleTuple title) {
		String[] text = new String[1];

		ShippedTextSets.with(roots, sets -> text[0] = renderer(sets).render(title));

		return text[0];
	}

	/** The key for a line the shipped set is asserted to still have. */
	private static int keyOf(TextSets sets, String line) {
		assertTrue(sets.get(ART).orElseThrow().lines().contains(line),
				"the shipped set no longer has the line this case is about: " + line);

		return TextSet.keyOf(line);
	}

	/** The lines a shipped set holds today, for a case that edits them and re-renders. */
	private static List<String> shipped(Identifier set) {
		List<List<String>> lines = new ArrayList<>();

		ShippedTextSets.withShipped(sets -> lines.add(sets.get(set).orElseThrow().lines()));

		return lines.get(0);
	}

	private static List<String> reversed(List<String> lines) {
		List<String> copy = new ArrayList<>(lines);

		Collections.reverse(copy);

		return copy;
	}

	/** Every word the language tables can hand a {@code [NOUN]} slot. */
	private static Set<String> shippedNouns() {
		Set<String> words = new TreeSet<>();

		for (Identifier concept : LEXICON.concepts()) {
			LEXICON.get(concept)
					.flatMap(entry -> entry.form(LexiconWordTables.NOUN))
					.ifPresent(word -> words.add(word.toLowerCase(Locale.ROOT)));
		}

		return words;
	}

	/** The types one record or sealed interface is made of, one level down. */
	private static List<Class<?>> partsOf(Class<?> type) {
		if (type.isSealed()) {
			return List.of(type.getPermittedSubclasses());
		}

		List<Class<?>> parts = new ArrayList<>();

		for (RecordComponent component : type.getRecordComponents()) {
			parts.addAll(typesIn(component.getGenericType()));
		}

		return parts;
	}

	private static List<Class<?>> typesIn(Type type) {
		List<Class<?>> types = new ArrayList<>();

		switch (type) {
			case Class<?> raw -> types.add(raw);
			case ParameterizedType parameterized -> {
				types.addAll(typesIn(parameterized.getRawType()));

				for (Type argument : parameterized.getActualTypeArguments()) {
					types.addAll(typesIn(argument));
				}
			}
			case WildcardType wildcard -> {
				for (Type bound : wildcard.getUpperBounds()) {
					types.addAll(typesIn(bound));
				}
			}
			default -> throw new AssertionError("unhandled slot type " + type
					+ "; the check must understand every shape a title slot can take");
		}

		return types;
	}

	private static void writeSet(Path pack, String name, String body) throws IOException {
		Path file = pack.resolve("data/dwarfcraft/dwarfcraft/text/" + name + ".txt");

		Files.createDirectories(file.getParent());
		Files.writeString(file, body);
	}

	private static Name name(String... concepts) {
		return new Name(id("dwarfcraft:dwarvish"), id("dwarfcraft:person"),
				Arrays.stream(concepts)
						.map(concept -> new Name.Part(id("dwarfcraft:" + concept),
								id("dwarfcraft:noun")))
						.toList());
	}

	private static Identifier id(String id) {
		return Identifier.parse(id);
	}
}
