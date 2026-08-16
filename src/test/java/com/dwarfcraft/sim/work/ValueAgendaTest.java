package com.dwarfcraft.sim.work;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import com.dwarfcraft.sim.ethics.ShippedRegistries;
import com.dwarfcraft.sim.harness.TestPacks;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.knowledge.KnowledgeCategory;
import com.dwarfcraft.sim.knowledge.KnowledgeGrant;
import com.dwarfcraft.sim.knowledge.KnowledgePool;
import com.dwarfcraft.sim.title.TitleTuple;
import com.dwarfcraft.sim.value.ValueProfile;
import com.dwarfcraft.sim.value.ValueStrength;
import com.dwarfcraft.sim.value.ValueTier;
import com.dwarfcraft.sim.value.Values;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * C4's done-criteria: two authors on one subject can argue differently, and a form outside §2.4's
 * 11 never carries an agenda at all.
 *
 * <p><b>Driven over a pack, not over the shipped forms.</b> The mechanism is a property of the row
 * and not of who happens to declare it, and a fixture reading eleven shipped files would re-assert
 * the census instead of the machine — it would go red for a form moving in or out of DF's mask,
 * which is not this file's claim. The pack declares two forms, one that argues and one that does
 * not, so both halves of the row are live against each other.
 *
 * <p>{@code ContentFormLoaderTest.theShippedFormsThatArgueAreDfsEleven} is what pins the membership.
 * This file holds the machine.
 */
class ValueAgendaTest {
	private static final Values VALUES = ShippedRegistries.values();

	/** The pack's arguing form. Its id is a pack's to choose; nothing in Java names one. */
	private static final Identifier ARGUES = id("dwarfcraft:polemic");

	/** And one that does not, so "never carries one" is asserted against a live neighbour. */
	private static final Identifier ARGUES_NOT = id("dwarfcraft:ledger_entry");

	/**
	 * One bit of one branch: the least a pool can hold and still be a pool. Which branch is
	 * immaterial — the gate asks whether anything was studied, not what (C4c).
	 */
	private static final KnowledgePool STUDIED = KnowledgePool.of(List.of(new KnowledgeGrant(
			new KnowledgeCategory(id("dwarfcraft:philosophy/metaphysics")), 1)));

	private static final RegionId REGION = RegionId.of(0xC4L, 3, 1);

	private static final SiteId HOME = SiteId.of(REGION, 0);

	/** Named authors, so that two names are two figures and one name is always the same one. */
	private static final Map<String, FigureId> FIGURES = new LinkedHashMap<>();

	/**
	 * <b>C4's census, closed by data (C4b).</b> §2.4 recorded that an even coin adds a values agenda
	 * for 11 of the 26 forms and not which 11. The membership is a 26-bit mask DF's composer tests
	 * against the drawn form, and the mask holds exactly eleven bits — so the count §2.4 carried is
	 * confirmed by the same read that produced the membership rather than assumed by it.
	 *
	 * <p>The count and not the ids, here: this file holds the machine, and what the machine needs is
	 * that some shipped form reaches it. Which eleven is a statement about shipped data and is
	 * asserted where the rest of the shipped rows are, in {@code
	 * ContentFormLoaderTest.theShippedFormsThatArgueAreDfsEleven}.
	 */
	@Test
	void theElevenArguingFormsAreCensused() {
		ContentForms forms = ShippedContentForms.load();

		assertEquals(11, forms.all().stream().filter(ContentForm::carriesValuesAgenda).count(),
				"§2.4's count no longer matches the shipped rows. Eleven is DF's, not a target: it "
						+ "is the population count of the form mask at 0xa962e1 in dwarfort");
	}

