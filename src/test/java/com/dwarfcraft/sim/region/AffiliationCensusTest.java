package com.dwarfcraft.sim.region;

import static org.junit.jupiter.api.Assertions.assertFalse;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.actor.ActorRosterData;
import com.dwarfcraft.sim.artifact.ArtifactLedger;
import com.dwarfcraft.sim.artifact.ArtifactLedgerData;
import com.dwarfcraft.sim.birth.ConceptionQueue;
import com.dwarfcraft.sim.birth.ConceptionQueueData;
import com.dwarfcraft.sim.birth.PregnancyQueue;
import com.dwarfcraft.sim.birth.PregnancyQueueData;
import com.dwarfcraft.sim.ethics.ShippedRegistries;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.figure.RelationLedger;
import com.dwarfcraft.sim.figure.RelationLedgerData;
import com.dwarfcraft.sim.figure.TombstoneLedgerData;
import com.dwarfcraft.sim.harness.PooledRegionStorage;
import com.dwarfcraft.sim.history.Chronicle;
import com.dwarfcraft.sim.history.CivFounder;
import com.dwarfcraft.sim.history.CivFounding;
import com.dwarfcraft.sim.history.EntityLinkKind;
import com.dwarfcraft.sim.history.FigureEntityLink;
import com.dwarfcraft.sim.history.FoundingAbort;
import com.dwarfcraft.sim.history.FoundingAttempts;
import com.dwarfcraft.sim.history.FoundingWatch;
import com.dwarfcraft.sim.history.RejectPolicy;
import com.dwarfcraft.sim.history.WorldHistory;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;
import com.dwarfcraft.sim.marriage.MarriageQueue;
import com.dwarfcraft.sim.marriage.MarriageQueueData;
import com.dwarfcraft.sim.name.ShippedNameTypes;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.race.CivTemplates;
import com.dwarfcraft.sim.race.ShippedCivTemplates;
import com.dwarfcraft.sim.race.ShippedRaces;
import com.dwarfcraft.sim.seed.RegionSeeds;
import com.dwarfcraft.sim.sizing.CivilizationCount;
import com.dwarfcraft.sim.sizing.WorldShape;
import com.dwarfcraft.sim.skeleton.Skeleton;
import com.dwarfcraft.sim.skeleton.SkeletonGenerator;
import com.dwarfcraft.sim.territory.Territory;
import com.dwarfcraft.sim.work.ContentLedger;
import com.dwarfcraft.sim.work.ContentLedgerData;
import com.dwarfcraft.sim.work.CopyLedger;
import com.dwarfcraft.sim.work.CopyLedgerData;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A census of <b>who a founded world's people belong to</b>, reported rather than asserted (V5.1b).
 *
 * <p>Not a test of behaviour: nothing here fails on a number. What it asserts is only that the run
 * happened — a census over a world that founded nothing would report zeroes that read as findings.
 *
 * <h2>The column this exists for</h2>
 *
 * <p>V5.1b seeds a founded site's residents with the civilization holding their ground, at the
 * commit, once. The worry that census is for is that "at founding" and "the population" are not the
 * same set: a site is founded with a headcount and no names, and every name it ever has is drawn out
 * of that headcount <em>per site-year</em>, for three centuries. If the seed reaches the founding
 * stock and not the per-year recruits, then most of the civilized population still belongs to
 * nothing, their children inherit nothing (V5.1a copies the mother's answer), and the member gate
 * refuses nearly everybody for every seat — which looks from the outside exactly like a world with
 * no heirs.
 *
 * <p>So the seeded population is broken down by <em>how the figure arrived</em>: a civilization's own
 * founders (§59.6, §59.7), somebody recruited out of a settlement's headcount by the profession door
 * (§S3.2, §S3.4), and somebody born (§7.1). Three doors, three columns, and a seed that reached one
 * of them and not the others is the finding.
 *
 * <p>The links are read beside the records, because they are what the gate actually reads: the
 * ledger's {@code primaryEntity} and world history's {@link EntityLinkKind#MEMBER} link are written
 * off one value at the commit, and the two disagreeing is itself a finding.
 *
 * <h2>What is run</h2>
 *
 * <p>The shipped founding, in the order production runs it: {@link SkeletonGenerator}, then the
 * civilization placement inside the shipped reject loop, then every civilized region through
 * {@link RegionGenerator} and {@link RegionCommitter} by way of {@link RegionFounding}'s own seam —
 * the same one {@code RegionFounding#foundAll(MinecraftServer, int, Progress)} resolves to, with
 * {@link NotabilityFilter#everyone()} because §S7.4 keeps everyone at founding, and with
 * {@link RegionOwners#holding} over the territory the placement stamped.
 *
 * <p>Two substitutions, both of them the ones {@code CivilizationCountCensusTest} already makes and
 * for the same reason — there is no level here to ask: the ground is {@link TestGround#EVERYWHERE}
 * and the survey is {@link com.dwarfcraft.sim.region.RegionSurvey#UNSURVEYED}, so where the
 * civilizations were seated is terrain-blind. What that moves is <em>which</em> regions are held; it
 * cannot move whether a resident of a held region is seeded, which is the whole of what is measured.
 *
 * <p><b>Off unless asked for.</b> This founds every settlement of six hundred-odd regions through
 * three centuries and {@code build} must stay a build, so it is gated on an environment variable —
 * Gradle inherits the environment into the test JVM and does not forward {@code -D}:
 *
 * <pre>DWARFCRAFT_AFFILIATION_CENSUS=1 DWARFCRAFT_AFFILIATION_CENSUS_OUT=/tmp/affiliation.txt \
 *     ./gradlew test --tests '*AffiliationCensusTest' --rerun</pre>
 *
 * <p>{@code --rerun} because an environment variable is not a task input: a second census is
 * otherwise reported UP-TO-DATE and the previous run's numbers stay on disk looking current.
 */
class AffiliationCensusTest {
	private static final Logger LOGGER = LoggerFactory.getLogger(DwarfCraft.MOD_ID);

	/** The seed every other census in the tree founds at, so they are reading one world. */
	private static final long WORLD_SEED = 0x5EED_0F_DEC1_5105L;

	private static final WorldShape SHAPE = WorldShape.DEFAULT;

	/** The pre-history dial's default, and the span every civilized region runs (§S7.1). */
	private static final int FOUNDED_THROUGH = 300;

	@Test
	@EnabledIfEnvironmentVariable(named = "DWARFCRAFT_AFFILIATION_CENSUS", matches = "1")
	void report() throws IOException {
		RegionTables tables = RegionTables.of(
				ShippedLexicon.load(), ShippedNameTypes.load(), ShippedRaces.load());
		Skeleton skeleton = SkeletonGenerator.generate(WORLD_SEED, SHAPE.over(FOUNDED_THROUGH));
		List<RegionPos> civilized = skeleton.extent().ordered();

		assertFalse(civilized.isEmpty(), "the skeleton civilized nothing; a census of it would "
				+ "report a world that was never founded");

		long started = System.nanoTime();

		// The world tier's half of the founding, committed into the same chronicle the region half
		// commits into — the civilizations, their reigns and offices, and the founder links. This
		// stands in for CivFounding#commit, which needs a server for the stores it writes to; what
		// is left out of it is the ledger mint and the actor roster, neither of which this census
		// reads. The founders' own membership is written here, exactly as it is there.
		Chronicle chronicle = Chronicle.inMemory(WorldHistory.EMPTY);
		CivFounding.Roster roster = place(skeleton, tables);
		Territory territory = Territory.EMPTY;
		int founders = 0;
		int foundersAffiliated = 0;

		for (CivFounder.Founding founding : roster.founded()) {
			territory = territory.with(founding.civilization().id(), founding.claim());

			for (FigureEntityLink bond : founding.bonds()) {
				chronicle.record(bond);
			}

			chronicle.record(founding.civilization());
			chronicle.record(founding.reign());
			chronicle.record(founding.office());

			for (FigureDraft named : founding.roster()) {
				founders++;
				foundersAffiliated += named.primaryEntity().isPresent() ? 1 : 0;
			}
		}

		int owned = 0;
		int contested = 0;

		for (RegionPos pos : civilized) {
			List<CivId> claimants = territory.claimants(pos);
			owned += claimants.size() == 1 ? 1 : 0;
			contested += claimants.size() > 1 ? 1 : 0;
		}

		// How each figure reached the commit, tallied on the worker that produced it: the report's
		// own columns count what the commit *did* with them, and the difference between the two is
		// how many the region tier produced that the commit turned away.
		Arrivals arrivals = new Arrivals();
		PopulationPoolData pools = new PopulationPoolData();
		ContentLedger content = new ContentLedger(new ContentLedgerData());

		RegionCommitter committer = new RegionCommitter(
				new FigureLedger(new FigureLedgerData(), new TombstoneLedgerData(),
						new PooledRegionStorage(pools)),
				chronicle, content, new CopyLedger(content, new CopyLedgerData()),
				new ArtifactLedger(new ArtifactLedgerData()),
				new RelationLedger(new RelationLedgerData()),
				new MarriageQueue(new MarriageQueueData()),
				new ConceptionQueue(new ConceptionQueueData()),
				new PregnancyQueue(new PregnancyQueueData()), new ActorRosterData(), pools,
				NotabilityFilter.everyone(), RegionOwners.holding(territory));

		RegionFounding.Report founding;

		try (RegionGenerationPool pool = new RegionGenerationPool(RegionGenerationPool.MAX_WORKERS,
				() -> tables,
				(pos, seed, owed, passTables) ->
						arrivals.count(RegionGenerator.generate(pos, seed, skeleton, owed, passTables)))) {
			founding = RegionFounding.foundAll(civilized,
					pos -> RegionSeeds.derive(WORLD_SEED, pos.x(), pos.z()), FOUNDED_THROUGH, pool,
					committer, new RegionStateData(), RegionFounding.Progress.none());
		}

		report(new Census(civilized.size(), owned, contested, roster.size(), founders,
				foundersAffiliated, arrivals, founding.commits(), chronicle.state()),
			(System.nanoTime() - started) / 1_000_000L);
	}

	/**
	 * The shipped placement, inside the shipped reject loop (§S3.2.4, §S3.3) — the same call
	 * {@code CivFounding#found} makes, with no years attached, because this census runs the region
	 * tier's years rather than the world tier's.
	 */
	private static CivFounding.Roster place(Skeleton skeleton, RegionTables tables) {
		CivTemplates templates = ShippedCivTemplates.load();
		int asked = CivilizationCount.defaultFor(SHAPE);

		return FoundingAttempts.found(WORLD_SEED, RejectPolicy.DEFAULT, FoundingAbort.never(),
				FoundingWatch.none(),
				(stream, attempt) -> CivFounding.place(WORLD_SEED, 0, asked, tables, templates,
						ShippedRegistries.values(), skeleton.extent(), RegionSurvey.UNSURVEYED,
						TestGround.EVERYWHERE, stream),
				FoundingAttempts.Years.none()).world();
	}

	/**
	 * How the region tier's people arrived, counted before the commit sees them.
	 *
	 * <p>Written from generation workers, so the counters are atomic: several regions are in flight
	 * at once and a plain int would report a number that is merely close.
	 */
	private static final class Arrivals {
		private final AtomicInteger recruited = new AtomicInteger();
		private final AtomicInteger born = new AtomicInteger();

		private GeneratedRegion count(GeneratedRegion region) {
			for (GeneratedRegion.PendingFigure pending : region.figures()) {
				switch (pending.from()) {
					case SETTLEMENT -> recruited.incrementAndGet();
					case BIRTH -> born.incrementAndGet();
					case WILDS -> {
						// A beast belongs to nobody by construction (§A6.5); the commit
						// report counts them and nothing here needs a second copy.
					}
				}
			}

			return region;
		}

		private int recruited() {
			return recruited.get();
		}

		private int born() {
			return born.get();
		}
	}

	private record Census(int civilizedRegions, int ownedRegions, int contestedRegions,
			int civilizations, int founders, int foundersAffiliated, Arrivals arrivals,
			RegionCommitter.CommitReport commits, WorldHistory history) {
	}

	private static void report(Census census, long millis) throws IOException {
		int recruited = census.arrivals().recruited();
		int born = census.arrivals().born();
		int links = census.history().links().size();
		int members = 0;

		for (FigureEntityLink link : census.history().links()) {
			members += link.kind() == EntityLinkKind.MEMBER ? 1 : 0;
		}

		RegionCommitter.CommitReport commits = census.commits();
		int seeded = census.foundersAffiliated() + commits.residentsSeeded()
				+ commits.childrenSeeded();
		int civilizedFigures = census.founders() + commits.figuresMinted() + commits.figuresBorn();

		StringBuilder out = new StringBuilder("affiliation census\n");
		out.append("  seed              0x").append(Long.toHexString(WORLD_SEED)).append('\n');
		out.append("  dials             ").append(SHAPE).append(", ").append(FOUNDED_THROUGH)
				.append(" years\n");
		out.append("  wall clock        ").append(millis).append(" ms\n");
		out.append("  civilized regions ").append(census.civilizedRegions()).append('\n');
		out.append("  with an owner     ").append(census.ownedRegions())
				.append("  ownerless: ")
				.append(census.civilizedRegions() - census.ownedRegions())
				.append(" (").append(census.contestedRegions()).append(" contested, ")
				.append(census.civilizedRegions() - census.ownedRegions()
						- census.contestedRegions())
				.append(" unclaimed) — ").append(census.civilizations())
				.append(" civilizations seated\n");
		out.append("  figures minted    ").append(commits.figuresMinted())
				.append(" (the profession door) + ").append(commits.beastsMinted())
				.append(" beasts out of the wilds\n");
		out.append("  figures born      ").append(commits.figuresBorn()).append('\n');
		out.append("  figures recruited ").append(recruited)
				.append(recruited == commits.figuresMinted()
						? " (agrees with the mint)"
						: " generated, of which the commit minted " + commits.figuresMinted())
				.append("; born by the pass: ").append(born).append('\n');
		out.append("  carrying a primaryEntity, by how the figure arrived\n");
		out.append("    founding resident ").append(census.foundersAffiliated()).append(" of ")
				.append(census.founders()).append(" (").append(percent(census.foundersAffiliated(),
						census.founders())).append(") — the civilizations' own rosters, §59.7\n");
		out.append("    recruited         ").append(commits.residentsSeeded()).append(" of ")
				.append(commits.figuresMinted()).append(" (")
				.append(percent(commits.residentsSeeded(), commits.figuresMinted()))
				.append(") — drawn out of a settlement's headcount, §S3.4\n");
		out.append("    born              ").append(commits.childrenSeeded()).append(" of ")
				.append(commits.figuresBorn()).append(" (")
				.append(percent(commits.childrenSeeded(), commits.figuresBorn()))
				.append(") — §7.1, inheriting the mother's answer, V5.1a\n");
		out.append("    all told          ").append(seeded).append(" of ").append(civilizedFigures)
				.append(" civilized figures (").append(percent(seeded, civilizedFigures))
				.append(")\n");
		// A founder holds two memberships and everybody else holds one: §59.7 enrols its rosters in
		// the civilization *and* in the government of the site they were founded at, while the
		// region tier's two doors write the one tie they read off the draft. So the number of MEMBER
		// links a run of this world must produce is that sum, and it is spelled out rather than
		// compared against the record count — which would report every founding as a disagreement.
		int expected = 2 * census.foundersAffiliated() + commits.residentsSeeded()
				+ commits.childrenSeeded();

		out.append("  entity links      ").append(links).append(", of which MEMBER: ").append(members)
				.append(members == expected
						? " (agrees: two per founder, one per resident and one per child)"
						: " (DISAGREES with the " + expected + " the records ask for: two per "
								+ "founder, one per resident and one per child)")
				.append('\n');

		LOGGER.info("\n{}", out);

		String path = System.getenv("DWARFCRAFT_AFFILIATION_CENSUS_OUT");

		if (path != null) {
			Files.writeString(Path.of(path), out.toString());
			LOGGER.info("affiliation census written to {}", Path.of(path).toAbsolutePath());
		}
	}

	private static String percent(long count, long total) {
		return total == 0 ? "n/a" : String.format("%.1f%%", 100.0 * count / total);
	}
}
