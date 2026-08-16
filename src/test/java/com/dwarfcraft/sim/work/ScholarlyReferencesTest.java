package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.journal.JournalData;
import com.dwarfcraft.sim.knowledge.KnowledgeCategory;
import com.dwarfcraft.sim.knowledge.KnowledgeFlag;
import com.dwarfcraft.sim.knowledge.KnowledgeFlags;
import com.dwarfcraft.sim.knowledge.KnowledgeGrant;
import com.dwarfcraft.sim.knowledge.KnowledgePool;
import com.dwarfcraft.sim.knowledge.KnowledgePoolData;
import com.dwarfcraft.sim.knowledge.ShippedKnowledge;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * C3's scholarly engine: what a scholar writes about, and the fact a reader comes away with.
 *
 * <p>C3's done criterion is {@link #aScholarlyWorksSubjectIsAFlagAndReadingItGrantsThatFlag}, which
 * runs the whole path — compose through {@link RegionLibrary}, read through {@link Reading} — because
 * the thing that had been missing since 0.6.0 was not the grant mechanism but a producer for it.
 * Every flag comes off the shipped tree, for the reason the reading tests do it: a rule proved
 * against a hand-built table is a rule that holds in a world the shipped data does not describe.
 */
class ScholarlyReferencesTest {
	private static final KnowledgeFlags FLAGS = ShippedKnowledge.load();
	private static final ContentForms FORMS = ShippedContentForms.load();

	private static final RegionId REGION = RegionId.of(0xC3L, 3, 1);

	private static final FigureId ASTRONOMER = FigureId.of(REGION, 1);
	private static final FigureId A_STRANGER = FigureId.of(REGION, 2);
	private static final FigureId A_READER = FigureId.of(REGION, 3);

	private static final SiteId HOME = SiteId.of(REGION, 0);

	/** Admitted by the astronomy branch and by nothing else (§2.4). */
	private static final Identifier STAR_CHART = form("star_chart");

	/** Admitted unconditionally, so no discipline is implied by writing one. */
	private static final Identifier ESSAY = FormCandidates.ESSAY;

	private static final KnowledgeFlag PRECESSION =
			flag("dwarfcraft:astronomy/celestial_motion/precession");
	private static final KnowledgeFlag LUNAR_PHASES =
			flag("dwarfcraft:astronomy/celestial_motion/lunar_phases");
	private static final KnowledgeFlag BONE_SETTING =
			flag("dwarfcraft:medicine/surgery/bone_setting");

	/** One fact under each remaining branch of §2.4's table, so every row of it can narrow. */
	private static final KnowledgeFlag ERA_RECKONING =
			flag("dwarfcraft:history/chronology/era_reckoning");
	private static final KnowledgeFlag LANDMARK_BEARING =
			flag("dwarfcraft:geography/cartography/landmark_bearing");
	private static final KnowledgeFlag SYLLOGISM = flag("dwarfcraft:philosophy/logic/syllogism");

	/** Everything a star chart may be about, for an author who knows exactly these two of it. */
	private static final Set<ReferenceTarget> ASTRONOMY =
			Set.of(ReferenceTarget.of(PRECESSION), ReferenceTarget.of(LUNAR_PHASES));

	/**
	 * <b>Done criterion.</b> A scholar writes a star chart; its {@code refs[0]} points at a flag he
	 * holds, and a reader of it comes away holding exactly that flag and nothing else.
	 *
	 * <p>Composed and read through the shipped path rather than assembled here: §2.5's grant mechanism
	 * has been built and unreachable since 0.6.0 because nothing in production constructed a
	 * {@link ContentReference} carrying a payload, so a test that built one itself would assert the
	 * half that already worked.
	 */
	@Test
	void aScholarlyWorksSubjectIsAFlagAndReadingItGrantsThatFlag() {
		WrittenContent work = compose(STAR_CHART, knowing(PRECESSION), RandomSource.create(1));

		ContentReference subject = work.refs().getFirst();

		assertEquals(ReferenceRole.SUBJECT, subject.role());
		assertEquals(ReferenceTarget.of(PRECESSION), subject.target(),
				"the subject did not resolve to a knowledge flag; a work that points at anything else "
						+ "cannot be the carrier of a specific fact (§2.5)");

		KnowledgePoolData pools = new KnowledgePoolData();
		Reading.read(A_READER, work, FORMS, pools, new ReadershipData(), new JournalData());

		assertEquals(List.of(PRECESSION), pools.pool(A_READER).flags(FLAGS),
				"reading the work taught something other than what it was about. The payload rides the "
						+ "reference and the role gate is what admits it — no form, and no second rule");
	}

