package com.dwarfcraft.sim.artifact;

import com.dwarfcraft.sim.actor.ActorRosterData;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.birth.ConceptionQueue;
import com.dwarfcraft.sim.birth.ConceptionQueueData;
import com.dwarfcraft.sim.birth.PregnancyQueue;
import com.dwarfcraft.sim.birth.PregnancyQueueData;
import com.dwarfcraft.sim.figure.Counters;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.figure.RelationLedger;
import com.dwarfcraft.sim.figure.RelationLedgerData;
import com.dwarfcraft.sim.figure.ShippedCounters;
import com.dwarfcraft.sim.figure.TombstoneLedgerData;
import com.dwarfcraft.sim.harness.PooledRegionStorage;
import com.dwarfcraft.sim.history.Chronicle;
import com.dwarfcraft.sim.history.WorldHistory;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;
import com.dwarfcraft.sim.marriage.MarriageQueue;
import com.dwarfcraft.sim.marriage.MarriageQueueData;
import com.dwarfcraft.sim.name.ShippedNameTypes;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.race.ShippedRaces;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.region.AnnualPass;
import com.dwarfcraft.sim.region.CatchUpSpan;
import com.dwarfcraft.sim.region.GeneratedRegion;
import com.dwarfcraft.sim.region.NotabilityFilter;
import com.dwarfcraft.sim.region.RegionCommitter;
import com.dwarfcraft.sim.region.RegionOwners;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.region.RegionScratch;
import com.dwarfcraft.sim.region.RegionSites;
import com.dwarfcraft.sim.region.RegionState;
import com.dwarfcraft.sim.region.RegionTables;
import com.dwarfcraft.sim.seed.RegionSeeds;
import com.dwarfcraft.sim.sizing.WorldShape;
import com.dwarfcraft.sim.skeleton.Skeleton;
import com.dwarfcraft.sim.skeleton.SkeletonGenerator;
import com.dwarfcraft.sim.text.ShippedTextSets;
import com.dwarfcraft.sim.text.TextSets;
import com.dwarfcraft.sim.work.ContentLedger;
import com.dwarfcraft.sim.work.ContentLedgerData;
import com.dwarfcraft.sim.work.CopyLedger;
import com.dwarfcraft.sim.work.CopyLedgerData;
import com.dwarfcraft.sim.work.ShippedContentForms;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

/**
 * AR13: <b>the founding's triggers, counted apart from one another</b> (Artifacts §9.1).
 *
 * <p>Two of them mint today — a work composed, a volume copied — and a founding that reported one
 * number for both could not say what its named objects were named <em>for</em>. §1.1 is the reason
 * that matters rather than being bookkeeping: an artifact is an object something
 * happened to, so the act is the only thing that explains the record, and a total tells you a world
 * has three hundred named things and nothing about why any of them is one.
 *
 * <p><b>The count is keyed on the occasion the mint stamped</b>, never on what the object turned
 * out to be. A tally sorting records by whether they carried a work, or by which register named
 * them, would be §1.1's forbidden sweep arriving as a statistic — and it would answer wrongly here
 * in particular, since composition and copying both produce texts carrying the same work.
 *
 * <p><b>Four triggers are missing from the breakdown and that is the state of the build.</b>
 * Sanctification is held on site realisation (§9.2), combat and intrigue have no generating event
 * today, and deity generation has no pantheon to form — {@code AnnualCycle}'s religion step is a
 * declared no-op with no producer. None of the four is stubbed, so none of them appears here; the
 * last case pins that, so a placeholder producer arrives as a failing test naming itself rather
 * than as a number nobody asked where it came from.
 */
class FoundingTriggersTest {
	/** The seed {@code CopiesAreObjectsTest} founds against, so this region composes and copies. */
	private static final long WORLD_SEED = 0x5EED_0F_DEC1_5105L;

	private static final int FOUNDED_THROUGH = 300;

	private static final RegionPos POS = new RegionPos(0, 0);
	private static final RegionId REGION = POS.id(WORLD_SEED);

	/** The registry the notability cut reads (§S8.1). */
	private static final Counters DECLARED = ShippedCounters.load();

	private final PopulationPoolData pools = new PopulationPoolData();
	private final ContentLedger content = new ContentLedger(new ContentLedgerData());