	/**
	 * <b>Done criterion.</b> Two authors writing on one subject produce works whose agenda
	 * references differ.
	 *
	 * <p>Asserted through the composition path rather than against the seam, because the claim is
	 * about works and not about a draw: what §2.4 buys is that two books on one subject argue
	 * differently, and a test of {@link Agendas#agenda} alone would pass against a mechanism nothing
	 * had wired in.
	 *
	 * <p>The subject is held fixed — both libraries compose about nothing — so the only thing that
	 * can vary between the two sets of references is the agenda. The authors differ in their
	 * profiles and in nothing else.
	 */
	@Test
	void twoAuthorsOnOneSubjectArgueDifferently(@TempDir Path pack) throws IOException {
		ContentForms forms = formsDeclaring(pack);

		FigureId lawful = figure("lawful");
		FigureId defiant = figure("defiant");

		Agendas agendas = agendas(forms, profiles(Map.of(
				lawful, personal(Map.of(value("law"), ValueStrength.MAX)),
				defiant, personal(Map.of(value("independence"), ValueStrength.MAX)))));

		Set<ContentReference> argued = new HashSet<>();

		// Over a spread of streams because the coin is even: a single seed proves one author argued,
		// and what is being asserted is that the two can differ at all.
		for (int seed = 0; seed < 32; seed++) {
			argued.addAll(agendasOf(compose(forms, agendas, lawful, ARGUES, seed)));
			argued.addAll(agendasOf(compose(forms, agendas, defiant, ARGUES, seed)));
		}

		assertEquals(Set.of(
				new ContentReference(topic("law"), ReferenceRole.VALUE_AGENDA),
				new ContentReference(topic("independence"), ReferenceRole.VALUE_AGENDA)),
				argued,
				"two authors of one form composing about one subject argued the same thing, or "
						+ "nothing at all. The agenda is the one place the composer reads the author "
						+ "as a person (§2.4), and if it does not vary with the person it is a "
						+ "constant with extra steps");
	}

	/**
	 * <b>Done criterion.</b> A form outside the 11 never carries an agenda.
	 *
	 * <p>Never, not rarely: the form's row is asked before the coin, so this is exhaustive over a
	 * spread of streams for an author who would certainly argue in the other form. The second half
	 * is what makes the first mean anything — a fixture where nobody argues anywhere would pass the
	 * negative and prove nothing.
	 */
	@Test
	void aFormOutsideTheElevenNeverArgues(@TempDir Path pack) throws IOException {
		ContentForms forms = formsDeclaring(pack);
		FigureId author = figure("zealot");

		Agendas agendas = agendas(forms,
				profiles(Map.of(author, personal(Map.of(value("law"), ValueStrength.MAX)))));

		boolean arguedSomewhere = false;

		for (int seed = 0; seed < 64; seed++) {
			assertEquals(List.of(), agendasOf(compose(forms, agendas, author, ARGUES_NOT, seed)),
					"a form that does not declare a values agenda carried one. Whether a work argues "
							+ "is the form's own row (§2.4), and a composer that argues anyway has "
							+ "made the row decorative");

			assertEquals(List.of(), agendasOf(compose(forms, agendas, author, id("dwarfcraft:saga"),
					seed)), "a form no pack declares carried an agenda; the absence of a row is not "
							+ "a row saying yes");

			arguedSomewhere |= !agendasOf(compose(forms, agendas, author, ARGUES, seed)).isEmpty();
		}

		assertTrue(arguedSomewhere, "nobody argued anywhere, so the negative above is vacuous");
	}

	/**
	 * The coin is even and it is the only thing between an eligible author and an agenda. Both
	 * outcomes have to occur, or the row would be a certainty wearing a coin's clothes.
	 *
	 * <p>Over one stream advanced 400 times rather than 400 fresh streams. A run of freshly seeded
	 * sources is not a sample of anything — {@code RandomSource.create(n)} for consecutive {@code n}
	 * agrees with itself on its first bit — and a composition's stream is the region's own, already
	 * advanced by every year before this one.
	 */
	@Test
	void anEvenCoinDecidesWhetherAnEligibleAuthorArgues(@TempDir Path pack) throws IOException {
		ContentForms forms = formsDeclaring(pack);
		FigureId author = figure("essayist");

		Agendas agendas = agendas(forms,
				profiles(Map.of(author, personal(Map.of(value("truth"), 30)))));

		RandomSource random = RandomSource.create(0xC4);
		int argued = 0;

		for (int composition = 0; composition < 400; composition++) {
			if (agendas.agenda(author, ARGUES, random).isPresent()) {
				argued++;
			}
		}

		assertTrue(argued > 140 && argued < 260,
				"an even coin produced " + argued + " agendas in 400 compositions; a row that always "
						+ "fires or never fires makes the form a tell (§2.4)");
	}