	/**
	 * The discipline is the form's own (§2.4). A scholar who knows astronomy and medicine writing a
	 * star chart writes about the stars, on every stream — the coupling read backwards, since the form
	 * is drawn first in this build.
	 */
	@Test
	void theDisciplineIsTheOneTheFormWasDerivedFrom() {
		References scholarly = scholarly(knowing(PRECESSION, LUNAR_PHASES, BONE_SETTING));
		RandomSource random = RandomSource.create(0xC3);
		Set<ReferenceTarget> seen = new HashSet<>();

		for (int draw = 0; draw < 200; draw++) {
			ReferenceTarget subject = scholarly.about(ASTRONOMER, STAR_CHART, random)
					.getFirst().target();

			assertTrue(ASTRONOMY.contains(subject),
					"a star chart was about " + subject + "; §2.4 derives the form from the "
							+ "discipline, so a form one branch admits is a work about that branch");
			seen.add(subject);
		}

		assertEquals(ASTRONOMY, seen, "the draw within the branch never reached one of its facts");
	}

	/**
	 * And a form no branch admits implies no discipline, so the whole pool is eligible. An essay is
	 * admitted unconditionally — it is what an author writes when nothing about what they know chose
	 * for them — and narrowing it to nothing would make every unconditional form a work about nothing.
	 */
	@Test
	void aFormNoBranchAdmitsDrawsFromEverythingKnown() {
		References scholarly = scholarly(knowing(PRECESSION, BONE_SETTING));
		RandomSource random = RandomSource.create(0xC3);
		Set<ReferenceTarget> seen = new HashSet<>();

		for (int draw = 0; draw < 200; draw++) {
			seen.add(scholarly.about(ASTRONOMER, ESSAY, random).getFirst().target());
		}

		assertEquals(Set.of(ReferenceTarget.of(PRECESSION), ReferenceTarget.of(BONE_SETTING)), seen,
				"an essay was confined to one branch, or reached outside the author's own pool");
	}

	/**
	 * <b>And it fires for those forms only (C3b).</b> Over every shipped form, against a scholar
	 * holding one fact under each branch of §2.4's table and one under a branch no row names: a form
	 * some branch admits reaches that branch's facts and no others, and the whole pool is eligible
	 * exactly when {@link FormCandidates#branchesAdmitting} is empty.
	 *
	 * <p>The eligible set is <em>derived</em> from {@code branchesAdmitting} rather than listed here,
	 * because the set of forms no branch admits is not fixed: it is the seed, the still-empty facet
	 * row and the performed types today, and C1b's census moves six forms out of it by filling
	 * {@code BY_FACET}. A listed expectation would pass unchanged the day those six stop drawing from
	 * everything — the fallback would widen past its own rule and nothing would say so. Note that six
	 * of those forms would then be admitted by a facet and still by no branch, so they stay in the
	 * fallback; what this holds is that the fallback tracks the table rather than a snapshot of it.
	 */
	@Test
	void theWholePoolFallbackFiresOnlyForFormsNoBranchAdmits() {
		KnowledgePool pool =
				knowing(ERA_RECKONING, PRECESSION, LANDMARK_BEARING, SYLLOGISM, BONE_SETTING);
		References scholarly = scholarly(pool);

		// One stream across every form: 26 fresh ones would sample the seeding, not the draw.
		RandomSource random = RandomSource.create(0xC3);

		for (Identifier form : ShippedContentForms.load().ids()) {
			List<Identifier> branches = FormCandidates.branchesAdmitting(form);
			Set<ReferenceTarget> eligible = eligible(pool, branches);
			Set<ReferenceTarget> seen = new HashSet<>();

			for (int draw = 0; draw < 200; draw++) {
				scholarly.about(ASTRONOMER, form, random).forEach(ref -> seen.add(ref.target()));
			}

			assertEquals(eligible, seen, branches.isEmpty()
					? form + " is admitted by no branch, so it implies no discipline and the whole pool "
							+ "is eligible — a narrowed answer here is the fallback reading a rule the "
							+ "table does not state"
					: form + " is admitted by " + branches + " and was written about something else, or "
							+ "never reached one of those branches' facts; §2.4 derives the form from the "
							+ "discipline and this is that read backwards");
		}
	}

	/**
	 * What a work admitted by {@code branches} may be about, given {@code pool}: the facts under those
	 * branches, or every fact held when no branch admits the form.
	 */
	private static Set<ReferenceTarget> eligible(KnowledgePool pool, List<Identifier> branches) {
		Set<ReferenceTarget> eligible = new HashSet<>();

		for (KnowledgeFlag held : pool.flags(FLAGS)) {
			if (branches.isEmpty() || branches.stream()
					.anyMatch(branch -> FormCandidates.under(held.category(), branch))) {
				eligible.add(ReferenceTarget.of(held));
			}
		}

		return eligible;
	}

