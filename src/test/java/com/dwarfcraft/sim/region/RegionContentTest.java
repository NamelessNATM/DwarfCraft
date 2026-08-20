package com.dwarfcraft.sim.region;

import com.dwarfcraft.sim.actor.ActorRosterData;
import com.dwarfcraft.sim.birth.ConceptionQueue;
import com.dwarfcraft.sim.birth.ConceptionQueueData;
import com.dwarfcraft.sim.birth.PregnancyQueue;
import com.dwarfcraft.sim.birth.PregnancyQueueData;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.artifact.ArtifactLedger;
import com.dwarfcraft.sim.marriage.MarriageQueue;
import com.dwarfcraft.sim.marriage.MarriageQueueData;
import com.dwarfcraft.sim.artifact.ArtifactLedgerData;
import com.dwarfcraft.sim.artifact.ArtifactRecord;
import com.dwarfcraft.sim.artifact.Proxied;
import com.dwarfcraft.sim.artifact.Whereabouts;
import com.dwarfcraft.sim.ethics.Cultures;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.figure.TombstoneLedgerData;
import com.dwarfcraft.sim.harness.PooledRegionStorage;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.legends.Legends;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;
import com.dwarfcraft.sim.name.ShippedNameTypes;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.population.PopulationPoolData.Headcount;
import com.dwarfcraft.sim.region.RegionCommitter.CommitReport;
import com.dwarfcraft.sim.race.ShippedRaces;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.seed.RegionSeeds;
import com.dwarfcraft.sim.skeleton.Skeleton;
import com.dwarfcraft.sim.skeleton.SkeletonGenerator;
import com.dwarfcraft.sim.sizing.SizingConstants;
import com.dwarfcraft.sim.sizing.WorldShape;
import com.dwarfcraft.sim.text.ShippedTextSets;
import com.dwarfcraft.sim.work.ContentForms;
import com.dwarfcraft.sim.work.ContentLedger;
import com.dwarfcraft.sim.work.ShippedContentForms;
import com.dwarfcraft.sim.work.WrittenContent;
import com.dwarfcraft.sim.work.CopyLedger;
import com.dwarfcraft.sim.work.CopyLedgerData;
import com.dwarfcraft.sim.work.ContentLedgerData;
import com.dwarfcraft.sim.figure.RelationLedger;
import com.dwarfcraft.sim.figure.RelationLedgerData;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * A generated region has places and people in it, and its history produces a record (§S3, §S7,
 * §A1).
 *
 * <p>This is the pass end to end at the tier that matters: the annual cycle ran over a real region
 * built by production code, not over a scope a harness populated. Everything it asserts was empty
 * before region content existed, and every one of them would go back to empty if site founding or
 * the region recruiter were removed.
 */
class RegionContentTest {
	private static final long WORLD_SEED = 0x5EED_0F_DEC1_5105L;

	private static final int FOUNDED_THROUGH = 300;

	private static final Skeleton SKELETON =
			SkeletonGenerator.generate(WORLD_SEED, WorldShape.DEFAULT.over(FOUNDED_THROUGH));

	/** The real tables, through the real loaders: a region is named out of the shipped lexicon. */
	private static final RegionTables TABLES =
			RegionTables.of(ShippedLexicon.load(), ShippedNameTypes.load(), ShippedRaces.load());

	private static final RegionPos HOME = new RegionPos(0, 0);

	/** One of the two shipped forms that declare no title set (§2.2). */
	private static final Identifier LETTER =
			Identifier.fromNamespaceAndPath("dwarfcraft", "letter");

	@Test
	void aCivilizedRegionIsFoundedWithSettlementsAndTheirPeople() {
		GeneratedRegion region = generate(HOME);

		assertFalse(region.sites().isEmpty(), "a civilized region at the world's heart has nowhere "
				+ "in it; nothing founded a settlement");

		for (SiteDraft site : region.sites()) {
			assertEquals(SizingConstants.WORKSTATIONS_PER_SITE, site.capacity(),
					"a settlement is bounded by its job sites (§S3.6)");
			assertTrue(site.occupancy() > 0, site.id().display() + " was founded empty");
			assertTrue(site.occupancy() <= site.capacity(),
					site.id().display() + " holds more people than it is bounded at");

			for (Headcount headcount : site.population()) {
				assertTrue(TABLES.races().get(headcount.race()).isPresent(),
						headcount.race() + " is not a loaded people");
			}
		}
	}