	/**
	 * Best-of-three on <em>absolute</em> strength (§2.4). A value held at the bottom of the scale is
	 * a conviction as much as one held at the top, and the reference records the type rather than
	 * the strength — so an author who despises tradition writes about tradition.
	 *
	 * <p>Asserted against a two-value profile whose fierce position is negative and whose other is
	 * mild. A maximum over the <em>signed</em> strength would name tradition zero times out of the
	 * lot; the absolute one names it whenever it is drawn at all, which is seven compositions in
	 * eight.
	 */
	@Test
	void theStrongestValueIsTheFurthestFromIndifferenceInEitherDirection(@TempDir Path pack)
			throws IOException {
		ContentForms forms = formsDeclaring(pack);
		FigureId author = figure("iconoclast");

		Agendas agendas = agendas(forms, profiles(Map.of(author, personal(Map.of(
				value("tradition"), ValueStrength.MIN,
				value("law"), 4)))));

		RandomSource random = RandomSource.create(0xC4);
		int despised = 0;
		int mild = 0;

		for (int composition = 0; composition < 400; composition++) {
			Optional<ContentReference> agenda = agendas.agenda(author, ARGUES, random);

			if (agenda.isEmpty()) {
				continue;
			}

			if (agenda.get().target().equals(topic("tradition"))) {
				despised++;
			} else {
				mild++;
			}
		}

		assertTrue(despised > 0, "an author's fiercest position was never once argued because it is "
				+ "a negative one. Best-of-three is on absolute strength (§2.4): what someone hates "
				+ "is as much a thing to write a book about as what they revere");
		assertTrue(despised > mild * 3, "the fierce position was argued " + despised + " times "
				+ "against " + mild + " for the mild one; three draws over two values should name "
				+ "the fierce one seven times in eight");
	}

	/**
	 * Best-of-three is a bias and not a maximum. An author writes mostly about what they care most
	 * about and occasionally about something else — a straight maximum would make every work by one
	 * author argue the same value forever, which is the failure this draw exists to avoid.
	 */
	@Test
	void bestOfThreeLeavesTheTailReachable(@TempDir Path pack) throws IOException {
		ContentForms forms = formsDeclaring(pack);
		FigureId author = figure("moderate");

		Agendas agendas = agendas(forms, profiles(Map.of(author, personal(Map.of(
				value("law"), 40,
				value("truth"), 30,
				value("family"), 20,
				value("commerce"), 10)))));

		Map<ContentReference, Integer> argued = new LinkedHashMap<>();

		for (int seed = 0; seed < 600; seed++) {
			agendas.agenda(author, ARGUES, RandomSource.create(seed))
					.ifPresent(agenda -> argued.merge(agenda, 1, Integer::sum));
		}

		ContentReference strongest = new ContentReference(topic("law"), ReferenceRole.VALUE_AGENDA);

		assertTrue(argued.size() > 1, "every work by one author argued the same value; best-of-three "
				+ "is meant to bias toward conviction, not to collapse onto it");
		assertTrue(argued.get(strongest) > argued.values().stream().mapToInt(Integer::intValue).sum() / 2,
				"the author's fiercest value was argued in a minority of their works; three draws "
						+ "should bias toward it");
	}

	/**
	 * The seam is fed the composition's own stream, so the same author writing the same work in the
	 * same year argues the same value in every process (§S7.7).
	 */
	@Test
	void theSameStreamArguesTheSameValue(@TempDir Path pack) throws IOException {
		ContentForms forms = formsDeclaring(pack);
		FigureId author = figure("scribe");

		Agendas agendas = agendas(forms, profiles(Map.of(author, personal(Map.of(
				value("law"), 40, value("truth"), 30, value("family"), 20)))));

		for (int seed = 0; seed < 64; seed++) {
			assertEquals(agendas.agenda(author, ARGUES, RandomSource.create(seed)),
					agendas.agenda(author, ARGUES, RandomSource.create(seed)),
					"two runs of one stream argued differently");
		}
	}