	/**
	 * The discipline draw comes before the flag draw and both are uniform, which is DF's shape: a
	 * scholar with one fact of surgery and two of astronomy writes about the surgery half the time,
	 * because the field is picked first. A flat draw over every bit held is a different rule.
	 */
	@Test
	void theFieldIsPickedBeforeTheFactWithinIt() {
		References scholarly = scholarly(knowing(PRECESSION, LUNAR_PHASES, BONE_SETTING));

		// One stream across the run rather than 600 fresh ones: consecutive seeds are not a sample of
		// anything, and a proportion read off them measures the seeding rather than the draw.
		RandomSource random = RandomSource.create(0xC3);
		int surgery = 0;

		for (int draw = 0; draw < 600; draw++) {
			if (scholarly.about(ASTRONOMER, ESSAY, random).getFirst().target()
					.equals(ReferenceTarget.of(BONE_SETTING))) {
				surgery++;
			}
		}

		assertTrue(surgery > 200 && surgery < 400,
				"the one surgical fact came up " + surgery + " times in 600; two branches drawn "
						+ "uniformly puts it near 300, and a flat draw over the three flags held would "
						+ "put it near 200");
	}

	/** Same author, same knowledge, same seed, same fact — the property every drawn seam has (§S7.7). */
	@Test
	void theSameAuthorOnTheSameStreamWritesAboutTheSameFact() {
		References scholarly = scholarly(knowing(PRECESSION, LUNAR_PHASES, BONE_SETTING));

		assertEquals(subject(scholarly, ESSAY, 12), subject(scholarly, ESSAY, 12));
	}

	/**
	 * An author the world holds no record for writes about nothing — the same absence {@link Forms}
	 * refuses on, asked of the same seam, and not refused a second time here.
	 */
	@Test
	void anAuthorWithNoKnowledgeRecordWritesAboutNothing() {
		References scholarly = References.scholarly(author -> Optional.empty(), FLAGS);

		assertEquals(List.of(), scholarly.about(A_STRANGER, ESSAY, RandomSource.create(1)));
	}

	/** As does one who has a record and has learned nothing. Not a refusal: an untitled work (§2.2). */
	@Test
	void anAuthorWhoKnowsNothingWritesAboutNothing() {
		assertEquals(List.of(),
				scholarly(KnowledgePool.EMPTY).about(ASTRONOMER, ESSAY, RandomSource.create(1)));
	}

	/**
	 * A scholar who knows plenty and nothing of the form's own branch writes about nothing rather than
	 * about the nearest thing he does know. That empty answer is what lets this engine sit beside the
	 * narrative one instead of inside it (§2.4).
	 */
	@Test
	void aFormWhoseBranchTheAuthorKnowsNothingOfSelectsNothing() {
		assertEquals(List.of(),
				scholarly(knowing(BONE_SETTING)).about(ASTRONOMER, STAR_CHART, RandomSource.create(1)),
				"a surgeon wrote a star chart about surgery");
	}

	/**
	 * A bit whose flag a pack has since dropped is not a subject. Holding it is ordinary — bits
	 * outlive the files that name them (§2.5) — but a work about one would point at a token nothing
	 * declares, which is a placeholder reference arriving through the tree rather than the composer.
	 */
	@Test
	void aBitTheTreeNoLongerDeclaresIsNeverTheSubject() {
		KnowledgePool forgotten = forgottenBit();

		assertTrue(forgotten.flags(FLAGS).isEmpty(), "the fixture stopped naming a dropped bit");
		assertEquals(List.of(), scholarly(forgotten).about(ASTRONOMER, STAR_CHART,
				RandomSource.create(1)));
	}

	/**
	 * <b>Done criterion (C3c).</b> Every one of the four empty answers above, asserted again against
	 * the stream rather than the answer: an engine that answers nothing has drawn nothing.
	 *
	 * <p>This engine draws where the narrative one does not, so it is the one that could spend
	 * randomness on a composition it then declines to describe. Nothing here has to be wrong for that
	 * to be a defect — the draw would be discarded and the answer would still be empty — but every
	 * later draw in the composition shifts by one, so a world diverges on <em>which engine was
	 * asked</em> rather than on what either produced. That is invisible to every counting test, since
	 * no total moves: the same authors compose the same number of works, about the same nothing, in
	 * different forms. Wiring both engines together (§2.4) is what would expose it, and by then the
	 * shift is a property of the wiring order.
	 *
	 * <p>The bar is stricter than "narrows before it draws". The order the engine happens to use today
	 * — resolve the record, narrow the branches, then draw — satisfies it, and so would any other order
	 * that pushes its draws past the last place it can answer empty. What is asserted is the property,
	 * not the sequence.
	 */
	@Test
	void anEmptyAnswerSpendsNoRandomness() {
		assertAnswersEmptyWithoutDrawing(References.scholarly(author -> Optional.empty(), FLAGS),
				A_STRANGER, ESSAY, "an author the world holds no record for");

		assertAnswersEmptyWithoutDrawing(scholarly(KnowledgePool.EMPTY), ASTRONOMER, ESSAY,
				"an author who has learned nothing");

		assertAnswersEmptyWithoutDrawing(scholarly(knowing(BONE_SETTING)), ASTRONOMER, STAR_CHART,
				"a surgeon handed a star chart, who knows nothing of its branch");

		assertAnswersEmptyWithoutDrawing(scholarly(forgottenBit()), ASTRONOMER, STAR_CHART,
				"an author holding only a bit the tree no longer declares");
	}