	@Test
	void threeCenturiesOfARegionProduceFiguresWhoWereBornNamedAndBuried() {
		GeneratedRegion region = generate(HOME);

		assertFalse(region.figures().isEmpty(), "three hundred years of a populated region produced "
				+ "nobody; the quota stage had sites and still recruited no one (§A6)");

		boolean anyDead = false;

		for (GeneratedRegion.PendingFigure pending : region.figures()) {
			FigureDraft draft = pending.draft();

			assertFalse(draft.name().parts().isEmpty(), draft.id().display() + " has an empty name");
			assertTrue(TABLES.races().get(draft.race()).isPresent(),
					draft.id().display() + " is of " + draft.race() + ", which is not a loaded people");
			assertEquals(TABLES.races().get(draft.race()).orElseThrow().language(),
					draft.name().language(), "a person is named in their own people's tongue (§S10.3)");
			anyDead |= draft.isDead();
		}

		assertTrue(anyDead, "nobody died in three hundred years; the universal pass is not running "
				+ "over the people the region produced (§A7)");
	}

	@Test
	void nobodyIsGeneratedOutOfAHeadcountTheirSettlementDoesNotHave() {
		// The scratch pool is the only thing standing between a long history and a commit that
		// throws: the site is established with what it was founded with, and every person minted
		// out of it is debited from that. Generating more people than a region founded would fail
		// at install, centuries after the pass that caused it.
		GeneratedRegion region = generate(HOME);
		int founded = 0;

		for (SiteDraft site : region.sites()) {
			founded += site.occupancy();
		}

		int settled = 0;
		int wild = 0;

		for (GeneratedRegion.PendingFigure pending : region.figures()) {
			if (pending.origin().isPresent()) {
				settled++;
			} else {
				wild++;
			}
		}

		// The bound is on the people who came out of a settlement, and on nobody else (§A6.5). A
		// beast has no origin site, costs no headcount and is outside §S3.6's bound by
		// construction — counting it against a village is what emptied every village in the world.
		assertTrue(settled <= founded, "a region of " + founded + " people produced " + settled
				+ " figures out of its settlements; §S3.6's bound is not being enforced");

		assertTrue(wild > 0, "three centuries of a region under a beast floor produced no beast out "
				+ "of the wilds; the quota is drawing them from the settlements again (§A6.5)");
	}

	@Test
	void aRegionOutsideTheCivilizedExtentIsFoundedWithNothing() {
		RegionPos frontier = new RegionPos(64, 64);

		assertFalse(SKELETON.isCivilized(frontier));
		assertTrue(generate(frontier).sites().isEmpty(), "wilderness was given a settlement");
		assertTrue(generate(frontier).figures().isEmpty(), "wilderness was given people");
	}

	@Test
	void aWorldWithNoDatapackTablesIsFoundedWithNothingRatherThanFailing() {
		GeneratedRegion region = RegionGenerator.generate(HOME, seedOf(HOME), SKELETON,
				span(), RegionTables.NONE);

		assertTrue(region.sites().isEmpty(), "a world with no peoples founded a settlement anyway");
		assertTrue(region.figures().isEmpty(), "a world with no peoples produced people");
	}

	@Test
	void contentIsAPureFunctionOfTheSeedTheSkeletonAndTheTables() {
		assertEquals(generate(HOME), generate(HOME));
	}

