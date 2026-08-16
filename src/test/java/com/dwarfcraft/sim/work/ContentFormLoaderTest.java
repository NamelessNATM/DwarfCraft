package com.dwarfcraft.sim.work;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.harness.TestPacks;
import com.dwarfcraft.sim.text.ShippedTextSets;
import com.dwarfcraft.sim.title.Binding;
import com.dwarfcraft.sim.title.TitleGenerator;
import com.dwarfcraft.sim.title.TitleTuple;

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
 * B1's done-criterion: forms load from data, and malformed hard-fails.
 *
 * <p>Driven through the loader the server runs, with the failure cases written as datapacks rather
 * than hand-built tables — a check that only fires when a test calls a constructor is not a check
 * the load performs.
 */
class ContentFormLoaderTest {
	/** DF's taxonomy, shipped whole. A pack curates it down by deleting files (§2.1). */
	private static final int SHIPPED_FORMS = 26;

	@Test
	void theShippedTaxonomyLoads() {
		ContentForms forms = ShippedContentForms.load();

		assertEquals(SHIPPED_FORMS, forms.size(), "DF's literary forms");
		assertTrue(forms.form(id("dwarfcraft:chronicle")).isPresent());
		assertEquals(Optional.of(id("dwarfcraft:book_instruction")),
				forms.form(id("dwarfcraft:manual")).orElseThrow().titleSet());
	}

	/**
	 * §2.2: a form matching no set gets no title at all, and exactly one form is meant to yield none.
	 * Asserted on the shipped data because it is the property a typo would silently produce
	 * everywhere — if nothing here is deliberately untitled, the failure below has nothing to be
	 * distinguished from.
	 *
	 * <p><b>One, not two (C6).</b> Dialog shipped setless too until the pack was read back against
	 * §2.2: DF's artistic mask includes it, and letter is the single form its composer special-cases
	 * with an early return before any text is appended. A second untitled form was ours rather than
	 * DF's.
	 */
	@Test
	void exactlyOneShippedFormIsDeliberatelyUntitled() {
		ContentForms forms = ShippedContentForms.load();

		assertTrue(forms.form(id("dwarfcraft:letter")).orElseThrow().isUntitled());
		assertEquals(Optional.of(id("dwarfcraft:book_art")),
				forms.form(id("dwarfcraft:dialog")).orElseThrow().titleSet());

		assertEquals(1, forms.all().stream().filter(ContentForm::isUntitled).count(),
				"a shipped form became untitled; that is a design decision, not an edit");
	}

	/** The one reader a declared set has: the pipeline A5 built, driven by what the form says. */
	@Test
	void aFormTitlesThroughTheSetItDeclares() {
		ContentForm poem = ShippedContentForms.load().form(id("dwarfcraft:poem")).orElseThrow();

		ShippedTextSets.withShipped(sets -> {
			TitleTuple title = TitleGenerator.title(poem.id(), poem.titleSet().orElseThrow(),
					(form, random) -> Binding.FALLBACK, sets, RandomSource.create(1L))
					.orElseThrow(() -> new AssertionError("no set for " + poem));

			assertEquals(id("dwarfcraft:book_art"), title.set());
		});
	}

	/**
	 * A misspelt field is the dangerous case: {@code title_sets} would leave the form untitled, and
	 * untitled is legal, so nothing downstream could ever tell the typo from the design.
	 */
	@Test
	void anUnknownFieldFailsTheLoadNamingFileAndToken(@TempDir Path pack) throws IOException {
		write(pack, "saga", "{\"title_sets\": \"dwarfcraft:book_art\"}");

		IllegalStateException thrown = assertThrows(IllegalStateException.class, () -> load(pack));

		assertTrue(thrown.getMessage().contains("content_form/saga.json"), thrown.getMessage());
		assertTrue(thrown.getMessage().contains("title_sets"), thrown.getMessage());
	}

	/** And the same failure one level down: a set that parses fine and that no pack ships. */
	@Test
	void aTitleSetNoPackShipsFailsTheLoad(@TempDir Path pack) throws IOException {
		write(pack, "saga", "{\"title_set\": \"dwarfcraft:book_atr\"}");

		IllegalStateException thrown = assertThrows(IllegalStateException.class, () -> load(pack));

		assertTrue(thrown.getMessage().contains("dwarfcraft:book_atr"), thrown.getMessage());
	}

	/** A set another pack in the stack ships is shipped, whichever pack declared the form. */
	@Test
	void aTitleSetFromAnotherPackInTheStackIsFound(@TempDir Path pack) throws IOException {
		write(pack, "saga", "{\"title_set\": \"dwarfcraft:book_art\"}");

		ContentForms forms = ShippedContentForms.load(List.of(TestPacks.SHIPPED, pack));

		assertEquals(SHIPPED_FORMS + 1, forms.size());
		assertFalse(forms.form(id("dwarfcraft:saga")).orElseThrow().isUntitled());
	}

	/** A pack overriding a shipped form is an override, not a duplicate — packs curate by editing. */
	@Test
	void overridingAShippedFormIsNotADuplicate(@TempDir Path pack) throws IOException {
		write(pack, "letter", "{\"title_set\": \"dwarfcraft:book_art\"}");

		ContentForms forms = ShippedContentForms.load(List.of(TestPacks.SHIPPED, pack));

		assertEquals(SHIPPED_FORMS, forms.size());
		assertFalse(forms.form(id("dwarfcraft:letter")).orElseThrow().isUntitled());
	}