	/**
	 * An author nobody holds a profile for, and one who holds nothing of their own, both write works
	 * that argue nothing. Neither is a refusal: the composition happens and the work exists.
	 */
	@Test
	void anAuthorWithNothingOfTheirOwnArguesNothingAndStillWrites(@TempDir Path pack)
			throws IOException {
		ContentForms forms = formsDeclaring(pack);

		FigureId unknown = figure("unknown");
		FigureId ordinary = figure("ordinary");

		Agendas agendas = agendas(forms,
				profiles(Map.of(ordinary, ValueProfile.empty(ValueTier.PERSONAL))));

		for (FigureId author : List.of(unknown, ordinary)) {
			for (int seed = 0; seed < 32; seed++) {
				WrittenContent work = compose(forms, agendas, author, ARGUES, seed);

				assertEquals(List.of(), agendasOf(work),
						author.display() + " argued a value they do not hold");
				assertEquals(HOME, work.composedAt(), "the composition was refused rather than "
						+ "written; nothing about values refuses (§2.4)");
			}
		}
	}

	/**
	 * <b>C4c's done criterion, the half the missing census does not block.</b> An author who has
	 * studied nothing never argues — not rarely, never — and an author who has studied anything at
	 * all can.
	 *
	 * <p>Three records against one profile, so the only thing varying is the knowledge: a figure the
	 * scope has no record for, a figure whose record is empty, and a figure who holds one bit. The
	 * first two are one state here and a refusal in {@link Forms}, which is why both are asserted
	 * rather than one standing for the other.
	 *
	 * <p>Exhaustive over a spread of streams, since the gate is asked before the coin. The scholar is
	 * what makes the negatives mean anything — a fixture where nobody argues would pass them and
	 * prove nothing.
	 */
	@Test
	void anAuthorWhoHasStudiedNothingNeverArgues(@TempDir Path pack) throws IOException {
		ContentForms forms = formsDeclaring(pack);
		FigureId author = figure("autodidact");

		Agendas.Profiles convictions =
				profiles(Map.of(author, personal(Map.of(value("law"), ValueStrength.MAX))));

		Agendas unrecorded = Agendas.of(forms, VALUES, convictions, who -> Optional.empty());
		Agendas unlearned = Agendas.of(forms, VALUES, convictions,
				who -> Optional.of(KnowledgePool.EMPTY));
		Agendas scholar = Agendas.of(forms, VALUES, convictions, who -> Optional.of(STUDIED));

		boolean arguedSomewhere = false;

		for (int seed = 0; seed < 64; seed++) {
			assertEquals(List.of(), agendasOf(compose(forms, unrecorded, author, ARGUES, seed)),
					"an author the scope holds no knowledge record for argued a value. Arguing is "
							+ "what a scholar does with what they studied (§2.4, C4c), and somebody "
							+ "with no record has studied nothing");

			assertEquals(List.of(), agendasOf(compose(forms, unlearned, author, ARGUES, seed)),
					"an author who has learned nothing argued a value. An empty pool is not a "
							+ "missing one, but for this gate they are the same answer");

			arguedSomewhere |= !agendasOf(compose(forms, scholar, author, ARGUES, seed)).isEmpty();
		}

		assertTrue(arguedSomewhere, "the scholar never argued either, so the negatives above are "
				+ "vacuous — the gate may be refusing everyone");
	}