	@Test
	void everythingARegionGeneratedCanBeInstalled() {
		// The pass and the commit stage have to agree about how many people a settlement holds. They
		// are wired here rather than asserted about, because the failure mode is a debit throwing at
		// install — centuries of simulated history refused by the tick that tried to land it.
		PopulationPoolData pools = new PopulationPoolData();
		FigureLedger ledger = new FigureLedger(new FigureLedgerData(), new TombstoneLedgerData(),
				new PooledRegionStorage(pools));

		ContentLedger content = new ContentLedger(new ContentLedgerData());
		ArtifactLedgerData proxies = new ArtifactLedgerData();
		RegionCommitter committer = new RegionCommitter(ledger, content,
				new CopyLedger(content, new CopyLedgerData()),
				new ArtifactLedger(proxies), new RelationLedger(new RelationLedgerData()),
				new MarriageQueue(new MarriageQueueData()),
				new ConceptionQueue(new ConceptionQueueData()),
			new PregnancyQueue(new PregnancyQueueData()), new ActorRosterData(), pools, NotabilityFilter.everyone());

		CommitReport founding = committer.commit(generate(HOME));

		assertTrue(founding.sitesEstablished() > 0, "the founding established no settlement");
		assertTrue(founding.figuresMinted() > 0, "the founding minted nobody");
		assertTrue(founding.worksRecorded() > 0, "the founding recorded no literature");

		assertNowhereIsNotWhereTheWorldKeepsItsBooks(proxies);

		// The same region re-entered after eviction, owing the years since. It re-runs its own
		// history from the baseline and must not produce a second population out of a settlement
		// that has already paid for the first (§S6.4, §S3.4).
		CommitReport reEntry = committer.commit(RegionGenerator.generate(HOME, seedOf(HOME),
				SKELETON, new CatchUpSpan(FOUNDED_THROUGH, FOUNDED_THROUGH + 150), TABLES));

		assertEquals(0, reEntry.sitesEstablished(), "a re-entered region founded its settlements "
				+ "again instead of recognising them");

		// The settlements' bound plus the beasts, because a beast is not one of the settlements'
		// people (§A6.5) and the pool it would otherwise have emptied is the thing under test here.
		int beasts = founding.beastsMinted() + reEntry.beastsMinted();
		int bound = SizingConstants.WORKSTATIONS_PER_SITE * founding.sitesEstablished() + beasts;

		assertTrue(beasts > 0, "neither pass minted a beast out of the wilds; the region is filling "
				+ "its beast floor from its villages again (§A6.5)");
		assertTrue(ledger.size() <= bound,
				"a region of " + founding.sitesEstablished() + " settlements and " + beasts
						+ " beasts ended up holding " + ledger.size() + " figures across two passes");
	}