	/**
	 * A pack with no forms at all fails rather than loading an empty table. Composition picks a form
	 * per work, so an empty registry is scribes who silently write nothing.
	 */
	@Test
	void aPackWithNoFormsFailsTheLoad(@TempDir Path pack) throws IOException {
		Files.createDirectories(pack);

		IllegalArgumentException thrown =
				assertThrows(IllegalArgumentException.class, () -> load(pack));

		assertTrue(thrown.getMessage().contains("no content forms loaded"), thrown.getMessage());
	}

	/**
	 * The one thing a form decides about reading (§2.5). Bookkept unless a pack says otherwise,
	 * because a published work is the ordinary case and a field every file has to repeat is a field
	 * every file eventually gets wrong.
	 */
	@Test
	void readershipIsBookkeptUnlessTheFormSaysOtherwise() {
		ContentForms forms = ShippedContentForms.load();

		assertTrue(forms.form(id("dwarfcraft:manual")).orElseThrow().bookkeepsReadership());
		assertTrue(forms.form(id("dwarfcraft:chronicle")).orElseThrow().bookkeepsReadership());

		assertFalse(forms.form(id("dwarfcraft:letter")).orElseThrow().bookkeepsReadership());
		assertFalse(forms.form(id("dwarfcraft:dialog")).orElseThrow().bookkeepsReadership());

		assertEquals(2, forms.all().stream().filter(form -> !form.bookkeepsReadership()).count(),
				"a shipped form stopped being read; that is a design decision, not an edit");
	}

	/**
	 * <b>The census, as data (C4b).</b> The eleven that argue are the eleven bits of the mask DF's
	 * composer tests against the drawn form before it appends the agenda reference, and they are
	 * named here because a mask is not a thing a JSON file can be checked against.
	 *
	 * <p>Listed rather than counted, unlike the readership row above: the count landing on 11 is
	 * what §2.4 already said, so a count assertion would pass for any eleven files anyone happened
	 * to set. What the census bought is the membership, and the membership is what has to be able
	 * to fail.
	 */
	@Test
	void theShippedFormsThatArgueAreDfsEleven() {
		ContentForms forms = ShippedContentForms.load();

		assertEquals(Set.of("short_story", "novel", "biography", "autobiography", "play", "letter",
				"essay", "comparative_biography", "cultural_history", "cultural_comparison",
				"alternate_history"),
				forms.all().stream().filter(ContentForm::carriesValuesAgenda)
						.map(form -> form.id().getPath()).collect(Collectors.toSet()),
				"the set of shipped forms that argue is no longer DF's. The membership is the mask "
						+ "0x1c4778 tested on written_content.type at 0xa962e1 in dwarfort, not a "
						+ "count and not a judgement about which forms read as argumentative");
	}

	/** And a pack may declare it, which is the whole of how the row is meant to be filled in. */
	@Test
	void aPackDecidesWhichOfItsFormsArgue(@TempDir Path pack) throws IOException {
		write(pack, "polemic", "{\"title_set\": \"dwarfcraft:book_art\", \"values_agenda\": true}");

		ContentForms forms = ShippedContentForms.load(List.of(TestPacks.SHIPPED, pack));

		assertTrue(forms.form(id("dwarfcraft:polemic")).orElseThrow().carriesValuesAgenda());
		assertFalse(forms.form(id("dwarfcraft:manual")).orElseThrow().carriesValuesAgenda(),
				"a form that says nothing about arguing argued; false is the default because most "
						+ "forms do not carry an agenda");
	}

	/** And an unknown field is still a hard failure — the new one widened the set, not the rule. */
	@Test
	void aMisspelledAgendaFieldHardFails(@TempDir Path pack) throws IOException {
		write(pack, "polemic", "{\"values_agendas\": true}");

		assertThrows(IllegalStateException.class, () -> load(pack));
	}

	/** And a pack may say otherwise, in either direction, without touching anything else. */
	@Test
	void aPackDecidesReadershipForItsOwnForms(@TempDir Path pack) throws IOException {
		write(pack, "saga", "{\"title_set\": \"dwarfcraft:book_art\", \"readership\": false}");
		write(pack, "letter", "{\"readership\": true}");

		ContentForms forms = ShippedContentForms.load(List.of(TestPacks.SHIPPED, pack));

		assertFalse(forms.form(id("dwarfcraft:saga")).orElseThrow().bookkeepsReadership());
		assertTrue(forms.form(id("dwarfcraft:letter")).orElseThrow().bookkeepsReadership());
	}

	private static ContentForms load(Path pack) {
		return ShippedContentForms.load(List.of(pack));
	}

	private static void write(Path pack, String form, String json) throws IOException {
		Path file = pack.resolve("data/dwarfcraft/dwarfcraft/content_form/" + form + ".json");
		Files.createDirectories(file.getParent());
		Files.writeString(file, json);
	}

	private static Identifier id(String id) {
		return Identifier.parse(id);
	}
}