	/**
	 * <b>Red on purpose (C4c).</b> DF derives one boolean per value from the author's
	 * {@code scholar_knowledgest} and runs its best-of-three over those alone, so what somebody
	 * argues is bounded by what they studied. Which knowledge admits which value has never been read
	 * out of the binary — the research names the block that builds the booleans and not the rule —
	 * and an invented pairing would be wrong data in every generated world, which is why
	 * {@code FormCandidates.BY_FACET} ships empty rather than guessed (C1b).
	 *
	 * <p>So the tournament still draws over the author's whole personal profile, and this fails until
	 * the census lands: a gap nothing fails on is the gap an invented pairing had. The boundary of
	 * the rule is mapping-independent and is already adopted, which is what
	 * {@link #anAuthorWhoHasStudiedNothingNeverArgues} holds.
	 *
	 * <p>Delete this in the commit that lands the derivation;
	 * {@link #aScholarArguesOnlyWhatTheirStudiesAdmit} is what should replace it.
	 */
	@Test
	void theKnowledgeToValueDerivationIsCensused() {
		fail("C4c: no censused knowledge->value pairing exists, so a scholar's agenda tournament "
				+ "draws over their whole value profile rather than the part their studies admit. "
				+ "Read the 33-boolean expansion out of DF's composer at 0xa9584d-0xa95be4, filter "
				+ "ValueAgenda.held() by it, then replace this test with "
				+ "aScholarArguesOnlyWhatTheirStudiesAdmit");
	}

	/**
	 * What holds the pairing honest once it exists: two scholars with one value profile and
	 * different studies argue different things, which is the whole point of filtering by knowledge.
	 * Disabled whole while {@link #theKnowledgeToValueDerivationIsCensused} carries the debt.
	 */
	@Test
	@Disabled("C4c: enable with the censused knowledge->value pairing")
	void aScholarArguesOnlyWhatTheirStudiesAdmit() {
		fail("C4c: write this against the censused pairing — one profile, two knowledge pools, two "
				+ "disjoint sets of argued values");
	}

	/**
	 * The agenda is appended and never prepended, and the title never sees it (§2.4).
	 *
	 * <p>Both halves of one rule. {@code refs[0]} is the subject, and §2.2 generates a title from the
	 * chosen reference — so a work with no subject and an agenda must stay untitled rather than
	 * acquiring a real title from what it argues.
	 */
	@Test
	void theTitleIsGeneratedFromTheSubjectAndNeverFromTheAgenda(@TempDir Path pack)
			throws IOException {
		ContentForms forms = formsDeclaring(pack);
		FigureId author = figure("polemicist");

		Agendas agendas = agendas(forms,
				profiles(Map.of(author, personal(Map.of(value("law"), ValueStrength.MAX)))));

		List<List<ContentReference>> seenByTheTitle = new ArrayList<>();
		boolean arguedSomewhere = false;

		for (int seed = 0; seed < 32; seed++) {
			long[] ordinals = {0};
			RegionLibrary library = new RegionLibrary(
					() -> Optional.of(WorkId.of(REGION, ordinals[0]++)),
					RegionLibrary.ObjectIds.none(),
					(form, about, year, random) -> {
						seenByTheTitle.add(about);
						return Optional.<TitleTuple>empty();
					},
					Judge.rolled(), (who, rng) -> Optional.of(ARGUES), References.none(), agendas);

			WrittenContent work = library.compose(author, 0, HOME, 412, RandomSource.create(seed))
					.orElseThrow();

			assertEquals(List.of(), seenByTheTitle.getLast(),
					"the title seam was handed the agenda. A work with no subject has no real title "
							+ "to generate (§2.2), and titling one from what it argues would give it "
							+ "one anyway");

			if (!work.refs().isEmpty()) {
				arguedSomewhere = true;

				assertEquals(ReferenceRole.VALUE_AGENDA, work.refs().getFirst().role(),
						"this fixture composes about nothing, so any reference on the work is the "
								+ "agenda");
				assertEquals(1, work.refs().size(), "the agenda added more than one reference");
			}

			seenByTheTitle.clear();
		}

		assertTrue(arguedSomewhere, "nobody argued, so nothing above was checked");
	}

