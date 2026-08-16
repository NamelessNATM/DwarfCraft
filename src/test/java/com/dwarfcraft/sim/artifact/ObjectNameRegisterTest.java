package com.dwarfcraft.sim.artifact;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.harness.TestPacks;
import com.dwarfcraft.sim.lexicon.Lexicon;
import com.dwarfcraft.sim.lexicon.PaletteSet;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;
import com.dwarfcraft.sim.name.LexiconWordTables;
import com.dwarfcraft.sim.name.NameRenderer;
import com.dwarfcraft.sim.text.ShippedTextSets;
import com.dwarfcraft.sim.text.TextSets;
import com.dwarfcraft.sim.text.WordTables;
import com.dwarfcraft.sim.title.TitleRenderer;
import com.dwarfcraft.sim.title.TitleTuple;
import com.dwarfcraft.sim.work.ContentForm;
import com.dwarfcraft.sim.work.ContentForms;
import com.dwarfcraft.sim.work.ShippedContentForms;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * AR3: a named object takes its name from the generator, and takes it from a register that is not a
 * book's.
 *
 * <p>The functional half of this file — that a name comes back — passes just as well if objects
 * draw from {@code book_art}. What says they must not is {@link #noObjectDrawsFromABookRegister}
 * and {@link #theObjectRegisterSharesNoLineWithABookRegister}: a crown called <em>A Treatise on
 * Kragspire</em> is well-formed, stores correctly, renders in every language and is still wrong,
 * and a test that only ever asked whether a name was present would never say so.
 */
class ObjectNameRegisterTest {
	private static final Lexicon LEXICON = ShippedLexicon.load();
	private static final WordTables WORDS = new LexiconWordTables(LEXICON, PaletteSet.UNRESTRICTED);

	/** Concept paths, so a failure names what went in rather than what the lexicon says. */
	private static final NameRenderer NAMES = name -> name.parts().stream()
			.map(part -> part.concept().getPath())
			.collect(Collectors.joining(" "));

	/** §9's first non-work trigger, and the one AR3 exists to be answered before. */
	private static final Identifier DEITY = id("dwarfcraft:deity_generation");

	/** What the operator door names on. No pack ships a register for it, by design. */
	private static final Identifier OPERATOR = id("dwarfcraft:operator");

	/** The mint is never handed the object, so nothing here has an item to be named after. */
	@Test
	void everyOccasionProducesAName() {
		ShippedTextSets.withShipped(sets -> {
			ArtifactNames names = new ArtifactNames(sets);

			for (Identifier occasion : List.of(DEITY, OPERATOR, id("modpack:some_new_trigger"))) {
				for (int seed = 0; seed < 64; seed++) {
					TitleTuple name = names.name(occasion, ArtifactNames.NOTHING_NAMED,
							RandomSource.create(seed));

					assertNotNull(name, "no name for " + occasion);
					assertTrue(sets.get(name.set()).orElseThrow().byKey(name.lineKey()).isPresent(),
							"the name points at a line its register does not have: " + name);
				}
			}
		});
	}

	/** Every line of the register, rendered — a mistyped token would survive as literal text. */
	@Test
	void everyNameRendersAsWords() {
		ShippedTextSets.withShipped(sets -> {
			ArtifactNames names = new ArtifactNames(sets);
			TitleRenderer renderer = new TitleRenderer(NAMES, WORDS, sets);

			for (int seed = 0; seed < 256; seed++) {
				String text = renderer.render(
						names.name(DEITY, ArtifactNames.NOTHING_NAMED, RandomSource.create(seed)));

				assertFalse(text.isBlank(), "a named object with a blank name (seed " + seed + ")");
				assertFalse(text.contains("["), "an unfilled slot survived into a name: " + text);
			}
		});
	}

	/**
	 * The decision this task carried: objects read from their own register. Asserted against the
	 * shipped forms rather than against a list written here, so a form pointed at the object
	 * register — or an object register quietly repointed at a book's — fails.
	 */
	@Test
	void noObjectDrawsFromABookRegister() {
		ContentForms forms = ShippedContentForms.load();

		Set<Identifier> bookRegisters = forms.all().stream()
				.map(ContentForm::titleSet)
				.flatMap(Optional::stream)
				.collect(Collectors.toSet());

		assertFalse(bookRegisters.isEmpty(), "no shipped form declares a title set, so this "
				+ "case is asserting nothing");

		ShippedTextSets.withShipped(sets -> {
			for (Identifier register : objectRegisters(sets)) {
				assertFalse(bookRegisters.contains(register),
						"the object register " + register + " is also a book's, so a crown "
								+ "and a treatise are named out of the same lines (§1.1)");
			}
		});
	}

	/**
	 * The same decision as a corpus property: no line of one register appears in the other.
	 *
	 * <p><b>Across every object register this mod ships, not only the general one.</b> A per-occasion
	 * register is a new voice for the same kind of thing (§1.0.1), so it inherits the rule rather
	 * than escaping it — and the register a trigger ships is exactly where a book line would be
	 * easiest to paste in, since whoever writes one is thinking about what the object is.
	 */
	@Test
	void theObjectRegisterSharesNoLineWithABookRegister() {
		ContentForms forms = ShippedContentForms.load();

		ShippedTextSets.withShipped(sets -> {
			Set<String> objects = objectRegisters(sets).stream()
					.flatMap(register -> sets.get(register).orElseThrow().lines().stream())
					.collect(Collectors.toSet());

			forms.all().stream()
					.map(ContentForm::titleSet)
					.flatMap(Optional::stream)
					.distinct()
					.forEach(register -> sets.get(register).orElseThrow().lines().forEach(line ->
							assertFalse(objects.contains(line), "the object register and " + register
									+ " both ship the line '" + line + "', so an object named from one "
									+ "reads as a work titled from the other")));
		});
	}

	/** An occasion with no register of its own is the ordinary case, not a failure. */
	@Test
	void anUnregisteredOccasionFallsBackToTheGeneralRegister() {
		ShippedTextSets.withShipped(sets -> assertEquals(ArtifactNames.GENERAL,
				new ArtifactNames(sets)
						.name(OPERATOR, ArtifactNames.NOTHING_NAMED, RandomSource.create(1))
						.set(),
				"an occasion no pack ships a register for should draw from the general one"));
	}

	/**
	 * Giving a trigger its own voice is shipping a file. This is the half of the decision that says
	 * the answer was a corpus one: nothing in Java changes to add a register.
	 */
	@Test
	void anOccasionWithItsOwnRegisterDrawsFromIt(@TempDir Path pack) throws IOException {
		Path register = pack.resolve("data/dwarfcraft/dwarfcraft/text/object_name/"
				+ DEITY.getPath() + ".txt");
		Files.createDirectories(register.getParent());
		Files.writeString(register, "The [NOUN] the Gods Left\n");

		ShippedTextSets.with(List.of(TestPacks.SHIPPED, pack), sets -> assertEquals(
				id("dwarfcraft:object_name/" + DEITY.getPath()),
				new ArtifactNames(sets)
						.name(DEITY, ArtifactNames.NOTHING_NAMED, RandomSource.create(1))
						.set(),
				"a pack shipping a register for an occasion should have it drawn from"));
	}

	/**
	 * A pack that deletes the register breaks at the mint rather than at the first reader: an
	 * unnamed object is the one outcome §1.1 has no reading for.
	 */
	@Test
	void anObjectIsNeverMintedWithoutARegister() {
		assertThrows(IllegalStateException.class, () -> new ArtifactNames(TextSets.EMPTY)
				.name(DEITY, ArtifactNames.NOTHING_NAMED, RandomSource.create(1)));
	}

	/**
	 * Every object register in {@code sets}: the general one and any occasion's.
	 *
	 * <p>Found by the class prefix rather than listed here, so a trigger that ships a voice is
	 * covered by the corpus rules on the commit that adds the file — which is the point of a
	 * register being a file (§1.0.1).
	 */
	private static List<Identifier> objectRegisters(TextSets sets) {
		List<Identifier> registers = sets.names().stream()
				.filter(name -> name.equals(ArtifactNames.GENERAL)
						|| name.getPath().startsWith(ArtifactNames.REGISTER_CLASS + "/"))
				.toList();

		assertTrue(registers.contains(ArtifactNames.GENERAL),
				"the general object register is not loaded, so these cases assert nothing");
		return registers;
	}

	private static Identifier id(String id) {
		return Identifier.parse(id);
	}
}
