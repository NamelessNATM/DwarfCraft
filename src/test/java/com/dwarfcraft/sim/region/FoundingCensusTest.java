package com.dwarfcraft.sim.region;

import static org.junit.jupiter.api.Assertions.assertFalse;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.actor.ActorCategories;
import com.dwarfcraft.sim.actor.ActorRoster;
import com.dwarfcraft.sim.figure.Counters;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.LinkKind;
import com.dwarfcraft.sim.figure.ShippedCounters;
import com.dwarfcraft.sim.harness.CensusRecord;
import com.dwarfcraft.sim.name.ShippedNameTypes;
import com.dwarfcraft.sim.region.GeneratedRegion.PendingFigure;
import com.dwarfcraft.sim.figure.Relationship;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;
import com.dwarfcraft.sim.orientation.Attraction;
import com.dwarfcraft.sim.orientation.Orientation;
import com.dwarfcraft.sim.orientation.Orientations;
import com.dwarfcraft.sim.population.PopulationPoolData.Headcount;
import com.dwarfcraft.sim.quota.Quotas;
import com.dwarfcraft.sim.race.Race;
import com.dwarfcraft.sim.race.ShippedRaces;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.seed.RegionSeeds;
import com.dwarfcraft.sim.skeleton.Skeleton;
import com.dwarfcraft.sim.skeleton.SkeletonGenerator;
import com.dwarfcraft.sim.sizing.WorldShape;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * A census of a whole founding at the shipped dials, reported rather than asserted.
 *
 * <p>Not a test of behaviour: nothing here fails on a number, because the point is to read what a
 * founding now produces after a change to who dies and when. What it asserts is only that the run
 * happened — a census over an empty world would report zeroes that look like findings.
 *
 * <p><b>Off unless asked for.</b> A whole-world founding is minutes of work and {@code build} must
 * stay a build, so it is gated on an environment variable — Gradle inherits the environment into
 * the test JVM and does not forward {@code -D}:
 *
 * <pre>DWARFCRAFT_CENSUS=1 DWARFCRAFT_CENSUS_OUT=/tmp/census.txt \
 *     ./gradlew test --tests '*FoundingCensusTest'</pre>
 *
 * <p>The pass is the production one — {@link RegionSites} and then {@link AnnualPass#standard()}
 * over the span {@link RegionGenerator} runs — with the scope kept before the freeze. The frozen
 * region carries the sites and the people; the bonds and the actor roster live on the scope, and
 * are the two numbers a founding cannot be read from its result alone.
 *
 * <h2>Births, and why they are counted by parentage</h2>
 *
 * <p>This is also where {@code FIGURES_PER_SITE_YEAR} is measured (§E6). A newborn reuses the
 * unexplained profession, so it is indistinguishable from a quota actor by that field — which is
 * correct, since childhood is answered by age. What separates them is descent: a born figure has
 * parent links and a recruited one does not. Both readings are reported — {@link
 * GeneratedRegion.Provenance#BIRTH} as the commit stage sees it, and the {@link LinkKind#MOTHER}
 * links as the ledger records it — because the two disagreeing is itself the finding.
 *
 * <p>The second generation is reported apart from the first. The first is capped by the marriages
 * that already exist; a child reaching its people's adult age enters its site's singles pool, which
 * is the first endogenous source that pool has ever had. Whether the loop compounds or fizzles is
 * what the generation histogram says.
 */
class FoundingCensusTest {
	private static final Logger LOGGER = LoggerFactory.getLogger(DwarfCraft.MOD_ID);

	/**
	 * The seed {@link RegionContentTest} founds at, so the two are reading the same world.
	 *
	 * <p>Overridable by {@code DWARFCRAFT_CENSUS_SEED} — a rate read off one world is one sample,
	 * and {@code SizingConstants} states a spread it can only have got by founding more than one.
	 * The default is the fixed seed, so a census run with no arguments is the same census as before.
	 */
	private static final long WORLD_SEED = seed();

	private static long seed() {
		String override = System.getenv("DWARFCRAFT_CENSUS_SEED");
		return override == null ? 0x5EED_0F_DEC1_5105L : Long.parseLong(override);
	}

	/** The pre-history dial's default, and the span every civilized region runs (§S7.1). */
	private static final int FOUNDED_THROUGH = 300;

	private static final WorldShape SHAPE = WorldShape.DEFAULT;

	/** The shipped per-region beast floor (§A6), to read the census against. */
	private static final int BEAST_FLOOR = Quotas.BEASTS.floor();

	/** The registry the filter reads (§S8.1). Loaded once: the cut asks per figure, per region. */
	private static final Counters DECLARED = ShippedCounters.load();

	/** Years the living headcount is read at, to say when in the three centuries the world empties. */
	private static final int[] MILESTONES = {25, 50, 100, 150, 200, 250, 300};

	@Test
	@EnabledIfEnvironmentVariable(named = "DWARFCRAFT_CENSUS", matches = "1")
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

	/** One region's founding, run the way production runs it, with the scope kept. */
	private static Census found(RegionPos pos, Skeleton skeleton, RegionTables tables) {
		RegionScratch scratch = new RegionScratch(pos, pos.id(WORLD_SEED),
				skeleton.isCivilized(pos), tables);
		CatchUpSpan span = new CatchUpSpan(RegionState.FIRST_YEAR, FOUNDED_THROUGH);

		try (RandomScope region = RandomScope.root(RegionSeeds.derive(WORLD_SEED, pos.x(), pos.z()),
				pos.toString())) {
			try (RandomScope sites = region.push("sites")) {
				RegionSites.found(scratch, skeleton, sites.random());
			}

			AnnualPass.standard().run(scratch, region, span);
		}

		// Read before the freeze: the scope is writable state and the buffer refuses it afterwards.
		RegionScope scope = scratch.scope();
		ActorRoster roster = scope.actors();
		List<Relationship> bonds = scope.relations().all();

		GeneratedRegion founded = scratch.freeze();

		Map<SiteId, Integer> headcount = new LinkedHashMap<>();
		Map<SiteId, Integer> drawn = new LinkedHashMap<>();
		int capacity = 0;

		for (SiteDraft site : founded.sites()) {
			int held = 0;

			for (Headcount race : site.population()) {
				held += race.count();
			}

			headcount.put(site.id(), held);
			capacity += site.capacity();
		}

		Map<Identifier, Integer> deaths = new LinkedHashMap<>();
		int[] livingAt = new int[MILESTONES.length];
		int[] bornBy = new int[MILESTONES.length];
		int living = 0;
		int livingBeasts = 0;
		int beastsEver = 0;
		int wildBorn = 0;
		int slainInFinalYear = 0;
		int lastRecruited = 0;
		int recruited = 0;
		int born = 0;
		int bornReachedAdulthood = 0;
		int marriesNobody = 0;
		int couldMarry = 0;

		Set<FigureId> bornFigures = new HashSet<>();

		for (GeneratedRegion.PendingFigure pending : founded.figures()) {
			FigureDraft draft = pending.draft();

			// A beast comes out of the wilds and out of nobody's headcount (§A6.5), so it is not
			// counted against a site — the pool-remaining figures below are what this change is
			// read from, and charging beasts to a site would hide exactly that. A child names a
			// site too and pays it nothing (§7.1), so the debit follows the provenance and not the
			// presence of an origin; charging one would show a pool draining faster than it did.
			if (pending.from() == GeneratedRegion.Provenance.SETTLEMENT) {
				recruited++;
				pending.origin().ifPresent(origin -> drawn.merge(origin, 1, Integer::sum));
			}

			if (pending.from() == GeneratedRegion.Provenance.BIRTH) {
				born++;
				bornFigures.add(draft.id());

				for (int i = 0; i < MILESTONES.length; i++) {
					bornBy[i] += draft.birthYear() <= MILESTONES[i] ? 1 : 0;
				}

				// The number the second generation depends on: a child who dies before its people's
				// adult age never reaches the singles pool, so it fathers nothing and the loop
				// cannot compound through it. A child still alive at the last year has reached it
				// only if it has lived that long — most of the births are late, and counting the
				// four-year-olds as adults would report a pool that does not exist yet.
				int adultAt = tables.races().get(draft.race()).map(Race::adultAge).orElse(0);
				int reached = Math.min(draft.deathYear().orElse(FOUNDED_THROUGH), FOUNDED_THROUGH)
						- draft.birthYear();
				bornReachedAdulthood += reached >= adultAt ? 1 : 0;
			}

			// One known drag on the couple supply, named rather than discovered as a shortfall: the
			// two axes are independent (§C1), so a figure can land outside the marry bucket on both
			// and marry nobody at all. Derived, not stored, so asking costs the census nothing.
			if (pending.from() != GeneratedRegion.Provenance.WILDS) {
				couldMarry++;
				Optional<Orientation> orientation = tables.races().get(draft.race())
						.map(race -> Orientations.derive(draft.id(), race.orientation()));

				if (orientation.isPresent() && !orientation.get().marries(Attraction.SAME_SEX)
						&& !orientation.get().marries(Attraction.OTHER_SEX)) {
					marriesNobody++;
				}
			}

			if (pending.origin().isEmpty()) {
				wildBorn++;
			}

			lastRecruited = Math.max(lastRecruited,
				roster.standing(draft.id()).map(standing -> standing.sinceYear()).orElse(0));

			for (int i = 0; i < MILESTONES.length; i++) {
				int year = MILESTONES[i];

				if (draft.birthYear() <= year
						&& (draft.deathYear().isEmpty() || draft.deathYear().getAsInt() > year)) {
					livingAt[i]++;
				}
			}

			if (roster.standing(draft.id())
					.filter(standing -> standing.category().equals(ActorCategories.BEAST))
					.isPresent()) {
				beastsEver++;
			}

			if (draft.isDead()) {
				draft.deathCause().ifPresent(cause -> deaths.merge(cause, 1, Integer::sum));

				// A beast killed in the year the pass ends is replaced by the top-up of the year
				// after, which never runs. Counted so that a region under its floor at the last
				// tick can be told apart from one the floor stopped being filled in (§A6.5).
				if (draft.deathYear().orElse(-1) == FOUNDED_THROUGH
						&& roster.standing(draft.id())
								.filter(standing -> standing.category().equals(ActorCategories.BEAST))
								.isPresent()) {
					slainInFinalYear++;
				}

				continue;
			}

			living++;

			if (roster.isIn(draft.id(), ActorCategories.BEAST, FOUNDED_THROUGH)) {
				livingBeasts++;
			}
		}

		List<Integer> remaining = new ArrayList<>();

		for (Map.Entry<SiteId, Integer> site : headcount.entrySet()) {
			remaining.add(site.getValue() - drawn.getOrDefault(site.getKey(), 0));
		}

		Set<FigureId> bonded = new HashSet<>();
		Map<LinkKind, Integer> kinds = new LinkedHashMap<>();
		Map<FigureId, FigureId> mothers = new LinkedHashMap<>();

		// Split by how the link got written, not by what it means: descent goes in through
		// Descent#record two rows at a time and everything else through Relations#relate one at a
		// time, so a fixture reproducing this web has to load the two separately or it writes the
		// right total through the wrong door. They were one number while nothing wrote parentage.
		Set<FigureId> sociallyBonded = new HashSet<>();
		Set<FigureId> descended = new HashSet<>();
		int socialBonds = 0;
		int parentageBonds = 0;

		for (Relationship bond : bonds) {
			bonded.add(bond.from());
			bonded.add(bond.to());
			kinds.merge(bond.kind(), 1, Integer::sum);

			if (bond.kind().parental()) {
				parentageBonds++;
				descended.add(bond.from());
				descended.add(bond.to());
			} else {
				socialBonds++;
				sociallyBonded.add(bond.from());
				sociallyBonded.add(bond.to());
			}

			// Parentage is stored on the child naming the parent, one shape and no second copy
			// (LinkKind's note), so this is the whole of the region's descent read from one kind.
			if (bond.kind() == LinkKind.MOTHER) {
				mothers.put(bond.from(), bond.to());
			}
		}

		// Births by parentage rather than by profession: a newborn's profession is a quota actor's
		// (§E6), and the mother link is what tells the two apart.
		Map<Integer, Integer> generations = new LinkedHashMap<>();

		for (FigureId child : mothers.keySet()) {
			generations.merge(generation(child, mothers, bornFigures), 1, Integer::sum);
		}

		// What the commit stage would keep (§S7.4). Bonds are counted against this rather than
		// against everyone the pass simulated, because a bond survives the cut its endpoints do not
		// (§5.2) — the ratio the byte-cost fixture needs is links per *recorded* figure, and the
		// two denominators differ by an order of magnitude.
		List<PendingFigure> kept =
				NotabilityFilter.declaredBy(() -> DECLARED).select(founded.figures(), bonds);

		// Why each survivor survived, because the total alone cannot tell a filter that selects on
		// one trace from a filter that selects on all of them (F2). A dead figure can qualify under
		// more than one counter, so these overlap and do not sum to the total.
		int keptAlive = 0;
		int keptByLineageAlone = 0;
		int keptCivilized = 0;
		int keptBeasts = 0;
		Map<Identifier, Integer> keptByTrace = new LinkedHashMap<>();

		for (PendingFigure figure : kept) {
			FigureDraft draft = figure.draft();

			// Split the way the sizing estimate splits the population it multiplies: a settlement's
			// people scale with sites and a region's beasts with regions (§A6.5), so one blended
			// survival share would only be the truth at the density that has a site to a region.
			if (figure.from() == GeneratedRegion.Provenance.WILDS) {
				keptBeasts++;
			} else {
				keptCivilized++;
			}

			if (draft.deathYear().isEmpty()) {
				keptAlive++;
				continue;
			}

			boolean traced = false;

			for (Identifier trace : DECLARED.ids()) {
				if (draft.deeds().count(trace) > 0) {
					keptByTrace.merge(trace, 1, Integer::sum);
					traced = true;
				}
			}

			if (!traced) {
				keptByLineageAlone++;
			}
		}

		return new Census(founded.sites().size(), capacity, sum(headcount.values()), remaining,
			founded.figures().size(), kept.size(), keptAlive, keptByLineageAlone,
			keptCivilized, keptBeasts, keptByTrace,
			living, livingBeasts, beastsEver, wildBorn,
			slainInFinalYear, bonds.size(), bonded.size(), socialBonds, sociallyBonded.size(),
			parentageBonds, descended.size(), kinds, lastRecruited, livingAt, deaths,
			recruited, born, mothers.size(), bornReachedAdulthood, marriesNobody, couldMarry,
			bornBy, generations);
	}

	/**
	 * How far down the descent {@code child} sits: 1 for a child of the founding stock, 2 for a
	 * child of one of those, and so on.
	 *
	 * <p>Walked rather than recursed, and bounded by the figures the region holds, so a cycle in the
	 * links stops the census rather than the stack. Descent cannot cycle — a mother is always older
	 * — but a census that hung would be read as a founding that hung.
	 */
	private static int generation(FigureId child, Map<FigureId, FigureId> mothers,
			Set<FigureId> born) {
		int depth = 1;
		FigureId walked = child;

		while (depth <= mothers.size()) {
			FigureId mother = mothers.get(walked);

			if (mother == null || !born.contains(mother)) {
				return depth;
			}

			walked = mother;
			depth++;
		}

		throw new IllegalStateException("descent from " + child.display() + " does not reach the "
				+ "founding stock in " + mothers.size() + " steps; the parent links hold a cycle");
	}

	/** One region's founding, counted. */
	private record Census(int sites, int capacity, int foundedHeadcount, List<Integer> poolRemaining,
			int figures, int notable, int keptAlive, int keptByLineageAlone,
			int keptCivilized, int keptBeasts,
			Map<Identifier, Integer> keptByTrace,
			int living, int livingBeasts, int beastsEver, int wildBorn,
			int slainInFinalYear, int bonds, int bondedFigures, int socialBonds,
			int sociallyBondedFigures, int parentageBonds, int descendedFigures,
			Map<LinkKind, Integer> bondKinds,
			int lastRecruited, int[] livingAt, Map<Identifier, Integer> deaths, int recruited,
			int born, int byParentage, int bornReachedAdulthood, int marriesNobody, int couldMarry,
			int[] bornBy, Map<Integer, Integer> generations) {
	}

	private static void report(List<Census> censuses, int civilizedRegions, long millis)
			throws IOException {
		int sites = 0;
		int capacity = 0;
		int founded = 0;
		int figures = 0;
		int notable = 0;
		int keptAlive = 0;
		int keptByLineageAlone = 0;
		int keptCivilized = 0;
		int keptBeasts = 0;
		Map<Identifier, Integer> keptByTrace = new TreeMap<>();
		int living = 0;
		int livingBeasts = 0;
		int beastsEver = 0;
		int wildBorn = 0;
		int belowFloor = 0;
		int belowFloorExplained = 0;
		int bonds = 0;
		int bondedFigures = 0;
		int socialBonds = 0;
		int sociallyBondedFigures = 0;
		int parentageBonds = 0;
		int descendedFigures = 0;
		int regionsWithSites = 0;
		int regionsWithBonds = 0;
		int exhausted = 0;
		int poolRemaining = 0;

		int recruited = 0;
		int born = 0;
		int byParentage = 0;
		int bornReachedAdulthood = 0;
		int marriesNobody = 0;
		int couldMarry = 0;
		int regionsWithABirth = 0;
		int mostBornInOneRegion = 0;

		List<Integer> remaining = new ArrayList<>();
		Map<Identifier, Integer> deaths = new LinkedHashMap<>();
		Map<LinkKind, Integer> bondKinds = new LinkedHashMap<>();
		Map<Integer, Integer> generations = new TreeMap<>();
		int[] livingAt = new int[MILESTONES.length];
		int[] bornBy = new int[MILESTONES.length];
		int lastRecruited = 0;

		for (Census census : censuses) {
			lastRecruited = Math.max(lastRecruited, census.lastRecruited());

			for (int i = 0; i < MILESTONES.length; i++) {
				livingAt[i] += census.livingAt()[i];
				bornBy[i] += census.bornBy()[i];
			}

			recruited += census.recruited();
			born += census.born();
			byParentage += census.byParentage();
			bornReachedAdulthood += census.bornReachedAdulthood();
			marriesNobody += census.marriesNobody();
			couldMarry += census.couldMarry();
			regionsWithABirth += census.born() > 0 ? 1 : 0;
			mostBornInOneRegion = Math.max(mostBornInOneRegion, census.born());
			census.generations().forEach((depth, count) ->
					generations.merge(depth, count, Integer::sum));

			sites += census.sites();
			capacity += census.capacity();
			founded += census.foundedHeadcount();
			figures += census.figures();
			notable += census.notable();
			keptAlive += census.keptAlive();
			keptByLineageAlone += census.keptByLineageAlone();
			keptCivilized += census.keptCivilized();
			keptBeasts += census.keptBeasts();
			census.keptByTrace().forEach((trace, count) ->
					keptByTrace.merge(trace, count, Integer::sum));
			living += census.living();
			livingBeasts += census.livingBeasts();
			beastsEver += census.beastsEver();
			wildBorn += census.wildBorn();

			if (census.sites() > 0 && census.livingBeasts() < BEAST_FLOOR) {
				belowFloor++;

				if (census.livingBeasts() + census.slainInFinalYear() >= BEAST_FLOOR) {
					belowFloorExplained++;
				}
			}

			bonds += census.bonds();
			bondedFigures += census.bondedFigures();
			socialBonds += census.socialBonds();
			sociallyBondedFigures += census.sociallyBondedFigures();
			parentageBonds += census.parentageBonds();
			descendedFigures += census.descendedFigures();
			census.bondKinds().forEach((kind, count) -> bondKinds.merge(kind, count, Integer::sum));
			regionsWithSites += census.sites() > 0 ? 1 : 0;
			regionsWithBonds += census.bonds() > 0 ? 1 : 0;
			remaining.addAll(census.poolRemaining());

			for (int left : census.poolRemaining()) {
				poolRemaining += left;
				exhausted += left == 0 ? 1 : 0;
			}

			census.deaths().forEach((cause, count) -> deaths.merge(cause, count, Integer::sum));
		}

		remaining.sort(null);

		StringBuilder out = new StringBuilder("founding census\n");
		out.append("  seed              0x").append(Long.toHexString(WORLD_SEED)).append('\n');
		out.append("  dials             ").append(SHAPE).append(", ").append(FOUNDED_THROUGH)
				.append(" years\n");
		out.append("  wall clock        ").append(millis).append(" ms\n");
		out.append("  civilized regions ").append(civilizedRegions).append(" (")
				.append(regionsWithSites).append(" hold a site)\n");
		out.append("  sites             ").append(sites).append("  capacity ").append(capacity)
				.append("  founded holding ").append(founded).append('\n');
		out.append("  figures           ").append(figures).append("  living at ")
				.append(FOUNDED_THROUGH).append(": ").append(living).append("  dead: ")
				.append(figures - living).append('\n');
		out.append("  figures/site-year ").append(perSiteYear(figures, sites))
				.append("  recruited: ").append(perSiteYear(recruited, sites))
				.append("  born: ").append(perSiteYear(born, sites))
				.append("  civilized: ").append(perSiteYear(recruited + born, sites)).append('\n');

		// The two rates SizingConstants carries, and the reason they are two: a settlement's people
		// scale with settlements and a region's monsters scale with regions, so a composite rate per
		// site-year is only the truth at the density that has one site to a region.
		out.append("  beasts/region-yr  ").append(perSiteYear(beastsEver, civilizedRegions))
				.append(" (the floor is regional, so this is what does not scale with sites)\n");
		out.append("  pool remaining    ").append(poolRemaining).append(" of ").append(founded)
				.append("  exhausted sites: ").append(exhausted).append(" of ").append(sites)
				.append('\n');

		if (!remaining.isEmpty()) {
			out.append("  pool per site     min ").append(remaining.getFirst()).append("  median ")
					.append(remaining.get(remaining.size() / 2)).append("  max ")
					.append(remaining.getLast()).append('\n');
		}

		out.append("  last recruit      year ").append(lastRecruited)
				.append(" (the year the last site ran out)\n");
		out.append("  living at year   ");

		for (int i = 0; i < MILESTONES.length; i++) {
			out.append(' ').append(MILESTONES[i]).append(':').append(livingAt[i]);
		}

		out.append('\n');
		out.append("  births  (the shipped race adult age is what a child has to reach, §4.2)\n");
		out.append("    born            ").append(born).append(" of ").append(figures)
				.append(" figures (").append(percent(born, figures)).append("); by parentage: ")
				.append(byParentage)
				.append(byParentage == born ? " (agrees)" : " (DISAGREES with the provenance)")
				.append('\n');
		out.append("    regions with    ").append(regionsWithABirth).append(" of ")
				.append(civilizedRegions).append("; most in one region: ").append(mostBornInOneRegion)
				.append('\n');
		out.append("    reached adult   ").append(bornReachedAdulthood).append(" of ").append(born)
				.append(" (").append(percent(bornReachedAdulthood, born))
				.append(") lived to their people's adult age and entered the singles pool\n");
		out.append("    born by year    ");

		for (int i = 0; i < MILESTONES.length; i++) {
			out.append(' ').append(MILESTONES[i]).append(':').append(bornBy[i]);
		}

		out.append("  (cumulative)\n");
		out.append("    born in span    ");

		for (int i = 0; i < MILESTONES.length; i++) {
			out.append(' ').append(i == 0 ? 0 : MILESTONES[i - 1]).append('-').append(MILESTONES[i])
					.append(':').append(bornBy[i] - (i == 0 ? 0 : bornBy[i - 1]));
		}

		out.append("  (the shape: a flood accelerates, a plausible one does not)\n");
		out.append("    generations     ");

		if (generations.isEmpty()) {
			out.append("none");
		} else {
			generations.forEach((depth, count) ->
					out.append(" gen").append(depth).append(':').append(count));
		}

		out.append("  (gen2 is a child of a child — the endogenous loop, §E6)\n");
		out.append("    marries nobody  ").append(marriesNobody).append(" of ").append(couldMarry)
				.append(" civilized figures (").append(percent(marriesNobody, couldMarry))
				.append(") are outside the marry bucket on both axes (§C1) — a real cut in the "
						+ "couple supply, and DF's own distribution\n");

		out.append("  beasts            living at ").append(FOUNDED_THROUGH).append(": ")
				.append(livingBeasts).append("  ever stood as one: ").append(beastsEver)
				.append("  of ").append(figures).append(" figures (")
				.append(figures == 0 ? "n/a" : String.format("%.1f%%", 100.0 * beastsEver / figures))
				.append(")\n");
		out.append("  out of the wilds  ").append(wildBorn)
				.append(" (bodies no settlement paid for, \u00a7A6.5)\n");
		out.append("  beast floor       ").append(BEAST_FLOOR).append(" per region; ")
				.append(belowFloor).append(" regions below it at year ").append(FOUNDED_THROUGH)
				.append(", ").append(belowFloorExplained)
				.append(" of those lost one in the final year\n");
		out.append("  notable           ").append(notable).append(" of ").append(figures)
				.append(" (").append(percent(notable, figures))
				.append(") would survive the commit cut (§S7.4)\n");
		out.append("    of the people   ").append(keptCivilized).append(" of ")
				.append(recruited + born).append(" (").append(percent(keptCivilized, recruited + born))
				.append(" of a settlement's own accumulation reaches the ledger)\n");
		out.append("    of the beasts   ").append(keptBeasts).append(" of ").append(wildBorn)
				.append(" (").append(percent(keptBeasts, wildBorn))
				.append(" — the two shares are separate for the same reason the two rates are)\n");
		out.append("    still alive     ").append(keptAlive).append(" (")
				.append(percent(keptAlive, notable)).append(" of the kept)\n");
		out.append("    ancestry only   ").append(keptByLineageAlone).append(" (")
				.append(percent(keptByLineageAlone, notable))
				.append(") — dead, untraced, kept because a survivor descends from them (§S7.5)\n");
		out.append("    by trace        ");

		if (keptByTrace.isEmpty()) {
			out.append("none — every survivor is alive or an ancestor");
		} else {
			keptByTrace.forEach((trace, count) ->
					out.append(' ').append(trace.getPath()).append(':').append(count));
		}

		out.append('\n');
		out.append("  (the traces are the counter registry, §S8.1; a dead figure can hold more than\n");
		out.append("   one, so these overlap and do not sum to the kept total)\n");
		out.append("  bonds             ").append(bonds).append("  figures in one: ")
				.append(bondedFigures).append("  regions with any: ").append(regionsWithBonds)
				.append('\n');
		out.append("  bonds per figure  ").append(figures == 0 ? "n/a"
						: String.format("%.2f", bonds / (double) figures))
				.append(" simulated, ").append(notable == 0 ? "n/a"
						: String.format("%.2f", bonds / (double) notable))
				.append(" recorded (what the byte-cost fixture loads)\n");
		out.append("    social          ").append(socialBonds).append(" over ")
				.append(sociallyBondedFigures).append(" figures (written one at a time through "
						+ "Relations#relate)\n");
		out.append("    parentage       ").append(parentageBonds).append(" over ")
				.append(descendedFigures).append(" figures (written two at a time through "
						+ "Descent#record)\n");
		out.append("  bonds/region      ").append(civilizedRegions == 0 ? "n/a"
						: String.format("%.1f", bonds / (double) civilizedRegions))
				.append(" over all civilized, ").append(regionsWithBonds == 0 ? "n/a"
						: String.format("%.1f", bonds / (double) regionsWithBonds))
				.append(" over those holding any\n");
		out.append("  bonds by kind\n");

		int total = bonds;
		bondKinds.forEach((kind, count) -> out.append("    ").append(kind.getSerializedName())
				.append(' ').append(count).append(" (").append(total == 0 ? "n/a"
						: String.format("%.1f%%", 100.0 * count / total)).append(")\n"));
		out.append("  deaths by cause\n");

		deaths.forEach((cause, count) ->
				out.append("    ").append(cause).append(' ').append(count).append('\n'));

		String text = out.toString();
		LOGGER.info("{}", text);

		String path = System.getenv("DWARFCRAFT_CENSUS_OUT");

		if (path != null) {
			Files.writeString(Path.of(path), text);
		}

		writeRecord(civilizedRegions, sites, figures, notable, living, bonds, bondedFigures,
				socialBonds, sociallyBondedFigures, parentageBonds, descendedFigures,
				recruited + born, wildBorn, keptCivilized, keptBeasts, bondKinds);
	}

	/**
	 * The machine-readable half of the census: the counts another fixture has to multiply by, in a
	 * file it can read.
	 *
	 * <p><b>Why this exists.</b> The byte-cost fixture used to carry the bonds-per-figure ratio as a
	 * literal with a javadoc quoting the census that produced it. A javadoc cannot be re-run, so the
	 * literal survived two changes to the population it described — the births landing and then the
	 * notability cut widening (F2) — and stayed plausible through both. A number read out of a file
	 * that a census run rewrites cannot go stale that way: it is either the current census's or it
	 * fails to load.
	 *
	 * <p><b>Written only for the shipped world.</b> A run at {@code DWARFCRAFT_CENSUS_SEED} is a
	 * second sample of a rate, not a new description of the world the constants describe, so it
	 * leaves the record alone rather than overwriting it with one seed's draw.
	 *
	 * <p>The record carries the counter registry it was taken under, which is what {@link
	 * com.dwarfcraft.sim.harness.CensusRecord} refuses to load a mismatch of: the cut selects on
	 * those ids, so a change to them is exactly a change to how many figures a save holds.
	 */
	private static void writeRecord(int civilizedRegions, int sites, int figures, int notable,
			int living, int bonds, int bondedFigures, int socialBonds, int sociallyBondedFigures,
			int parentageBonds, int descendedFigures, int civilized, int beasts,
			int recordedCivilized, int recordedBeasts,
			Map<LinkKind, Integer> bondKinds) throws IOException {
		if (WORLD_SEED != 0x5EED_0F_DEC1_5105L || !SHAPE.equals(WorldShape.DEFAULT)
				|| FOUNDED_THROUGH != 300) {
			LOGGER.info("census record not rewritten: this run is not the shipped seed and dials");
			return;
		}

		StringBuilder out = new StringBuilder();
		out.append("# The founding census, as numbers rather than prose. Rewritten by a census run\n");
		out.append("# at the shipped seed and dials; do not hand-edit — re-run the census instead:\n");
		out.append("#\n");
		out.append("#   DWARFCRAFT_CENSUS=1 ./gradlew test --tests '*FoundingCensusTest'\n");
		out.append("#\n");
		out.append("# Read by CensusRecord, which refuses a record taken under a different counter\n");
		out.append("# registry than the one the build ships (§S8.1) — the cut selects on those ids.\n");
		out.append("seed=0x").append(Long.toHexString(WORLD_SEED)).append('\n');
		out.append("dials=").append(SHAPE).append('\n');
		out.append("years=").append(FOUNDED_THROUGH).append('\n');
		out.append("regions.civilized=").append(civilizedRegions).append('\n');
		out.append("sites=").append(sites).append('\n');
		out.append("figures.simulated=").append(figures).append('\n');
		out.append("figures.recorded=").append(notable).append('\n');
		out.append("figures.living=").append(living).append('\n');
		out.append("figures.civilized=").append(civilized).append('\n');
		out.append("figures.beasts=").append(beasts).append('\n');
		out.append("figures.recorded.civilized=").append(recordedCivilized).append('\n');
		out.append("figures.recorded.beasts=").append(recordedBeasts).append('\n');
		out.append("bonds=").append(bonds).append('\n');
		out.append("bonds.figures=").append(bondedFigures).append('\n');
		out.append("bonds.social=").append(socialBonds).append('\n');
		out.append("bonds.social.figures=").append(sociallyBondedFigures).append('\n');
		out.append("bonds.parentage=").append(parentageBonds).append('\n');
		out.append("bonds.parentage.figures=").append(descendedFigures).append('\n');

		// The mix, because a kind is a serialized string on every row and "deceased_spouse" is not
		// "friend" to gzip. A fixture writing the census's totals in the wrong proportions measures
		// a store that does not exist.
		List<String> mix = new ArrayList<>();

		for (LinkKind kind : LinkKind.values()) {
			int held = bondKinds.getOrDefault(kind, 0);

			if (held > 0) {
				mix.add(kind.getSerializedName() + ":" + held);
			}
		}

		out.append("bonds.kinds=").append(String.join(",", mix)).append('\n');

		List<String> traces = new ArrayList<>();

		for (Identifier trace : DECLARED.ids()) {
			traces.add(trace.toString());
		}

		traces.sort(null);
		out.append("traces=").append(String.join(",", traces)).append('\n');

		Path record = Path.of(CensusRecord.PATH);
		Files.createDirectories(record.getParent());
		Files.writeString(record, out.toString());
		LOGGER.info("census record rewritten: {}", record.toAbsolutePath());
	}

	private static String percent(long count, long total) {
		return total == 0 ? "n/a" : String.format("%.1f%%", 100.0 * count / total);
	}

	/** The number {@code SizingConstants.FIGURES_PER_SITE_YEAR} is, to the precision it is read at. */
	private static String perSiteYear(long figures, int sites) {
		return sites == 0 ? "n/a" : String.format("%.4f", figures / (double) sites / FOUNDED_THROUGH);
	}

	private static int sum(Iterable<Integer> values) {
		int total = 0;

		for (int value : values) {
			total += value;
		}

		return total;
	}
}