	/**
	 * That {@code engine} answers nothing for {@code author} writing {@code form}, and that it did so
	 * without taking a draw.
	 *
	 * <p>Two streams from one seed, one handed over and one never seen. A draw taken and discarded
	 * still advances the stream it came from, so the two disagreeing on their next value is the same
	 * statement as randomness having been spent — which is why the probe is read after the call and
	 * not counted during it.
	 */
	private static void assertAnswersEmptyWithoutDrawing(References engine, FigureId author,
			Identifier form, String who) {
		RandomSource handed = RandomSource.create(0xC3C);
		RandomSource untouched = RandomSource.create(0xC3C);

		assertEquals(List.of(), engine.about(author, form, handed),
				who + " wrote about something; this asserts the empty path and the fixture no longer "
						+ "reaches it");

		assertEquals(untouched.nextInt(1_000_000), handed.nextInt(1_000_000),
				who + " consumed a draw and answered empty. Every later draw in the composition just "
						+ "shifted, so the world now diverges on which engine was asked rather than on "
						+ "what it produced — and no count moves to say so (C3c)");
	}

	/** A pool holding one bit under a real branch that no shipped flag claims (§2.5). */
	private static KnowledgePool forgottenBit() {
		return KnowledgePool.EMPTY.with(new KnowledgeGrant(
				new KnowledgeCategory(Identifier.parse("dwarfcraft:astronomy/celestial_motion")),
				1 << (KnowledgeCategory.CAPACITY - 1)));
	}

	/** The payload is the one fact asserted, never the branch the author happens to know of it. */
	@Test
	void theWorkTeachesTheOneFactItIsAboutAndNotItsAuthorsEducation() {
		References scholarly = scholarly(knowing(PRECESSION, LUNAR_PHASES));

		for (int seed = 0; seed < 32; seed++) {
			ContentReference subject = scholarly
					.about(ASTRONOMER, STAR_CHART, RandomSource.create(seed)).getFirst();

			KnowledgeGrant taught = subject.taught().orElseThrow();

			assertEquals(1, taught.size(), "a star chart taught its author's whole education");
			assertEquals(List.of(FLAGS.flag(((ReferenceTarget.OfTopic) subject.target()).token())
					.orElseThrow()), FLAGS.granted(taught),
					"the work taught a fact other than the one it is about");
		}
	}

	/** Nobody's cast is harvested: a fact has no participants, so a scholarly work is one reference. */
	@Test
	void aScholarlyWorkCarriesTheSubjectAndNothingElse() {
		assertEquals(1, scholarly(knowing(PRECESSION))
				.about(ASTRONOMER, STAR_CHART, RandomSource.create(1)).size());
	}

	private static WrittenContent compose(Identifier form, KnowledgePool knowledge,
			RandomSource random) {
		long[] ordinals = {0};

		RegionLibrary library = new RegionLibrary(
				() -> Optional.of(WorkId.of(REGION, ordinals[0]++)),
				RegionLibrary.ObjectIds.none(), Titles.untitled(), Judge.rolled(), (author, stream) -> Optional.of(form),
				scholarly(knowledge));

		WrittenContent work = library.compose(ASTRONOMER, 0, HOME, 250, random).orElseThrow();

		assertFalse(work.refs().isEmpty(), "the composition produced a work about nothing");
		return work;
	}

	private static ReferenceTarget subject(References scholarly, Identifier form, int seed) {
		return scholarly.about(ASTRONOMER, form, RandomSource.create(seed)).getFirst().target();
	}

	/** The engine over a world where the astronomer has {@code knowledge} and nobody else exists. */
	private static References scholarly(KnowledgePool knowledge) {
		return References.scholarly(
				author -> author.equals(ASTRONOMER) ? Optional.of(knowledge) : Optional.empty(),
				FLAGS);
	}

	private static KnowledgePool knowing(KnowledgeFlag... flags) {
		List<KnowledgeGrant> grants = new ArrayList<>(flags.length);

		for (KnowledgeFlag flag : flags) {
			grants.add(flag.grant());
		}

		return KnowledgePool.of(grants);
	}

	private static KnowledgeFlag flag(String id) {
		return FLAGS.flag(Identifier.parse(id)).orElseThrow();
	}

	private static Identifier form(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
