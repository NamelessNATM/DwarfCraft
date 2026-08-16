package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.knowledge.KnowledgeCategory;
import com.dwarfcraft.sim.knowledge.KnowledgeGrant;
import com.dwarfcraft.sim.knowledge.KnowledgePool;
import com.dwarfcraft.sim.personality.Facet;
import com.dwarfcraft.sim.personality.Personalities;
import com.dwarfcraft.sim.personality.Personality;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * §2.4's form chooser: what an author could have written, drawn from that author.
 *
 * <p>The three done criteria of C1 are {@link #anAuthorWithNoKnowledgeRecordComposesNothing},
 * {@link #anEmptyKnowledgeRecordStillDrawsFromTwo} and
 * {@link #noComposingPathNamesAFormConstant}. The rest hold the rows of the table honest.
 */
class FormCandidatesTest {
	private static final RegionId REGION = RegionId.of(0xC1L, 3, -1);
	private static final SiteId MONASTERY = SiteId.of(REGION, 0);

	private static final Identifier GUIDE = FormCandidates.GUIDE;
	private static final Identifier ESSAY = FormCandidates.ESSAY;

	/** One learned poetic form, standing for any non-empty known-forms vector. */
	private static final List<PerformedForm> A_LEARNED_FORM = List.of(new PerformedForm(
			PerformedForm.Kind.POETIC, Identifier.fromNamespaceAndPath("dwarfcraft",
					"tumbling_verse")));

	/**
	 * One learned form of each kind, for the states that need all three types reachable at once. A
	 * poetic form alone admits {@code poem} alone (C1f), so a single-entry vector no longer stands
	 * for "this author can write the performed types".
	 */
	private static final List<PerformedForm> ONE_OF_EACH_KIND = List.of(
			A_LEARNED_FORM.getFirst(),
			new PerformedForm(PerformedForm.Kind.MUSICAL,
					Identifier.fromNamespaceAndPath("dwarfcraft", "a_tune")),
			new PerformedForm(PerformedForm.Kind.DANCE,
					Identifier.fromNamespaceAndPath("dwarfcraft", "a_dance")));

	/**
	 * <b>Done criterion.</b> No record at all is the one thing §2.4's composer refuses on, and the
	 * refusal has to reach the ledger as a work that never existed — not an untitled one, not a
	 * placeholder, and not an id burned on the way out.
	 */
	@Test
	void anAuthorWithNoKnowledgeRecordComposesNothing() {
		FigureId stranger = FigureId.of(REGION, 7);
		Forms forms = Forms.of(author -> Optional.empty());

		assertTrue(forms.form(stranger, RandomSource.create(1)).isEmpty(),
			"an author the world holds no knowledge record for was given a form; §2.4's composer "
					+ "refuses them outright");

		long[] ordinals = {0};
		RegionLibrary library = new RegionLibrary(
				() -> Optional.of(WorkId.of(REGION, ordinals[0]++)),
				RegionLibrary.ObjectIds.none(), Titles.untitled(), Judge.rolled(), forms);

		assertTrue(library.compose(stranger, 0, MONASTERY, 412, RandomSource.create(1)).isEmpty(),
			"a refused author still produced a work");
		assertTrue(library.works().isEmpty(), "a refused composition left a record behind");
		assertEquals(0, ordinals[0],
			"a refused composition took a work id with it; the region's ordinal space now has a gap "
					+ "nothing wrote and nothing explains");
	}

	/**
	 * <b>Done criterion.</b> Knowing nothing is not the same state as being unknown: an empty record
	 * is a real record, and its holder writes guides and essays. Two, because DF's own floor is a
	 * two-element list and a uniform draw over every shipped form would be a different rule.
	 */
	@Test
	void anEmptyKnowledgeRecordStillDrawsFromTwo() {
		FormCandidates candidates =
				FormCandidates.of(KnowledgePool.EMPTY, unremarkable(), List.of());

		assertEquals(2, candidates.size(),
			"an author who knows nothing and is unremarkable on every axis draws from "
					+ candidates.candidates() + " rather than from §2.4's two-element seed");
		assertEquals(List.of(GUIDE, ESSAY), forms(candidates));
	}

	/**
	 * <b>Done criterion.</b> Nothing on either composing path names a form. The whole of C1 is that
	 * form comes from the author, and a constant surviving anywhere on those paths would be a second
	 * answer that outranks the chooser wherever a caller happened to reach it.
	 */
	@Test
	void noComposingPathNamesAFormConstant() {
		for (String composing : List.of("LiveComposition.java", "Library.java", "RegionLibrary.java",
				"ScribeCopy.java")) {
			String source = read("src/main/java/com/dwarfcraft/sim/work/" + composing);

			assertFalse(source.contains("MANUSCRIPT"),
				composing + " still names the placeholder form; §2.4 chooses form from the author");
			assertFalse(source.contains("fromNamespaceAndPath"),
				composing + " builds an Identifier of its own; the only path that may name a form is "
						+ "FormCandidates, and a second one would outrank the chooser");
		}
	}

	/**
	 * <b>Red on purpose (C1b).</b> §2.4's facet row admits six forms — manual, chronicle, letter,
	 * short_story, novel, play — and which facet admits which is a lookup in DF's chooser that has
	 * never been read out. An invented pairing shipped here once; it had to go because this row is
	 * live, not dormant: {@link Forms#unlearned()} derives the real personality and worldgen wires
	 * it, so a guess was not a landmine waiting for a real knowledge pool, it was wrong data in every
	 * generated world.
	 *
	 * <p>So the row admits nothing and the six are uncomposable, which is a visible gap rather than a
	 * silent miscategorisation — and this test fails until the census lands, because a gap nothing
	 * fails on is the same gap the pairing had. Delete it in the commit that populates {@code
	 * BY_FACET}; {@link #eachFacetAdmitsTheFormDfAdmitsItBy} is what should replace it.
	 */
	@Test
	void theFacetPairingIsCensused() {
		fail("C1b: no censused facet->form pairing exists, so §2.4's facet row admits nothing and "
				+ "manual, chronicle, letter, short_story, novel and play are uncomposable. Read the "
				+ "six indices out of DF's chooser, populate FormCandidates.BY_FACET, then replace "
				+ "this test with eachFacetAdmitsTheFormDfAdmitsItBy");
	}

	/**
	 * What holds the pairing honest once it exists: every one of §2.4's six is reachable, and each by
	 * a facet rather than by whichever one happened to be typed. Disabled whole while
	 * {@link #theFacetPairingIsCensused} is the one carrying the debt.
	 */
	@Test
	@Disabled("C1b: enable with the censused pairing")
	void eachFacetAdmitsTheFormDfAdmitsItBy() {
		for (String form : List.of("manual", "chronicle", "letter", "short_story", "novel", "play")) {
			assertTrue(admittedByAnyFacet(form),
				form + " is named by §2.4's facet row and no facet admits it; the census dropped one "
						+ "of the six");
		}
	}

	/** Whether some facet above the threshold puts {@code form} on the list. */
	private static boolean admittedByAnyFacet(String form) {
		Identifier wanted = Identifier.fromNamespaceAndPath("dwarfcraft", form);

		for (Facet facet : Facet.values()) {
			if (forms(FormCandidates.of(KnowledgePool.EMPTY, aboveOn(facet), List.of()))
					.contains(wanted)) {
				return true;
			}
		}

		return false;
	}

	/** Somebody above the threshold on {@code facet}, whatever else they are. */
	private static Personality aboveOn(Facet facet) {
		return firstWhere(personality -> personality.value(facet) > FormCandidates.FACET_THRESHOLD);
	}

	/**
	 * <b>Red on purpose (C1c).</b> The converse of {@link #everyAdmittedFormIsAShippedFile}, and the
	 * one that catches a form falling out of the world rather than out of the datapack: every shipped
	 * form is one <em>some</em> author could draw. A form no row admits is not a rare book, it is a
	 * book that cannot be written, and nothing else in this suite notices — every row here passes
	 * while a form nobody reaches sits in the taxonomy looking shipped.
	 *
	 * <p>Thirteen forms fail it today, for three different reasons and none of them a datapack
	 * problem. Six — manual, chronicle, letter, short_story, novel, play — are §2.4's facet row,
	 * uncomposable until C1b's census populates {@code BY_FACET}. Four — autobiography,
	 * comparative_biography, cultural_comparison, biographic_dictionary — appear in no row of the
	 * table at all, and all four sit inside DF's two title masks (biographic_dictionary and
	 * cultural_comparison instructional, autobiography and comparative_biography artistic), so DF
	 * expects them to exist and the omission is the census transcript's rather than the design's.
	 * Those two wants are answered by the same read of DF's chooser: which facet admits which of the
	 * six, and which arm admits the four. If the chooser genuinely has no arm for one of the four,
	 * that is a finding to record in §2.4 — the row is then DF's gap, not ours — and the form is
	 * struck from the shipped set with that reason written down.
	 *
	 * <p>The last three are poem, musical_composition and choreography. Their row is written and
	 * correct; what is missing is a producer, because nothing in this build implements
	 * {@link Forms.Records#knownForms} and the default answers an empty vector for everybody
	 * (C1g). {@link #admittedBySomeAuthor} therefore does not hand an author a vector production
	 * cannot hand them: a union taken over a state no generated world reaches would report the three
	 * as writable while no world can write them, which is exactly the miscount this test exists to
	 * catch. They are named apart below because they close with the producer rather than with the
	 * census, and the row they are gated on needs no change when it arrives.
	 *
	 * <p>The three carried a permanent exemption here until C1d read the binary: they are ordinary
	 * content forms, and nothing is exempt from this test any more.
	 */
	@Test
	void everyShippedFormIsAdmittedBySomeAuthor() {
		Set<Identifier> admitted = admittedBySomeAuthor();
		List<Identifier> blockedOnProducer = new ArrayList<>();
		List<Identifier> blockedOnCensus = new ArrayList<>();

		for (Identifier form : ShippedContentForms.load().ids()) {
			if (admitted.contains(form)) {
				continue;
			}

			(FormCandidates.PERFORMED_TYPES.contains(form) ? blockedOnProducer : blockedOnCensus)
					.add(form);
		}

		List<Identifier> unwritable = new ArrayList<>(blockedOnCensus);
		unwritable.addAll(blockedOnProducer);

		assertEquals(List.of(), unwritable,
			unwritable.size() + " shipped forms are admitted by no author in any state production can "
					+ "reach, so nothing composes them. " + blockedOnCensus.size() + " wait on the "
					+ "census: " + blockedOnCensus + " — read DF's chooser once for both wants, the "
					+ "facet->form pairing of C1b and the arms admitting autobiography, "
					+ "comparative_biography, cultural_comparison and biographic_dictionary, then add "
					+ "the rows to FormCandidates and correct §2.4's table in place. "
					+ blockedOnProducer.size() + " wait on a producer: " + blockedOnProducer + " — the "
					+ "row admitting them is written and right, and nothing implements "
					+ "Forms.Records.knownForms, so no author in a generated world holds the vector "
					+ "that opens it (C1g)");
	}

	/**
	 * Everything anybody could draw: the seed, every facet, and a pool touching every branch.
	 *
	 * <p><b>Over reachable states only (C1g).</b> The known-forms vector is empty in every call this
	 * build makes — {@link Forms.Records#knownForms} has no implementation and its default answers
	 * {@code List.of()} — so an author holding {@link #ONE_OF_EACH_KIND} is a hypothetical, and
	 * folding one into this union would let the three performed types pass a test whose whole job is
	 * catching forms nothing can write. A guard that widens its own premise reports the gap it was
	 * built to find as closed. {@link #aVectorOfEveryKindAdmitsTheThreeInKindOrder} is what holds
	 * that row, and it holds it as a hypothetical on purpose.
	 *
	 * <p>The vector's own entries would not be folded in even once a producer exists — that would
	 * prove a form writable by an author who was already told they know it.
	 */
	private static Set<Identifier> admittedBySomeAuthor() {
		Set<Identifier> admitted = new HashSet<>();

		for (KnowledgePool pool : List.of(KnowledgePool.EMPTY, everyBranch())) {
			admitted.addAll(forms(FormCandidates.of(pool, unremarkable(), List.of())));

			for (Facet facet : Facet.values()) {
				admitted.addAll(forms(FormCandidates.of(pool, aboveOn(facet), List.of())));
			}
		}

		return admitted;
	}

	/** One flag under each branch §2.4's table has a row for. */
	private static KnowledgePool everyBranch() {
		return KnowledgePool.of(List.of(grant("history/chronology"), grant("astronomy/cosmology"),
				grant("geography/cartography"), grant("philosophy/logic")));
	}

	/** Every form the table admits is one a pack actually ships, or it is a form nobody can read. */
	@Test
	void everyAdmittedFormIsAShippedFile() {
		FormCandidates candidates = FormCandidates.of(everyBranch(), curious(), ONE_OF_EACH_KIND);

		for (Identifier form : forms(candidates)) {
			assertTrue(Files.exists(Path.of("src/main/resources/data/" + form.getNamespace()
					+ "/dwarfcraft/content_form/" + form.getPath() + ".json")),
				form + " is admitted by the table and no file declares it; a work of that form would "
						+ "resolve to nothing and render as its own path");
		}
	}

	/**
	 * The rows of §2.4's table, read one branch at a time. A branch is "has any flag set anywhere
	 * under it" — knowing one thing about chronology is knowing history.
	 */
	@Test
	void eachBranchAdmitsItsOwnRow() {
		assertTrue(admits("history/chronology", "biography"));
		assertTrue(admits("history/lineage", "genealogy"));
		assertTrue(admits("astronomy/celestial_motion", "star_chart"));
		assertTrue(admits("astronomy/cosmology", "star_catalogue"));
		assertTrue(admits("geography/cartography", "atlas"));
		assertTrue(admits("philosophy/metaphysics", "dialog"));
		assertTrue(admits("philosophy/ethics", "dictionary"));

		// And a branch with no row admits nothing beyond the seed, rather than quietly widening one
		// it happens to sort next to.
		assertEquals(List.of(GUIDE, ESSAY), forms(FormCandidates.of(
				KnowledgePool.of(List.of(grant("medicine/surgery"))), unremarkable(), List.of())));

		assertFalse(admits("geology/minerals", "atlas"),
			"a geologist was admitted to the geography row; branches are matched whole, not by prefix "
					+ "of a name");
	}

	/**
	 * The essay weighting, which is why §2.2's instruction set carries the corpus. Ten to one against
	 * the guide on the two-element floor, so most of a world's library is essays by construction.
	 */
	@Test
	void essaysOutweighGuidesTenToOne() {
		FormCandidates candidates =
				FormCandidates.of(KnowledgePool.EMPTY, unremarkable(), List.of());

		Map<Identifier, Integer> drawn = new HashMap<>();
		RandomSource random = RandomSource.create(9);

		for (int draw = 0; draw < 11_000; draw++) {
			drawn.merge(candidates.draw(random), 1, Integer::sum);
		}

		assertEquals(Set.of(GUIDE, ESSAY), drawn.keySet());

		// The band is wide because this is a test of the weighting and not of the RNG: 10/11 of
		// 11,000 is 10,000, and anything near it means weights are applied rather than ignored.
		int essays = drawn.get(ESSAY);
		assertTrue(essays > 9_500 && essays < 10_500,
			essays + " of 11,000 draws were essays; §2.4 weights essay at " + FormCandidates.ESSAY_WEIGHT
					+ " against the guide's " + FormCandidates.WEIGHT);
	}

	/**
	 * The known-forms vector is a gate, not a source of content forms (C1d). DF carries both fields on
	 * one struct — {@code written_content.type}, the 26-value {@code written_content_type} enum that
	 * {@code POEM} is a member of, and {@code written_content.poetic_form}, an id into a separate
	 * registry — so a work in tumbling verse is a poem that references a form, and {@code
	 * tumbling_verse} is never itself a content form.
	 *
	 * <p>The entry going in as itself would put an id no pack ships into {@code WrittenContent.form},
	 * which resolves to nothing and renders as its own path — the exact failure
	 * {@link #everyAdmittedFormIsAShippedFile} exists to catch on every other row.
	 */
	@Test
	void aNonEmptyVectorAdmitsItsOwnTypeAndNotItsOwnEntries() {
		List<Identifier> admitted =
				forms(FormCandidates.of(KnowledgePool.EMPTY, unremarkable(), A_LEARNED_FORM));

		assertEquals(List.of(GUIDE, ESSAY, form("poem")), admitted);
		assertFalse(admitted.contains(A_LEARNED_FORM.getFirst().id()),
			"a poetic form was admitted as a content form of its own; it belongs to a separate "
					+ "registry and no pack ships a content_form file for it");
	}

	/**
	 * <b>Done criterion (C1f).</b> Each of the three is admitted only by its own kind. The vector was
	 * once bare ids, so any non-empty one admitted all three and a dancer was admitted to
	 * {@code poem} — a failure that composes the wrong form rather than none, which is the kind that
	 * ships.
	 */
	@Test
	void eachPerformedTypeIsAdmittedOnlyByItsOwnKind() {
		for (PerformedForm.Kind kind : PerformedForm.Kind.values()) {
			List<Identifier> admitted = forms(FormCandidates.of(KnowledgePool.EMPTY, unremarkable(),
					List.of(new PerformedForm(kind, form("a_learned_" + name(kind))))));

			assertEquals(List.of(GUIDE, ESSAY, kind.type()), admitted,
				kind + " admitted something other than " + kind.type() + " alone; each of §2.4's "
						+ "three types belongs to one registry and a vector says which it learned from");
		}
	}

	/** One of each admits all three, in kind order however the vector was ordered. */
	@Test
	void aVectorOfEveryKindAdmitsTheThreeInKindOrder() {
		List<PerformedForm> backwards = List.of(
				new PerformedForm(PerformedForm.Kind.DANCE, form("a_dance")),
				new PerformedForm(PerformedForm.Kind.MUSICAL, form("a_tune")),
				new PerformedForm(PerformedForm.Kind.POETIC, form("tumbling_verse")));

		assertEquals(List.of(GUIDE, ESSAY, form("poem"), form("musical_composition"),
				form("choreography")),
			forms(FormCandidates.of(KnowledgePool.EMPTY, unremarkable(), backwards)),
			"the three were offered in the order the author happened to learn them in; a draw has to "
					+ "be reproducible from what somebody knows, not from how they got there (§S7.7)");
	}

	/** An empty vector admits none of the three, so the gate is the vector and not the row. */
	@Test
	void anEmptyVectorAdmitsNoPerformedType() {
		List<Identifier> admitted =
				forms(FormCandidates.of(everyBranch(), unremarkable(), List.of()));

		for (Identifier type : FormCandidates.PERFORMED_TYPES) {
			assertFalse(admitted.contains(type),
				type + " was admitted to an author who has learned no performed form; §2.4's last row "
						+ "is gated on a non-empty vector");
		}
	}

	private static Identifier form(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}

	/** A kind as an identifier path can carry it — enum names are upper case and paths are not. */
	private static String name(PerformedForm.Kind kind) {
		return kind.name().toLowerCase(Locale.ROOT);
	}

	/**
	 * The list is built per composition and cached nowhere. Asserted the only way it can be: a
	 * chooser reading a record that has changed answers differently on the next call, with nothing in
	 * between to invalidate.
	 */
	@Test
	void theListIsRebuiltPerComposition() {
		FigureId scholar = FigureId.of(REGION, 11);
		Map<FigureId, KnowledgePool> records = new HashMap<>();
		records.put(scholar, KnowledgePool.EMPTY);

		Forms forms = Forms.of(author -> Optional.ofNullable(records.get(author)));
		Set<Identifier> before = drawMany(forms, scholar);

		records.put(scholar, KnowledgePool.of(List.of(grant("astronomy/cosmology"))));

		Set<Identifier> after = drawMany(forms, scholar);

		assertTrue(after.contains(Identifier.fromNamespaceAndPath("dwarfcraft", "star_chart")),
			"an author who learned astronomy kept writing what they wrote before; the candidate list "
					+ "was cached and went stale, which is invisible because every entry on it is "
					+ "still legal");
		assertTrue(after.containsAll(before), "learning something took a form away");
	}

	/** Whether a pool holding one flag under {@code branch} admits {@code form}. */
	private static boolean admits(String category, String form) {
		return forms(FormCandidates.of(KnowledgePool.of(List.of(grant(category))), unremarkable(),
				List.of())).contains(Identifier.fromNamespaceAndPath("dwarfcraft", form));
	}

	private static Set<Identifier> drawMany(Forms forms, FigureId author) {
		Set<Identifier> drawn = new HashSet<>();
		RandomSource random = RandomSource.create(4);

		for (int draw = 0; draw < 2_000; draw++) {
			drawn.add(forms.form(author, random).orElseThrow());
		}

		return drawn;
	}

	private static List<Identifier> forms(FormCandidates candidates) {
		return candidates.candidates().stream().map(FormCandidates.Candidate::form).toList();
	}

	private static KnowledgeGrant grant(String category) {
		return new KnowledgeGrant(
				new KnowledgeCategory(Identifier.fromNamespaceAndPath("dwarfcraft", category)), 1);
	}

	/**
	 * Somebody below the threshold on every axis, so a test about knowledge is not also a test about
	 * temperament.
	 *
	 * <p>Searched for rather than constructed, because personality is derived from the figure's own
	 * id and has no public constructor (§S8.2) — a hand-assembled one would be a personality the
	 * derivation disagrees with. Roughly one figure in sixty qualifies, and the walk is ordinal-order
	 * so it finds the same one on every run.
	 */
	private static Personality unremarkable() {
		return firstWhere(personality -> {
			for (Facet facet : Facet.values()) {
				if (personality.value(facet) > FormCandidates.FACET_THRESHOLD) {
					return false;
				}
			}

			return true;
		});
	}

	/**
	 * Somebody above the threshold on curiosity and nothing else. Isolates the facet row, which
	 * admits nothing until C1b's census lands — so what this currently proves is that a temperament
	 * adds no form, and it is the fixture the pairing gets tested through afterwards.
	 */
	private static Personality curious() {
		return firstWhere(personality -> {
			for (Facet facet : Facet.values()) {
				boolean above = personality.value(facet) > FormCandidates.FACET_THRESHOLD;

				if (above != (facet == Facet.CURIOSITY)) {
					return false;
				}
			}

			return true;
		});
	}

	private static Personality firstWhere(java.util.function.Predicate<Personality> wanted) {
		for (long ordinal = 0; ordinal < 100_000; ordinal++) {
			Personality personality = Personalities.derive(FigureId.of(REGION, ordinal));

			if (wanted.test(personality)) {
				return personality;
			}
		}

		throw new IllegalStateException("no figure in 100,000 had the temperament this test needs; "
				+ "the derivation or the facet set changed shape");
	}

	private static String read(String path) {
		try {
			return Files.readString(Path.of(path));
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + path, failure);
		}
	}
}
