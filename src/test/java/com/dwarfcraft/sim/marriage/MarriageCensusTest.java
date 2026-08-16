package com.dwarfcraft.sim.marriage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.figure.Descent;
import com.dwarfcraft.sim.figure.FigureBook;
import com.dwarfcraft.sim.figure.LinkKind;
import com.dwarfcraft.sim.figure.Relations;
import com.dwarfcraft.sim.figure.Relationship;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;
import com.dwarfcraft.sim.name.ShippedNameTypes;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.race.ShippedRaces;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.region.AnnualCycleStep;
import com.dwarfcraft.sim.region.AnnualPass;
import com.dwarfcraft.sim.region.CatchUpSpan;
import com.dwarfcraft.sim.region.GeneratedRegion;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.region.RegionScope;
import com.dwarfcraft.sim.region.RegionScratch;
import com.dwarfcraft.sim.region.RegionSites;
import com.dwarfcraft.sim.region.SiteDraft;
import com.dwarfcraft.sim.region.RegionState;
import com.dwarfcraft.sim.region.RegionTables;
import com.dwarfcraft.sim.seed.RegionSeeds;
import com.dwarfcraft.sim.skeleton.Skeleton;
import com.dwarfcraft.sim.skeleton.SkeletonGenerator;
import com.dwarfcraft.sim.sizing.WorldShape;
import com.dwarfcraft.sim.stage.AnnualCycle;
import com.dwarfcraft.sim.stage.ProposalStage;
import com.dwarfcraft.sim.stage.Stage;
import com.dwarfcraft.sim.stage.StageContext;
import com.dwarfcraft.sim.stage.StageMachine;
import com.dwarfcraft.sim.stage.StagePhase;
import com.dwarfcraft.sim.worklist.WorkList;
import com.dwarfcraft.sim.worklist.WorkListKeys;