	/**
	 * §2.2's pipeline, over a real founding: what a region writes comes out with a title on it.
	 *
	 * <p><b>Titled is the only half a founding reaches, and the name now says so (C5b).</b> The
	 * equality below reads as "titled forms are titled and untitled ones are not", but its
	 * right-hand side is constant false in every state generation can produce: an unlearned author
	 * draws from §2.4's seed alone ({@link com.dwarfcraft.sim.work.Forms#unlearned}), the seed is
	 * guide and essay, and both declare a set. Letter — the only form that declares none (C6) —
	 * waits on C1b's facet census, so the untitled arm has never once been evaluated here and a
	 * generator that titled letters would pass.
	 *
	 * <p>The premise is asserted rather than described, in {@code untitled} below: it is what makes
	 * the guard's own narrowness a thing that fails when it stops being true, instead of a comment
	 * that goes stale the day a founding first writes a letter. That day the assertion fires, and
	 * what closes it is enabling {@link #aFoundingProducesAnUntitledLetter} and deleting the
	 * premise. Until then the untitled arm is held where it can be reached, by
	 * {@code UntitledFormComposesUntitledTest}, over an author production cannot hand anyone.
	 *
	 * <p><b>The general shape, because this is the third guard to have it.</b> An assertion over
	 * generated output only covers the cases generation currently reaches — after C1g's union over
	 * reachable states and C3c's determinism test. A guard written against a pipeline's full
	 * taxonomy is a statement about the taxonomy, not about the run, and the run is what it
	 * executed.
	 *
	 * <p>The sets are resolved lazily out of an open pack ({@code ShippedTextSets}), so the whole
	 * founding runs inside the callback rather than the tables outliving it.
	 */
	@Test
	void everyWorkAFoundingProducesIsTitledAndNoneOfThemIsOfAnUntitledForm() {
		ContentForms forms = ShippedContentForms.load();

		ShippedTextSets.withShipped(sets -> {
			RegionScope scope = run(HOME, RegionTables.of(ShippedLexicon.load(), ShippedNameTypes.load(), ShippedRaces.load(),
					forms, sets));
			List<WrittenContent> works = scope.works();

			assertFalse(works.isEmpty(), "three centuries of a populated region wrote nothing; there "
					+ "is no title to assert about");

			int titled = 0;
			int untitled = 0;

			for (WrittenContent work : works) {
				boolean setless = forms.form(work.form()).orElseThrow(
						() -> new AssertionError(work.id().display() + " is in " + work.form()
								+ ", which is not a loaded form")).isUntitled();

				assertEquals(setless, work.title().isEmpty(), work.id().display() + " is a "
						+ work.form() + (setless ? " and was titled anyway" : " and came out "
								+ "untitled; the generator is not wired, or its set has no lines"));

				titled += setless ? 0 : 1;
				untitled += setless ? 1 : 0;
			}

			// The other half, and not implied by the loop above: a founding in which every author
			// happened to write a letter would satisfy it while titling nothing.
			assertTrue(titled > 0, "no work in " + works.size() + " came out titled");

			assertEquals(0, untitled, "a founding reached an untitled form in " + untitled + " of "
					+ works.size() + " works, which this guard has never been able to do and has "
					+ "therefore never checked. The untitled arm of the equality above is now live: "
					+ "enable aFoundingProducesAnUntitledLetter, which is C5b's done criterion, and "
					+ "delete this assertion (C5b)");
		});
	}

	/**
	 * <b>C5b's done criterion, disabled until C1b (C5b).</b> A founding writes a letter, and the
	 * letter comes out untitled — the untitled arm of §2.2 exercised by generation rather than by a
	 * fixture. It cannot pass in this build for a reason outside §2.2: letter is admitted only by
	 * §2.4's facet row, the row admits nothing until DF's chooser is censused, and the region worker
	 * hands every author an empty knowledge pool so no branch row opens either.
	 *
	 * <p>Enable it with the commit that populates {@code FormCandidates.BY_FACET}, and drop the
	 * premise assertion in {@link #everyWorkAFoundingProducesIsTitledAndNoneOfThemIsOfAnUntitledForm}
	 * in the same change — the two are the same fact stated from either side.
	 */
	@Test
	@Disabled("C5b: enable with C1b's facet census, which is what makes letter composable")
	void aFoundingProducesAnUntitledLetter() {
		ContentForms forms = ShippedContentForms.load();

		ShippedTextSets.withShipped(sets -> {
			RegionScope scope = run(HOME, RegionTables.of(ShippedLexicon.load(), ShippedNameTypes.load(), ShippedRaces.load(),
					forms, sets));
			List<WrittenContent> letters = scope.works().stream()
					.filter(work -> work.form().equals(LETTER))
					.toList();

			assertFalse(letters.isEmpty(), "three centuries of a populated region wrote no letter, so "
					+ "§2.2's untitled arm is still unexercised by anything a world generates");

			for (WrittenContent letter : letters) {
				assertTrue(letter.title().isEmpty(), letter.id().display() + " is a letter and was "
						+ "titled; a form declaring no set gets no title at all (§2.2)");
			}
		});
	}

	/** And the same founding with no forms handed to the worker still writes, and writes untitled. */
	@Test
	void aWorkerWithNoTitleTablesWritesUntitledWorksRatherThanNone() {
		List<WrittenContent> works = run(HOME, TABLES).works();

		assertFalse(works.isEmpty(), "a region with no title tables composed nothing at all");

		for (WrittenContent work : works) {
			assertTrue(work.title().isEmpty(), work.id().display() + " was titled by a worker that "
					+ "was handed no text sets to draw a line from");
		}
	}