	/** An agenda asserts a value and teaches no fact: there is no knowledge flag for duty (§2.5). */
	@Test
	void anAgendaCarriesNoKnowledgePayload(@TempDir Path pack) throws IOException {
		ContentForms forms = formsDeclaring(pack);
		FigureId author = figure("moralist");

		Agendas agendas = agendas(forms,
				profiles(Map.of(author, personal(Map.of(value("law"), ValueStrength.MAX)))));

		ContentReference agenda = firstAgenda(agendas, author);

		assertTrue(agenda.role().grantsKnowledge(), "a work argues what it asserts, so the role must "
				+ "be one that grants (§2.5)");
		assertTrue(agenda.taught().isEmpty(), "an agenda taught a fact. Arguing for duty is not "
				+ "knowing something about duty, and there is no flag for it to grant");
		assertTrue(agenda.target() instanceof ReferenceTarget.OfTopic,
				"a value is an abstraction, not an entity (§2.1)");
	}

	private static ContentReference firstAgenda(Agendas agendas, FigureId author) {
		for (int seed = 0; seed < 64; seed++) {
			Optional<ContentReference> agenda = agendas.agenda(author, ARGUES,
					RandomSource.create(seed));

			if (agenda.isPresent()) {
				return agenda.get();
			}
		}

		throw new AssertionError("nobody argued in 64 compositions");
	}

	/** One composition through the real path, so what is asserted is a work and not a draw. */
	private static WrittenContent compose(ContentForms forms, Agendas agendas, FigureId author,
			Identifier form, int seed) {
		long[] ordinals = {0};
		RegionLibrary library = new RegionLibrary(
				() -> Optional.of(WorkId.of(REGION, ordinals[0]++)),
				RegionLibrary.ObjectIds.none(), Titles.untitled(), Judge.rolled(), (who, rng) -> Optional.of(form), References.none(),
				agendas);

		return library.compose(author, 0, HOME, 412, RandomSource.create(seed)).orElseThrow();
	}

	private static List<ContentReference> agendasOf(WrittenContent work) {
		return work.refs().stream()
				.filter(ref -> ref.role() == ReferenceRole.VALUE_AGENDA)
				.toList();
	}

	/**
	 * A pack declaring one form that argues and one that does not, loaded through the reload the
	 * server runs. No shipped form declares the row, so the fixture has to bring its own.
	 */
	private static ContentForms formsDeclaring(Path pack) throws IOException {
		write(pack, ARGUES, "{\"title_set\": \"dwarfcraft:book_instruction\", "
				+ "\"values_agenda\": true}");
		write(pack, ARGUES_NOT, "{\"title_set\": \"dwarfcraft:book_instruction\"}");

		return ShippedContentForms.load(List.of(TestPacks.SHIPPED, pack));
	}

	private static void write(Path pack, Identifier form, String json) throws IOException {
		Path file = pack.resolve("data/" + form.getNamespace() + "/dwarfcraft/content_form/"
				+ form.getPath() + ".json");
		Files.createDirectories(file.getParent());
		Files.writeString(file, json);
	}

	/**
	 * §2.4's seam over a fixture where everybody has studied something, which is the state every
	 * test but {@link #anAuthorWhoHasStudiedNothingNeverArgues} is about (C4c). Written once here
	 * rather than at each call so that a fixture cannot accidentally assert the values mechanism
	 * against an author the scholar gate would have stopped before it.
	 */
	private static Agendas agendas(ContentForms forms, Agendas.Profiles profiles) {
		return Agendas.of(forms, VALUES, profiles, author -> Optional.of(STUDIED));
	}

	private static Agendas.Profiles profiles(Map<FigureId, ValueProfile> held) {
		return author -> Optional.ofNullable(held.get(Objects.requireNonNull(author, "author")));
	}

	private static ValueProfile personal(Map<Identifier, Integer> strengths) {
		return ValueProfile.of(ValueTier.PERSONAL, VALUES, strengths);
	}

	private static ReferenceTarget topic(String value) {
		return ReferenceTarget.of(VALUES.type(value(value)).orElseThrow());
	}

	private static Identifier value(String path) {
		return id("dwarfcraft:" + path);
	}

	private static FigureId figure(String who) {
		return FIGURES.computeIfAbsent(who, name -> FigureId.of(REGION, FIGURES.size() + 1));
	}

	private static Identifier id(String id) {
		return Identifier.parse(id);
	}
}