import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * A census of the marriage layer over a whole founding at the shipped dials (§C6), reported rather
 * than asserted.
 *
 * <p><b>The question is whether Phase E's birth sweep will have anything to work with.</b> A
 * twenty-region run gave one marriage per region across three centuries; if that holds at full
 * scale, a correctly written birth system produces a trickle of children and the cause is nowhere
 * near the birth code. What separates the two possible causes is the refusal breakdown: a gate
 * refusing on age gap or orientation is a distribution, and a site skipped for holding fewer than
 * two single people is a population — §7.2's ceiling, not marriage's.
 *
 * <p><b>And, since the births run, why the second generation is three per cent of them</b> (§E7).
 * Before births the kin filter refused nothing at all, because nobody had parents; now they do, and
 * the pool is site-local (§C3b) with nothing migrating between settlements. So the refusals are
 * split by whether the world remembers the pair's descent, the {@link Ineligibility#KIN} ones are
 * broken out by which tie refused them, and the distinct couples that have produced a child are
 * counted per site. A settlement founded by one couple has a generation who are all full siblings
 * of each other and nobody else to be offered; cousins are allowed — the ban is one generation deep
 * — but it takes two founding couples to have any. If that is what the numbers say, the finding is
 * §7.2's ceiling again and not a filter that is too strict: DF's is the same filter, over sites of
 * hundreds with migration between them.
 *
 * <p><b>Off unless asked for</b>, for the reason {@code FoundingCensusTest} is — a whole-world
 * founding is minutes of work and {@code build} must stay a build. Gradle inherits the environment
 * into the test JVM and does not forward {@code -D}:
 *
 * <pre>DWARFCRAFT_MARRIAGE_CENSUS=1 DWARFCRAFT_MARRIAGE_CENSUS_OUT=/tmp/marriage.txt \
 *     ./gradlew test --tests '*MarriageCensusTest'</pre>
 *
 * <h2>How the refusals are read without changing anything</h2>
 *
 * <p>Four of the six numbers are end-state or pool facts and need no instrumentation at all: the
 * link store says how many marriages there ever were and how many survive, the figures say where
 * the survivors live, and {@link SingleListProducer} is pure. The refusal split is the exception —
 * {@link ProposalStage} asks {@link MarriageGate#allows} and drops the reason on the floor — so the
 * census runs the shipped machine with that one stage swapped for {@link ObservedProposal}, which
 * makes the identical draws in the identical order and calls {@link MarriageGate#refusal} instead.
 * Recording costs no randomness, so the observed world is the shipped world, and
 * {@link #theObservedProposalRunsTheShippedWorld()} is what keeps that true as the stage changes.
 * Nothing in {@code main} is touched by this file.
 */
class MarriageCensusTest {
	private static final Logger LOGGER = LoggerFactory.getLogger(DwarfCraft.MOD_ID);

	/** The seed the other censuses read, so all of them are reading the same world. */
	private static final long WORLD_SEED = 0x5EED_0F_DEC1_5105L;

	/** The pre-history dial's default, and the span every civilized region runs (§S7.1). */
	private static final int FOUNDED_THROUGH = 300;

	private static final WorldShape SHAPE = WorldShape.DEFAULT;

	/** Years the pool is read at, to say when in the three centuries a settlement runs dry. */
	private static final int[] MILESTONES = {25, 50, 100, 150, 200, 250, 300};

	@Test
	@EnabledIfEnvironmentVariable(named = "DWARFCRAFT_MARRIAGE_CENSUS", matches = "1")
	void report() throws Exception {
		Skeleton skeleton = SkeletonGenerator.generate(WORLD_SEED, SHAPE.over(FOUNDED_THROUGH));
		RegionTables tables = RegionTables.of(ShippedLexicon.load(), ShippedNameTypes.load(), ShippedRaces.load());
		List<RegionPos> civilized = skeleton.extent().ordered();

		assertFalse(civilized.isEmpty(), "the skeleton civilized nothing; a census would report a "
				+ "world that was never founded");

		long started = System.nanoTime();
		List<Census> censuses = new ArrayList<>();

		try (ExecutorService workers = Executors.newFixedThreadPool(
				Math.max(1, Runtime.getRuntime().availableProcessors() - 1))) {
			List<Future<Census>> futures = new ArrayList<>();

			for (RegionPos pos : civilized) {
				Callable<Census> job = () -> found(pos, skeleton, tables);
				futures.add(workers.submit(job));
			}

			for (Future<Census> future : futures) {
				censuses.add(future.get());
			}
		}

		report(censuses, civilized.size(), (System.nanoTime() - started) / 1_000_000L);
	}

	/**
	 * The swap is inert: one region founded through the observed machine is the same region.
	 *
	 * <p>Always on, and it is the whole of what makes the census above worth reading. {@link
	 * ObservedProposal} restates {@link ProposalStage}'s draw, and a restatement that drifts would
	 * not fail — it would quietly report the refusals of a world nobody plays. Comparing the people,
	 * the links and the outstanding promises catches a draw that moved by one, because a different
	 * pair marries and the whole region diverges from there.
	 */
	@Test
	void theObservedProposalRunsTheShippedWorld() {
		Skeleton skeleton = SkeletonGenerator.generate(WORLD_SEED, SHAPE.over(FOUNDED_THROUGH));
		RegionTables tables = RegionTables.of(ShippedLexicon.load(), ShippedNameTypes.load(), ShippedRaces.load());
		RegionPos pos = new RegionPos(0, 0);

		Tally ignored = new Tally();
		Founding shipped = found(pos, skeleton, tables, AnnualPass.standard());
		Founding observed = found(pos, skeleton, tables, observing(ignored));

		assertFalse(shipped.region().figures().isEmpty(),
			"the region under the shipped pass produced nobody; the comparison would hold vacuously");

		assertEquals(shipped.region().sites(), observed.region().sites());
		assertEquals(shipped.region().figures(), observed.region().figures());
		assertEquals(shipped.bonds(), observed.bonds(),
			"the observed proposal wrote a different web of links; its draw has drifted from "
					+ "ProposalStage and the census reports a world that is not the shipped one");
		assertEquals(shipped.betrothed(), observed.betrothed());
	}

	/** One region's founding, run the way production runs it, with the marriage layer counted. */
	private static Census found(RegionPos pos, Skeleton skeleton, RegionTables tables) {
		Tally tally = new Tally();
		Founding founding = found(pos, skeleton, tables, observing(tally));

		Map<FigureId, FigureBook.Life> living = new HashMap<>();
		int residents = 0;

		for (FigureBook.Life life : founding.living()) {
			living.put(life.figure(), life);

			// Somebody who lives nowhere is a beast (§A6.5), and they are most of the living. The
			// pool is drawn from settlements, so it has to be read against the people in them.
			residents += life.home().isPresent() ? 1 : 0;
		}

		int spouses = 0;
		int deceasedSpouses = 0;
		int coResident = 0;
		int apart = 0;
		int unreadable = 0;

		for (Relationship bond : founding.bonds()) {
			if (bond.kind() == LinkKind.DECEASED_SPOUSE) {
				deceasedSpouses++;
				continue;
			}

			if (bond.kind() != LinkKind.SPOUSE) {
				continue;
			}

			spouses++;

			// A SPOUSE row is a marriage both of whose parties are alive (§3.4 retypes it on the
			// first death), so both ends have to be readable here. Counted rather than asserted:
			// this is a report, and a number nobody can explain is itself the finding.
			Optional<SiteId> one = Optional.ofNullable(living.get(bond.from()))
					.flatMap(FigureBook.Life::home);
			Optional<SiteId> other = Optional.ofNullable(living.get(bond.to()))
					.flatMap(FigureBook.Life::home);

			if (one.isEmpty() || other.isEmpty()) {
				unreadable++;
			} else if (one.equals(other)) {
				coResident++;
			} else {
				apart++;
			}
		}

		// The pool as the last year left it, through the producer the pass itself uses. Pure, so
		// asking it costs the census nothing and cannot disagree with what the stages saw.
		Map<SiteId, Integer> singlesAtEnd = new HashMap<>();

		for (Suitor single : SingleListProducer.INSTANCE.produce(founding.scope(), FOUNDED_THROUGH)) {
			singlesAtEnd.merge(single.home(), 1, Integer::sum);
		}

		// The distinct couples a settlement's children descend from (§E7) — the number the kin
		// filter's bite is a function of. One couple and every child there is a full sibling of
		// every other; two and the second generation has cousins, whom the gate allows.
		//
		// Attributed to the child's settlement, falling back to a parent's: nothing migrates
		// (§C3b), so the three agree wherever more than one of them is readable, and a child who
		// died before the last year has no home to read.
		Map<SiteId, Set<Parents>> couplesBySite = new HashMap<>();

		for (SiteDraft site : founding.region().sites()) {
			couplesBySite.put(site.id(), new HashSet<>());
		}

		Set<Parents> unattributedCouples = new HashSet<>();

		for (Map.Entry<FigureId, Parents> child : descent(founding.bonds()).entrySet()) {
			Optional<Parents> pair = couple(child.getValue());

			if (pair.isEmpty()) {
				continue;
			}

			Optional<SiteId> where = home(living, child.getKey())
					.or(() -> home(living, pair.get().mother()))
					.or(() -> home(living, pair.get().father()));
			Set<Parents> here = where.map(couplesBySite::get).orElse(null);

			if (here == null) {
				unattributedCouples.add(pair.get());
			} else {
				here.add(pair.get());
			}
		}

		List<Integer> couplesPerSite = new ArrayList<>();

		for (Set<Parents> couples : couplesBySite.values()) {
			couplesPerSite.add(couples.size());
		}

		return new Census(founding.region().sites().size(), founding.region().figures().size(),
			founding.living().size(), residents, spouses, deceasedSpouses, coResident, apart,
			unreadable, founding.betrothed().size(), sum(singlesAtEnd.values()), couplesPerSite,
			unattributedCouples.size(), tally);
	}

	private static Optional<SiteId> home(Map<FigureId, FigureBook.Life> living, FigureId figure) {
		return Optional.ofNullable(living.get(figure)).flatMap(FigureBook.Life::home);
	}

	/** The production founding path, over whichever pass the caller wants run. */
	private static Founding found(RegionPos pos, Skeleton skeleton, RegionTables tables,
			AnnualPass pass) {
		RegionScratch scratch = new RegionScratch(pos, pos.id(WORLD_SEED),
				skeleton.isCivilized(pos), tables);
		CatchUpSpan span = new CatchUpSpan(RegionState.FIRST_YEAR, FOUNDED_THROUGH);

		try (RandomScope region = RandomScope.root(RegionSeeds.derive(WORLD_SEED, pos.x(), pos.z()),
				pos.toString())) {
			try (RandomScope sites = region.push("sites")) {
				RegionSites.found(scratch, skeleton, sites.random());
			}

			pass.run(scratch, region, span);
		}

		// Read before the freeze: the scope is writable state and the buffer refuses it afterwards.
		// The links and the promises live there and on nothing the frozen region carries out.
		RegionScope scope = scratch.scope();
		List<Relationship> bonds = scope.relations().all();
		List<PendingMarriage> betrothed = List.copyOf(scope.betrothals().all());
		List<FigureBook.Life> living = List.copyOf(scope.book().living());

		return new Founding(scratch.freeze(), scope, bonds, betrothed, living);
	}

	/**
	 * The shipped machine with the proposal swapped for one that says why it refused.
	 *
	 * <p>The stage list is read off {@link AnnualCycle#machine()} rather than restated, so the other
	 * fourteen stages, their order and their registry are production's and cannot drift from it. One
	 * stage is replaced, it keeps {@link ProposalStage#NAME}, and a stage's stream is addressed by
	 * that name (§S5.3) — so the swap does not move a single draw anywhere else in the year.
	 */
	private static AnnualPass observing(Tally tally) {
		List<Stage> stages = new ArrayList<>();

		for (Stage stage : AnnualCycle.machine().stages()) {
			stages.add(stage.name().equals(ProposalStage.NAME) ? new ObservedProposal(tally) : stage);
		}

		return AnnualPass.of(new AnnualCycleStep(StageMachine.of(stages)));
	}

	/** What one region's founding left behind, with the scope's half kept before the freeze. */
	private record Founding(GeneratedRegion region, RegionScope scope, List<Relationship> bonds,
			List<PendingMarriage> betrothed, List<FigureBook.Life> living) {
	}

	/** One region's marriage layer, counted. */
	private record Census(int sites, int figures, int living, int residents, int spouses,
			int deceasedSpouses, int coResident, int apart, int unreadable, int pending,
			int singlesAtEnd, List<Integer> couplesPerSite, int unattributedCouples, Tally tally) {
		int marriagesEver() {
			return spouses + deceasedSpouses;
		}
	}

	/**
	 * How much of a pair's descent the world remembered when the gate was asked (§E7).
	 *
	 * <p>The founding stock has no parents and never will, so this is the axis that separates the
	 * generation marriage produced from the generation that produced it. Only a pair on this axis
	 * can be refused as kin at all — {@link Ineligibility#KIN} is unreachable for two figures with
	 * no parent links between them, which is why it refused nothing in 31,874 attempts before E5.
	 */
	private enum Lineage {
		NEITHER("neither has parents"),
		ONE("one has parents"),
		BOTH("both have parents");

		private final String prose;

		Lineage(String prose) {
			this.prose = prose;
		}

		static Lineage of(Parents one, Parents other) {
			int known = (one.any() ? 1 : 0) + (other.any() ? 1 : 0);
			return known == 2 ? BOTH : known == 1 ? ONE : NEITHER;
		}

		@Override
		public String toString() {
			return prose;
		}
	}

	/** Which of {@link MarriageGate}'s kin ties refused the pair. Reported, never branched on. */
	private enum KinTie {
		PARENT_CHILD("parent and child"),
		FULL_SIBLING("full siblings"),
		HALF_SIBLING_MOTHER("half siblings, one mother"),
		HALF_SIBLING_FATHER("half siblings, one father");

		private final String prose;

		KinTie(String prose) {
			this.prose = prose;
		}

		@Override
		public String toString() {
			return prose;
		}
	}

	/** A figure's parents as the link store holds them; either may be absent, and usually both are. */
	private record Parents(FigureId mother, FigureId father) {
		static final Parents NONE = new Parents(null, null);

		boolean any() {
			return mother != null || father != null;
		}
	}

	/**
	 * Every parent link in the region, indexed by child.
	 *
	 * <p>Built once a year rather than asked per figure: {@link Relations#of} walks the whole store
	 * per call, and the pool is read for every site in every year. This walks it once and answers in
	 * constant time after that. It reads the same two link kinds {@link Descent} does and takes no
	 * randomness, so it changes nothing about the world it is reading.
	 */
	private static Map<FigureId, Parents> descent(List<Relationship> links) {
		Map<FigureId, FigureId> mothers = new HashMap<>();
		Map<FigureId, FigureId> fathers = new HashMap<>();

		for (Relationship link : links) {
			// putIfAbsent for Descent#first's reason: a second mother is a broken record, and the
			// first one written is the one every other reader of the store will see.
			if (link.kind() == LinkKind.MOTHER) {
				mothers.putIfAbsent(link.from(), link.to());
			} else if (link.kind() == LinkKind.FATHER) {
				fathers.putIfAbsent(link.from(), link.to());
			}
		}

		Map<FigureId, Parents> parents = new HashMap<>();
		Set<FigureId> children = new HashSet<>(mothers.keySet());
		children.addAll(fathers.keySet());

		for (FigureId child : children) {
			parents.put(child, new Parents(mothers.get(child), fathers.get(child)));
		}

		return parents;
	}

	/**
	 * Which tie the gate refused on, restated from the same links it read.
	 *
	 * <p>In {@link MarriageGate#related}'s order, so a pair that is both — which descent cannot
	 * produce — reads as the closer tie.
	 *
	 * @throws IllegalStateException if no tie is found. The gate said {@code KIN} off this same
	 *     store; a disagreement here means the index and {@link Descent} are reading it differently,
	 *     and a census that quietly bucketed that as "other" would report a filter nobody could find
	 */
	private static KinTie tie(FigureId oneId, Parents one, FigureId otherId, Parents other) {
		if (names(one, otherId) || names(other, oneId)) {
			return KinTie.PARENT_CHILD;
		}

		boolean mother = shared(one.mother(), other.mother());
		boolean father = shared(one.father(), other.father());

		if (mother && father) {
			return KinTie.FULL_SIBLING;
		}

		if (mother) {
			return KinTie.HALF_SIBLING_MOTHER;
		}

		if (father) {
			return KinTie.HALF_SIBLING_FATHER;
		}

		throw new IllegalStateException("the gate refused " + oneId.display() + " and "
				+ otherId.display() + " as kin, and the census can find no tie between them; its "
				+ "parent index disagrees with Descent about the same link store");
	}

	private static boolean names(Parents parents, FigureId figure) {
		return figure.equals(parents.mother()) || figure.equals(parents.father());
	}

	private static boolean shared(FigureId mine, FigureId theirs) {
		return mine != null && mine.equals(theirs);
	}

	/** The couple a child descends from, or empty when only half its lineage is recorded. */
	private static Optional<Parents> couple(Parents parents) {
		return parents.mother() == null || parents.father() == null ? Optional.empty()
				: Optional.of(parents);
	}

	/**
	 * {@link ProposalStage}'s year, with the verdict kept.
	 *
	 * <p><b>A restatement, and it has to be an exact one.</b> Every draw is in the same order and of
	 * the same width as the shipped stage's, because the numbers this stage does not take are taken
	 * by the stages after it. What is added is only reading: the pool sizes are recorded before
	 * anything is rolled, and the gate is asked for its reason rather than for a boolean — the same
	 * call, since {@link MarriageGate#allows} is {@code refusal(...).isEmpty()}.
	 */
	private static final class ObservedProposal implements Stage {
		private final Tally tally;

		private ObservedProposal(Tally tally) {
			this.tally = tally;
		}

		@Override
		public String name() {
			return ProposalStage.NAME;
		}

		@Override
		public StagePhase phase() {
			return StagePhase.STEP;
		}

		@Override
		public void run(StageContext context) {
			WorkList<SiteId> sites = context.lists().get(WorkListKeys.SITE);
			WorkList<Suitor> singles = context.lists().get(WorkListKeys.SINGLE);

			Map<SiteId, List<Suitor>> byHome = new HashMap<>();

			for (Suitor single : singles.members()) {
				byHome.computeIfAbsent(single.home(), site -> new ArrayList<>()).add(single);
			}

			Relations links = context.scope().relations();

			// One walk of the link store for the whole year, shared by the pool reading below and
			// by every gate call this year makes (§E7).
			Map<FigureId, Parents> parents = descent(links.all());

			// Every site, in every year, whether or not this year's roll looks at it: the pool is a
			// population fact and the roll is a rate. Reading it here is free — the grouping is the
			// stage's own, and this takes no numbers.
			tally.pools(context.year(), sites.members(), byHome, parents);

			if (sites.isEmpty() || singles.isEmpty()) {
				return;
			}

			Races races = context.scope().races();
			Betrothals betrothals = context.scope().betrothals();
			RandomSource random = context.random();
			int year = context.year();

			for (SiteId site : sites.members()) {
				if (random.nextInt(ProposalStage.PROPOSAL_ODDS) != 0) {
					continue;
				}

				tally.rolled++;
				List<Suitor> locals = byHome.get(site);

				if (locals == null || locals.size() < 2) {
					tally.tooFewSingles++;
					continue;
				}

				// The one place this diverges from the stage in shape rather than in draws: the
				// pools are built here too, so the two ways a bucketed roll comes up empty can be
				// told apart. Building them takes no randomness, so the world is unchanged.
				CandidatePools pools = CandidatePools.of(locals, races, year);
				Optional<CandidatePools.Match> match = pools.draw(random);

				if (match.isEmpty()) {
					if (pools.size() < 2) {
						tally.tooFewCandidates++;
					} else {
						tally.noPartnerInAnyBucket++;
					}

					continue;
				}

				Suitor one = match.get().one();
				Suitor other = match.get().other();

				FigureId oneId = one.life().figure();
				FigureId otherId = other.life().figure();
				Parents oneParents = parents.getOrDefault(oneId, Parents.NONE);
				Parents otherParents = parents.getOrDefault(otherId, Parents.NONE);
				Lineage lineage = Lineage.of(oneParents, otherParents);

				tally.attempted++;
				tally.attemptedBy.merge(lineage, 1, Integer::sum);

				Optional<Ineligibility> refusal =
						MarriageGate.refusal(one.life(), other.life(), races, links, year);

				if (refusal.isPresent()) {
					tally.refusals.merge(refusal.get(), 1, Integer::sum);
					tally.refusalsBy.get(lineage).merge(refusal.get(), 1, Integer::sum);

					if (refusal.get() == Ineligibility.KIN) {
						tally.kinTies.merge(tie(oneId, oneParents, otherId, otherParents), 1,
								Integer::sum);
					}

					continue;
				}

				tally.scheduled++;
				tally.scheduledBy.merge(lineage, 1, Integer::sum);
				betrothals.schedule(PendingMarriage.inTheComingYear(one.life().figure(),
						other.life().figure(), year));
			}
		}
	}

	/**
	 * One region's proposals, counted as they happened.
	 *
	 * <p>Thread-confined by construction: a tally belongs to the pass of one region, and the passes
	 * run on a worker each.
	 */
	private static final class Tally {
		/** Site-years the roll came up on. The denominator every rate below is over. */
		private int rolled;

		/** Of those, the ones with nobody to offer: §7.2's number, not marriage's. */
		private int tooFewSingles;

		/** Of those, the ones holding two singles but fewer than two who would marry anybody. */
		private int tooFewCandidates;

		/** Of those, the ones where the figure drawn had nobody here in a bucket theirs pairs with. */
		private int noPartnerInAnyBucket;

		/** Of those, the ones that reached the gate. */
		private int attempted;

		private int scheduled;

		private final Map<Ineligibility, Integer> refusals = new EnumMap<>(Ineligibility.class);

		/**
		 * The same three counts, split by whose descent the world remembers (§E7). The whole of the
		 * question is whether the second generation is refused for reasons the first was not.
		 */
		private final Map<Lineage, Integer> attemptedBy = new EnumMap<>(Lineage.class);
		private final Map<Lineage, Integer> scheduledBy = new EnumMap<>(Lineage.class);
		private final Map<Lineage, Map<Ineligibility, Integer>> refusalsBy =
				new EnumMap<>(Lineage.class);

		/** Which tie every {@link Ineligibility#KIN} refusal was. */
		private final Map<KinTie, Integer> kinTies = new EnumMap<>(KinTie.class);

		/** Every site-year, and how many single people the settlement held in it. */
		private long siteYears;
		private long singlesOverAllSiteYears;
		private long siteYearsUnderTwo;

		/**
		 * The same site-years, read for the second generation: how many of the singles have parents,
		 * and how many distinct couples those parents are.
		 *
		 * <p>{@link #siteYearsTwoParentedOneCouple} is the hypothesis stated as a number. A site-year
		 * holding two or more children of exactly one couple is a year in which every parented single
		 * there is a full sibling of every other, and the gate will refuse any pair of them it is
		 * offered — however many of them there are, and however long the run goes on.
		 */
		private long parentedOverAllSiteYears;
		private long siteYearsWithParented;
		private long siteYearsTwoParented;
		private long siteYearsTwoParentedOneCouple;

		/** The pool per site at each milestone year, so a slow drain can be told from a fast one. */
		private final Map<Integer, List<Integer>> poolAtMilestone = new HashMap<>();

		/** Beside it, per milestone year: {parented singles, site-years with ≥2, of those, one couple}. */
		private final Map<Integer, long[]> parentedAtMilestone = new HashMap<>();

		private Tally() {
			for (Lineage lineage : Lineage.values()) {
				refusalsBy.put(lineage, new EnumMap<>(Ineligibility.class));
			}
		}

		private void pools(int year, Collection<SiteId> sites, Map<SiteId, List<Suitor>> byHome,
				Map<FigureId, Parents> parents) {
			int milestone = milestoneIndex(year);

			for (SiteId site : sites) {
				List<Suitor> locals = byHome.get(site);
				int held = locals == null ? 0 : locals.size();
				int parented = 0;

				// Distinct parent-sets, not distinct couples: two singles holding the identical pair
				// are full siblings, which is the tie the gate refuses. A half lineage compares as
				// itself and so counts as its own set, which is the answer that does not invent a
				// sibling out of two absent fathers.
				Set<Parents> couples = new HashSet<>();

				if (locals != null) {
					for (Suitor single : locals) {
						Parents theirs = parents.getOrDefault(single.life().figure(), Parents.NONE);

						if (theirs.any()) {
							parented++;
							couples.add(theirs);
						}
					}
				}

				siteYears++;
				singlesOverAllSiteYears += held;
				siteYearsUnderTwo += held < 2 ? 1 : 0;

				parentedOverAllSiteYears += parented;
				siteYearsWithParented += parented > 0 ? 1 : 0;
				siteYearsTwoParented += parented >= 2 ? 1 : 0;
				siteYearsTwoParentedOneCouple += parented >= 2 && couples.size() == 1 ? 1 : 0;

				if (milestone >= 0) {
					poolAtMilestone.computeIfAbsent(year, key -> new ArrayList<>()).add(held);

					long[] counts = parentedAtMilestone.computeIfAbsent(year, key -> new long[3]);
					counts[0] += parented;
					counts[1] += parented >= 2 ? 1 : 0;
					counts[2] += parented >= 2 && couples.size() == 1 ? 1 : 0;
				}
			}
		}
	}

	private static int milestoneIndex(int year) {
		for (int i = 0; i < MILESTONES.length; i++) {
			if (MILESTONES[i] == year) {
				return i;
			}
		}

		return -1;
	}

	private static void report(List<Census> censuses, int civilizedRegions, long millis)
			throws IOException {
		int sites = 0;
		int figures = 0;
		int living = 0;
		int residents = 0;
		int marriagesEver = 0;
		int spouses = 0;
		int deceasedSpouses = 0;
		int coResident = 0;
		int apart = 0;
		int unreadable = 0;
		int pending = 0;
		int singlesAtEnd = 0;
		int regionsWithAMarriage = 0;
		int regionsWithALiveMarriage = 0;
		int mostInOneRegion = 0;

		int rolled = 0;
		int tooFewSingles = 0;
		int tooFewCandidates = 0;
		int noPartnerInAnyBucket = 0;
		int attempted = 0;
		int scheduled = 0;
		long siteYears = 0;
		long singlesOverAllSiteYears = 0;
		long siteYearsUnderTwo = 0;

		long parentedOverAllSiteYears = 0;
		long siteYearsWithParented = 0;
		long siteYearsTwoParented = 0;
		long siteYearsTwoParentedOneCouple = 0;
		int unattributedCouples = 0;

		Map<Ineligibility, Integer> refusals = new EnumMap<>(Ineligibility.class);
		Map<Integer, List<Integer>> poolAtMilestone = new HashMap<>();
		Map<Lineage, Integer> attemptedBy = new EnumMap<>(Lineage.class);
		Map<Lineage, Integer> scheduledBy = new EnumMap<>(Lineage.class);
		Map<Lineage, Map<Ineligibility, Integer>> refusalsBy = new EnumMap<>(Lineage.class);
		Map<KinTie, Integer> kinTies = new EnumMap<>(KinTie.class);
		Map<Integer, long[]> parentedAtMilestone = new HashMap<>();
		List<Integer> couplesPerSite = new ArrayList<>();

		for (Lineage lineage : Lineage.values()) {
			refusalsBy.put(lineage, new EnumMap<>(Ineligibility.class));
		}

		for (Census census : censuses) {
			sites += census.sites();
			figures += census.figures();
			living += census.living();
			residents += census.residents();
			marriagesEver += census.marriagesEver();
			spouses += census.spouses();
			deceasedSpouses += census.deceasedSpouses();
			coResident += census.coResident();
			apart += census.apart();
			unreadable += census.unreadable();
			pending += census.pending();
			singlesAtEnd += census.singlesAtEnd();
			regionsWithAMarriage += census.marriagesEver() > 0 ? 1 : 0;
			regionsWithALiveMarriage += census.spouses() > 0 ? 1 : 0;
			mostInOneRegion = Math.max(mostInOneRegion, census.marriagesEver());

			Tally tally = census.tally();
			rolled += tally.rolled;
			tooFewSingles += tally.tooFewSingles;
			tooFewCandidates += tally.tooFewCandidates;
			noPartnerInAnyBucket += tally.noPartnerInAnyBucket;
			attempted += tally.attempted;
			scheduled += tally.scheduled;
			siteYears += tally.siteYears;
			singlesOverAllSiteYears += tally.singlesOverAllSiteYears;
			siteYearsUnderTwo += tally.siteYearsUnderTwo;

			parentedOverAllSiteYears += tally.parentedOverAllSiteYears;
			siteYearsWithParented += tally.siteYearsWithParented;
			siteYearsTwoParented += tally.siteYearsTwoParented;
			siteYearsTwoParentedOneCouple += tally.siteYearsTwoParentedOneCouple;

			couplesPerSite.addAll(census.couplesPerSite());
			unattributedCouples += census.unattributedCouples();

			tally.refusals.forEach((reason, count) -> refusals.merge(reason, count, Integer::sum));
			tally.poolAtMilestone.forEach((year, pool) ->
					poolAtMilestone.computeIfAbsent(year, key -> new ArrayList<>()).addAll(pool));

			tally.attemptedBy.forEach((lineage, count) ->
					attemptedBy.merge(lineage, count, Integer::sum));
			tally.scheduledBy.forEach((lineage, count) ->
					scheduledBy.merge(lineage, count, Integer::sum));
			tally.refusalsBy.forEach((lineage, byReason) -> byReason.forEach((reason, count) ->
					refusalsBy.get(lineage).merge(reason, count, Integer::sum)));
			tally.kinTies.forEach((tie, count) -> kinTies.merge(tie, count, Integer::sum));

			tally.parentedAtMilestone.forEach((year, counts) -> {
				long[] total = parentedAtMilestone.computeIfAbsent(year, key -> new long[3]);

				for (int i = 0; i < total.length; i++) {
					total[i] += counts[i];
				}
			});
		}

		int refused = attempted - scheduled;

		StringBuilder out = new StringBuilder("marriage census\n");
		out.append("  seed              0x").append(Long.toHexString(WORLD_SEED)).append('\n');
		out.append("  dials             ").append(SHAPE).append(", ").append(FOUNDED_THROUGH)
				.append(" years, proposal odds 1 in ").append(ProposalStage.PROPOSAL_ODDS)
				.append('\n');
		out.append("  wall clock        ").append(millis).append(" ms\n");
		out.append("  civilized regions ").append(civilizedRegions).append("  sites ").append(sites)
				.append("  figures ").append(figures).append("  living at ").append(FOUNDED_THROUGH)
				.append(": ").append(living).append('\n');
		out.append("  living residents  ").append(residents).append(" (")
				.append(per(residents, sites)).append(" per site; the other ")
				.append(living - residents).append(" live nowhere and are beasts, §A6.5)\n");

		out.append("\n  marriages\n");
		out.append("    ever            ").append(marriagesEver).append(" (")
				.append(per(marriagesEver, civilizedRegions)).append(" per region, ")
				.append(per(marriagesEver, sites)).append(" per site)\n");
		out.append("    alive at ").append(FOUNDED_THROUGH).append("    ").append(spouses)
				.append("  ended by a death: ").append(deceasedSpouses).append('\n');
		out.append("    co-resident     ").append(coResident).append(" of ").append(spouses)
				.append(" living couples share a settlement")
				.append(unreadable == 0 ? "" : "  (" + unreadable + " unreadable)").append('\n');
		out.append("    living apart    ").append(apart)
				.append(" (§4.2 gates births on co-residence)\n");
		out.append("    regions with    ").append(regionsWithAMarriage).append(" of ")
				.append(civilizedRegions).append(" ever, ").append(regionsWithALiveMarriage)
				.append(" holding a live one; most in one region: ").append(mostInOneRegion)
				.append('\n');
		out.append("    promises open   ").append(pending)
				.append(" scheduled and unhonoured at the last year\n");

		out.append("\n  proposals\n");
		out.append("    site-years      ").append(siteYears).append("  rolled: ").append(rolled)
				.append(" (").append(percent(rolled, siteYears)).append(")\n");
		out.append("    skipped, <2     ").append(tooFewSingles).append(" of ").append(rolled)
				.append(" rolls (").append(percent(tooFewSingles, rolled))
				.append(") — the settlement held nobody to offer (§7.2)\n");
		out.append("    skipped, buckets").append(tooFewCandidates + noPartnerInAnyBucket)
				.append(" of ").append(rolled).append(" rolls (")
				.append(percent(tooFewCandidates + noPartnerInAnyBucket, rolled))
				.append(") — ").append(tooFewCandidates)
				.append(" held fewer than two who would marry anybody, ")
				.append(noPartnerInAnyBucket)
				.append(" drew somebody with no compatible partner here (§C7)\n");
		out.append("    reached gate    ").append(attempted).append("  scheduled: ")
				.append(scheduled).append(" (").append(percent(scheduled, attempted))
				.append(")  refused: ").append(refused).append(" (")
				.append(percent(refused, attempted)).append(")\n");
		out.append("    honoured        ").append(marriagesEver).append(" of ").append(scheduled)
				.append(" promises became a marriage (")
				.append(percent(marriagesEver, scheduled))
				.append("); the rest failed the finalisation's re-validation or are still open\n");
		out.append("    refused by, in the order the gate asks (§C2): a condition only sees the "
				+ "pairs the ones above it passed\n");

		// Which is why the last column is here. The five are independent of each other, but the
		// counts are not: a pair refused on orientation is never asked its age gap, so reading
		// age_gap as a share of all attempts understates it by however much orientation took first.
		int reaching = attempted;

		for (Ineligibility reason : Ineligibility.values()) {
			int count = refusals.getOrDefault(reason, 0);
			out.append("      ").append(String.format("%-12s", reason))
					.append(String.format("%-8d", count)).append(percent(count, refused))
					.append(" of refusals, ").append(percent(count, attempted))
					.append(" of attempts, ").append(percent(count, reaching)).append(" of the ")
					.append(reaching).append(" pairs asked\n");
			reaching -= count;
		}

		// §E7. Everything above this line counts the two generations together, which is how a
		// filter that only bites one of them hides in the total.
		out.append("\n  descent — the same attempts, split by whether the world remembers the pair's "
				+ "parents\n");
		out.append("    the founding stock has none and never will, so kin is unreachable for them; "
				+ "it became reachable when the births ran\n");

		for (Lineage lineage : Lineage.values()) {
			int attempts = attemptedBy.getOrDefault(lineage, 0);
			int matched = scheduledBy.getOrDefault(lineage, 0);
			Map<Ineligibility, Integer> byReason = refusalsBy.get(lineage);

			out.append("    ").append(String.format("%-20s", lineage)).append("attempts ")
					.append(String.format("%-8d", attempts)).append('(')
					.append(percent(attempts, attempted)).append(" of all)  scheduled ")
					.append(matched).append(" (").append(percent(matched, attempts))
					.append(" of them)\n");

			int asked = attempts;

			for (Ineligibility reason : Ineligibility.values()) {
				int count = byReason.getOrDefault(reason, 0);

				if (count > 0) {
					out.append("      ").append(String.format("%-12s", reason))
							.append(String.format("%-8d", count)).append(percent(count, attempts))
							.append(" of these attempts, ").append(percent(count, asked))
							.append(" of the ").append(asked).append(" still asked\n");
				}

				asked -= count;
			}
		}

		int kin = refusals.getOrDefault(Ineligibility.KIN, 0);
		out.append("    kin refusals    ").append(kin).append(" in all, by tie\n");

		for (KinTie tie : KinTie.values()) {
			int count = kinTies.getOrDefault(tie, 0);
			out.append("      ").append(String.format("%-26s", tie))
					.append(String.format("%-8d", count)).append(percent(count, kin))
					.append(" of kin refusals\n");
		}

		// The couple count is the ceiling on what the kin filter can be worked around: a settlement
		// descended from one pair has a second generation who are full siblings to a person, and no
		// number of years and no rate of proposal produces a marriage inside it (§7.2).
		int sitesWithCouples = 0;
		int sitesWithOne = 0;
		int sitesWithTwoOrMore = 0;
		long couplesTotal = 0;
		int mostCouples = 0;

		for (int couples : couplesPerSite) {
			couplesTotal += couples;
			mostCouples = Math.max(mostCouples, couples);
			sitesWithCouples += couples > 0 ? 1 : 0;
			sitesWithOne += couples == 1 ? 1 : 0;
			sitesWithTwoOrMore += couples >= 2 ? 1 : 0;
		}

		out.append("\n  founding couples — distinct parent pairs a settlement's children descend "
				+ "from\n");
		out.append("    sites           ").append(couplesPerSite.size())
				.append("  with any children: ").append(sitesWithCouples).append(" (")
				.append(percent(sitesWithCouples, couplesPerSite.size())).append(")\n");
		out.append("    couples         ").append(couplesTotal).append("  mean per site: ")
				.append(per(couplesTotal, couplesPerSite.size())).append("  per site with any: ")
				.append(per(couplesTotal, sitesWithCouples)).append("  most in one site: ")
				.append(mostCouples).append('\n');
		out.append("    exactly one     ").append(sitesWithOne).append(" of ")
				.append(sitesWithCouples).append(" sites with children (")
				.append(percent(sitesWithOne, sitesWithCouples))
				.append(") — every child there is a full sibling of every other\n");
		out.append("    two or more     ").append(sitesWithTwoOrMore).append(" (")
				.append(percent(sitesWithTwoOrMore, sitesWithCouples))
				.append(") — the only settlements whose second generation has cousins to marry\n");

		if (unattributedCouples > 0) {
			out.append("    unattributed    ").append(unattributedCouples)
					.append(" couples whose child and both parents were all dead at the last year, "
							+ "so no settlement could be read off them\n");
		}

		out.append("\n  the pool\n");
		out.append("    site-years      ").append(siteYears).append("  mean singles: ")
				.append(siteYears == 0 ? "n/a"
						: String.format("%.2f", singlesOverAllSiteYears / (double) siteYears))
				.append("  held <2: ").append(siteYearsUnderTwo).append(" (")
				.append(percent(siteYearsUnderTwo, siteYears)).append(")\n");
		out.append("    with parents    ").append(parentedOverAllSiteYears).append(" of ")
				.append(singlesOverAllSiteYears).append(" singles over all site-years (")
				.append(percent(parentedOverAllSiteYears, singlesOverAllSiteYears))
				.append("); site-years holding any: ").append(siteYearsWithParented).append(" (")
				.append(percent(siteYearsWithParented, siteYears)).append(")\n");
		out.append("    siblings only   ").append(siteYearsTwoParentedOneCouple).append(" of ")
				.append(siteYearsTwoParented)
				.append(" site-years holding two or more parented singles had them all from one "
						+ "couple (")
				.append(percent(siteYearsTwoParentedOneCouple, siteYearsTwoParented))
				.append(") — the gate refuses every pair the site can offer\n");
		out.append("    singles at ").append(FOUNDED_THROUGH).append("  ").append(singlesAtEnd)
				.append(" of ").append(residents).append(" living residents (")
				.append(percent(singlesAtEnd, residents)).append(")\n");
		out.append("    per site by year\n");

		for (int year : MILESTONES) {
			List<Integer> pool = poolAtMilestone.getOrDefault(year, List.of());
			pool.sort(null);

			long held = 0;
			int underTwo = 0;

			for (int singles : pool) {
				held += singles;
				underTwo += singles < 2 ? 1 : 0;
			}

			out.append("      year ").append(String.format("%-4d", year)).append("sites ")
					.append(String.format("%-6d", pool.size())).append("singles ")
					.append(String.format("%-7d", held)).append("mean ")
					.append(String.format("%-7s", pool.isEmpty() ? "n/a"
							: String.format("%.2f", held / (double) pool.size())))
					.append("median ").append(String.format("%-5s", pool.isEmpty() ? "n/a"
							: String.valueOf(pool.get(pool.size() / 2))))
					.append("max ").append(String.format("%-5s", pool.isEmpty() ? "n/a"
							: String.valueOf(pool.getLast())))
					.append("held <2: ").append(String.format("%-8s", underTwo + " ("
							+ percent(underTwo, pool.size()) + ")"));

			long[] parented = parentedAtMilestone.getOrDefault(year, new long[3]);
			out.append("parented ").append(String.format("%-7d", parented[0]))
					.append("sites with 2+ ").append(String.format("%-6d", parented[1]))
					.append("of those, one couple ").append(parented[2]).append(" (")
					.append(percent(parented[2], parented[1])).append(")\n");
		}

		String text = out.toString();
		LOGGER.info("{}", text);

		String path = System.getenv("DWARFCRAFT_MARRIAGE_CENSUS_OUT");

		if (path != null) {
			Files.writeString(Path.of(path), text);
		}
	}

	private static String percent(long count, long total) {
		return total == 0 ? "n/a" : String.format("%.1f%%", 100.0 * count / total);
	}

	private static String per(long count, long total) {
		return total == 0 ? "n/a" : String.format("%.2f", count / (double) total);
	}

	private static int sum(Iterable<Integer> values) {
		int total = 0;

		for (int value : values) {
			total += value;
		}

		return total;
	}
}