	@Test
	void aRegionsOwnHistoryProducesALegendsRecord() {
		RegionScope scope = run(HOME);
		Legends legends = Legends.of(scope.library(), scope.relations(), Cultures.none(),
				List.<CivId>of());

		assertFalse(legends.isEmpty(), "three hundred years of a populated region left no legends: "
				+ legends);
	}

	/**
	 * <b>Red on purpose (D5): a founding carries no book, so its deaths displace nothing.</b>
	 *
	 * <p>The displacement layer is wired end to end and is exercised per case by
	 * {@code DeathDisplacesTest} — what is missing is anything for it to move. Every proxy a founding
	 * mints comes out {@link com.dwarfcraft.sim.artifact.Whereabouts.AtSite}, because the mint asks
	 * the site's shelf <em>when the buffer freezes</em> rather than in the year the work was written
	 * ({@code RegionScratch.freeze} hands {@code WorldgenProxyMint} a shelf folded over the pass's
	 * final holdings). By then every settlement that ever wrote anything holds a literature, so the
	 * "this place has nowhere to keep it" branch is unreachable and no author ever walks away with
	 * his own manuscript.
	 *
	 * <p><b>What closes it is asking the shelf as of the composition year</b> — a fold over the
	 * library's own logs, which already carry the year — so that a site's first work is stamped
	 * against the empty shelf that place actually had. That is the mint's question and not this
	 * layer's, which is why it is recorded here rather than fixed under a task about death.
	 *
	 * <p><b>And a second thing is worth knowing before that lands.</b> Nothing in this build walks
	 * anywhere: a figure's home is fixed for life and composition draws its authors from the site
	 * they live at, so where somebody dies is always where they wrote. Displacement will therefore
	 * change a book's <em>state</em> — off a dead man and onto a shelf — without changing its
	 * <em>place</em> until travel exists. §2.4's scholar who dies in a cave needs the thing that puts
	 * him in the cave.
	 */
	@Test
	void aFoundingProducesAWorkSomebodyDiedHolding() {
		GeneratedRegion region = generate(HOME);

		int carried = 0;

		for (Proxied proxy : region.proxies()) {
			carried += proxy.record().where() instanceof Whereabouts.Carried ? 1 : 0;
		}

		assertFalse(region.proxies().isEmpty(), "the founding proxied nothing at all");
		assertTrue(carried > 0, "a founding of " + region.proxies().size() + " proxied works left "
				+ carried + " of them in anybody's hands, so nobody could die holding one. The shelf is "
				+ "asked as of the composition year (D4d); a founding back at zero means it is being "
				+ "asked at the freeze again, when every site that ever wrote anything keeps books "
				+ "(D5, §2.4)");

		assertFalse(region.displacements().isEmpty(), "three centuries of deaths moved no book that "
				+ "was in somebody's hands when they died");
	}