	private final RegionCommitter committer = new RegionCommitter(
			new FigureLedger(new FigureLedgerData(), new TombstoneLedgerData(),
					new PooledRegionStorage(pools)),
			Chronicle.inMemory(WorldHistory.EMPTY), content,
			new CopyLedger(content, new CopyLedgerData()),
			new ArtifactLedger(new ArtifactLedgerData()),
			new RelationLedger(new RelationLedgerData()),
			new MarriageQueue(new MarriageQueueData()),
			new ConceptionQueue(new ConceptionQueueData()),
			new PregnancyQueue(new PregnancyQueueData()), new ActorRosterData(), pools,
			NotabilityFilter.declaredBy(() -> DECLARED), RegionOwners.nobody());

	/**
	 * <b>The done criterion.</b> Three centuries of a populated region, committed the way a founding
	 * commits one, and the report says how many objects each trigger made.
	 */
	@Test
	void aFoundingCountsWhatEachTriggerMinted() {
		ShippedTextSets.withShipped(sets -> {
			RegionCommitter.CommitReport report = committer.commit(found(sets));

			assertTrue(report.proxiesRecorded(WorldgenProxyMint.OCCASION) > 0,
				"this founding recorded no object from composition, so every claim below would hold "
						+ "just as well if the trigger were unwired: " + report.proxiesByOccasion());

			assertTrue(report.proxiesRecorded(CopyMint.OCCASION) > 0,
				"this founding recorded no object from copying: " + report.proxiesByOccasion());

			// Separately, which is the whole of the criterion: two triggers that happened to mint
			// the same number would be indistinguishable from one trigger minting twice.
			assertEquals(2, report.proxiesByOccasion().size(),
					"the breakdown is " + report.proxiesByOccasion());
		});
	}

	/**
	 * And the parts add up to the whole, which is what makes the breakdown an account rather than a
	 * second opinion.
	 *
	 * <p>The record's own constructor refuses a mismatch, so this asserts the thing that would still
	 * be free to drift: that the total is the number of objects and not something else that happens
	 * to agree with it in this fixture.
	 */
	@Test
	void everyObjectARegionMadeIsAccountedForByATrigger() {
		ShippedTextSets.withShipped(sets -> {
			GeneratedRegion region = found(sets);
			RegionCommitter.CommitReport report = committer.commit(region);

			assertEquals(region.proxies().size(), report.proxiesRecorded());
			assertEquals(report.proxiesRecorded(), report.proxiesByOccasion().values().stream()
					.mapToInt(Integer::intValue).sum());
		});
	}

	/**
	 * <b>Nothing else is minting.</b> §9.1's other four triggers are absent from the build rather
	 * than absent from this fixture, and *deliberately absent* and *forgotten* stay distinguishable
	 * only if something says which.
	 *
	 * <p>Asserted against the mints' own occasions rather than against a list of names copied out of
	 * the design: a producer added for combat would have to declare an occasion to mint at all, and
	 * it would land here as an unaccounted key.
	 */
	@Test
	void noTriggerMintsThatTheBuildDoesNotHave() {
		ShippedTextSets.withShipped(sets -> {
			Map<Identifier, Integer> byOccasion = committer.commit(found(sets)).proxiesByOccasion();

			assertEquals(Set.of(WorldgenProxyMint.OCCASION, CopyMint.OCCASION), byOccasion.keySet(),
				"a founding minted objects from a trigger this build is not supposed to have — or "
						+ "stopped minting from one it does. Artifacts §9.1 and §12 are the record of "
						+ "which, and both have to move with this line");
		});
	}

	/** A populated region taken through the shipped pass, the way a worker builds one. */
	private static GeneratedRegion found(TextSets sets) {
		RegionTables tables = RegionTables.of(ShippedLexicon.load(), ShippedNameTypes.load(), ShippedRaces.load(),
				ShippedContentForms.load(), sets);

		Skeleton skeleton = SkeletonGenerator.generate(WORLD_SEED,
				WorldShape.DEFAULT.over(FOUNDED_THROUGH));
		RegionScratch scratch = new RegionScratch(POS, REGION, skeleton.isCivilized(POS), tables);

		try (RandomScope region = RandomScope.root(
				RegionSeeds.derive(WORLD_SEED, POS.x(), POS.z()), POS.toString())) {
			try (RandomScope sites = region.push("sites")) {
				RegionSites.found(scratch, skeleton, sites.random());
			}

			AnnualPass.standard().run(scratch, region,
					new CatchUpSpan(RegionState.FIRST_YEAR, FOUNDED_THROUGH));
		}

		return scratch.freeze();
	}
}
