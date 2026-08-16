package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.text.ShippedTextSets;
import com.dwarfcraft.sim.text.TextSets;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * §2.2's untitled arm, composed through the real pipeline: a work whose <em>form</em> declares no
 * title set comes out with no title, and the same fixture titles everything else (§2.2).
 *
 * <p><b>Over an author no founding can produce, and that is the point (C5b).</b>
 * {@code RegionContentTest} asserts the same equality over a generated region, where it is
 * half-vacuous: an unlearned author draws from §2.4's two-element seed, both seed forms declare a
 * set, and letter is consequently unreachable — so nothing in a generated world has
 * ever taken this branch and a generator that titled letters would pass there. The authors here are
 * handed their form outright, which is exactly the state production cannot reach, in the same sense
 * {@code FormCandidatesTest.aVectorOfEveryKindAdmitsTheThreeInKindOrder} holds the performed-type
 * row as a hypothetical rather than folding it into a union over reachable states (C1g).
 *
 * <p>This is not a substitute for the founding case. Composing a letter proves the pipeline handles
 * one; it says nothing about whether a world ever writes one, which is C5b's done criterion and
 * waits on C1b.
 *
 * <p>The untitled form is read out of the shipped pack rather than named here, so a pack that gave
 * letter a set would move this test rather than leave it asserting about a form that no longer
 * qualifies.
 */
class UntitledFormComposesUntitledTest {
	private static final RegionId REGION = RegionId.of(0xC5BL, 1, -2);
	private static final SiteId MONASTERY = SiteId.of(REGION, 0);
	private static final FigureId SCRIBE = FigureId.of(REGION, 11);

	/** A form that declares a set, as the control: the fixture is able to title. */
	private static final Identifier ESSAY = FormCandidates.ESSAY;

	@Test
	void aWorkWhoseFormDeclaresNoSetComesOutUntitledAndOneWhoseFormDoesIsTitled() {
		ContentForms forms = ShippedContentForms.load();
		List<Identifier> setless = forms.all().stream()
				.filter(ContentForm::isUntitled)
				.map(ContentForm::id)
				.toList();

		assertEquals(1, setless.size(), "the shipped pack declares " + setless + " without a title "
				+ "set; §2.2 ships letter alone that way and this test is about that one");

		ShippedTextSets.withShipped(sets -> {
			for (Identifier form : setless) {
				WrittenContent work = compose(forms, sets, form);

				assertTrue(work.title().isEmpty(), form + " declares no title set and its work was "
						+ "titled anyway; a form with no set gets no title at all (§2.2), and a "
						+ "placeholder here is the defect that rule exists to prevent");
			}

			// Without this the assertions above pass on a fixture that titles nothing — which is the
			// same mistake in the other direction, and the reason the founding guard counts both.
			assertTrue(compose(forms, sets, ESSAY).title().isPresent(),
				ESSAY + " declares a set and came out untitled, so the untitled results above are a "
						+ "fixture that cannot title rather than §2.2's rule");
		});
	}

	/** One composition of {@code form}, through the library the region worker composes through. */
	private static WrittenContent compose(ContentForms forms, TextSets sets, Identifier form) {
		long[] ordinals = {0};
		RegionLibrary library = new RegionLibrary(
				() -> Optional.of(WorkId.of(REGION, ordinals[0]++)),
				RegionLibrary.ObjectIds.none(),
				Titles.generated(forms, sets, Titles.Subjects.none()),
				Judge.rolled(), (author, random) -> Optional.of(form));

		return library.compose(SCRIBE, 0, MONASTERY, 412, RandomSource.create(7L)).orElseThrow();
	}
}