	/**
	 * <b>A guard on the shape, not a statement that the shape is right.</b> Exactly one work per
	 * writing site is carried, and it is always that site's first — because the shelf signal is
	 * derived from the holdings shelving produces, so the "nowhere to keep it" branch can only open
	 * before a place holds anything, which happens once in its history and never again.
	 *
	 * <p><b>This is written to fail the day the signal improves.</b> Composition-year timing (D4d) was
	 * necessary and is not sufficient: it makes the branch reachable rather than unreachable, and a
	 * region's whole mobile literature is still one volume per site. What closes it is a signal that
	 * is not downstream of the thing it gates — DF asks whether the site has a library <em>building</em>,
	 * which is structural and independent of contents. That arrives with site realisation and
	 * population (§2.9), and <b>must not be pre-empted with a population threshold</b>: figures per
	 * site-year is itself measured falsified and is about to move.
	 *
	 * <p>So a failure here is not a regression to fix by widening the number. It means the mint stopped
	 * asking holdings — which is the point — and this test is what should be deleted.
	 */
	@Test
	void everySiteCarriesExactlyItsFirstWorkAndTheShelfTakesTheRest() {
		GeneratedRegion region = generate(HOME);

		Set<SiteId> wrote = new LinkedHashSet<>();

		for (WrittenContent work : region.works()) {
			wrote.add(work.composedAt());
		}

		int carried = 0;

		for (Proxied proxy : region.proxies()) {
			carried += proxy.record().where() instanceof Whereabouts.Carried ? 1 : 0;
		}

		assertFalse(wrote.isEmpty(), "the founding wrote nothing, so there is no shape to guard");

		assertEquals(wrote.size(), carried, "a founding of " + region.proxies().size() + " works "
				+ "across " + wrote.size() + " writing sites left " + carried + " of them carried. The "
				+ "expected number is one per writing site — the shelf is folded from holdings, so a "
				+ "place stops being able to hand a book to its author the moment it holds one. If this "
				+ "is now higher, the mint is reading something that is not holdings and this guard is "
				+ "what should go: close it on site realisation and site type, never on a population "
				+ "threshold, which is measured broken and about to move (§2.9, D4d)");
	}

	/**
	 * <b>A founding must not produce a world of Nowhere.</b> Lost means lost — a work in no place the
	 * world can name — so a mint that stopped shelving, a site that stopped resolving or a
	 * displacement that lost its destination would all land the world's literature in that state, and
	 * every one of them would read as genuine loss and pass every per-case test in the tree.
	 *
	 * <p>Asserted at population scale for exactly that reason: no single case can tell a book that was
	 * lost from a book that was mishandled, and a share can. Nothing in a founding produces a
	 * homeless author today, so the honest bound is zero; it is written as a share so that the day
	 * something does, this fails on a world of them rather than on the first one.
	 */
	private static void assertNowhereIsNotWhereTheWorldKeepsItsBooks(ArtifactLedgerData proxies) {
		int lost = 0;
		int placed = 0;

		for (ArtifactRecord proxy : proxies.entries()) {
			if (proxy.where() instanceof Whereabouts.Nowhere) {
				lost++;
			} else {
				placed++;
			}
		}

		assertTrue(placed > 0, "the founding proxied nothing, so there is no population to ask about");
		assertTrue(lost * 10 <= placed, lost + " of " + (lost + placed) + " of the world's locatable "
				+ "objects are nowhere at all. Lost is an ordinary state for one book and a broken "
				+ "mint, an unresolved site or a displacement with no destination for a world of them "
				+ "(§2.4)");
	}

	/** One region, generated the way the pool generates it. */
	private static GeneratedRegion generate(RegionPos pos) {
		return RegionGenerator.generate(pos, seedOf(pos), SKELETON, span(), TABLES);
	}

	/**
	 * The same pass, stopped before the freeze so the scope it ran over can be read.
	 * {@link RegionGenerator} hands the commit stage a frozen result and keeps no scope, so the only
	 * way to ask what a region's history produced is to run the same three calls it makes.
	 */
	private static RegionScope run(RegionPos pos) {
		return run(pos, TABLES);
	}

	private static RegionScope run(RegionPos pos, RegionTables tables) {
		RegionScratch scratch = new RegionScratch(pos, pos.id(WORLD_SEED),
				SKELETON.isCivilized(pos), tables);

		try (RandomScope region = RandomScope.root(seedOf(pos), pos.toString())) {
			try (RandomScope sites = region.push("sites")) {
				RegionSites.found(scratch, SKELETON, sites.random());
			}

			AnnualPass.standard().run(scratch, region, span());
		}

		return scratch.scope();
	}

	private static CatchUpSpan span() {
		return new CatchUpSpan(RegionState.FIRST_YEAR, FOUNDED_THROUGH);
	}

	private static long seedOf(RegionPos pos) {
		return RegionSeeds.derive(WORLD_SEED, pos.x(), pos.z());
	}
}
