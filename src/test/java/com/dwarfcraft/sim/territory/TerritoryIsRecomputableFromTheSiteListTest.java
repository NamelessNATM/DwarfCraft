package com.dwarfcraft.sim.territory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.history.CivFounder;
import com.dwarfcraft.sim.history.CivFounding;
import com.dwarfcraft.sim.history.FoundingAbort;
import com.dwarfcraft.sim.history.FoundingAttempts;
import com.dwarfcraft.sim.history.FoundingWatch;
import com.dwarfcraft.sim.history.RejectPolicy;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;
import com.dwarfcraft.sim.name.ShippedNameTypes;
import com.dwarfcraft.sim.race.CivTemplate;
import com.dwarfcraft.sim.race.CivTemplates;
import com.dwarfcraft.sim.race.Race;
import com.dwarfcraft.sim.race.ShippedCivTemplates;
import com.dwarfcraft.sim.race.ShippedRaces;
import com.dwarfcraft.sim.region.RegionNeighbourhood;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.region.TilePos;
import com.dwarfcraft.sim.region.RegionSurvey;
import com.dwarfcraft.sim.region.TestGround;
import com.dwarfcraft.sim.region.RegionTables;
import com.dwarfcraft.sim.site.FoundingTile;
import com.dwarfcraft.sim.site.Site;
import com.dwarfcraft.sim.site.SiteAllocator;
import com.dwarfcraft.sim.sizing.CivilizationCount;
import com.dwarfcraft.sim.sizing.WorldShape;
import com.dwarfcraft.sim.skeleton.CivilizedExtent;
import com.dwarfcraft.sim.skeleton.Skeleton;
import com.dwarfcraft.sim.skeleton.SkeletonGenerator;
import com.dwarfcraft.sim.ethics.ShippedRegistries;

import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * F2.7: <b>both bitmaps are recomputable from the site list</b> (§59.11 D13).
 *
 * <p>Stamping is a pure function of {@code (site positions, radius, extent)} — no history, no roll,
 * no order dependence — so what the incremental stamps built at founding is always reproducible from
 * the sites that are standing. This rebuilds both indexes from scratch and compares them against the
 * ones the founding stamped, which is the test §59.11's bill asks for by name.
 *
 * <p><b>The comparison is what catches the one way this mechanism can go wrong.</b> A claim the
 * rebuild cannot reproduce is a claim something wrote without a site behind it — a second writer, a
 * store that kept a row after its site went, or a stamp that read a stale position. None of those
 * announce themselves from inside the store, and all of them show up here as a mismatch.
 *
 * <p>It also fixes the shape of the two stamps against each other. If territory were stamped as a
 * disc as well, every assertion below would still pass and the second index would be a copy of the
 * first — so {@link #theTwoIndexesAreNotTheSameBitmap()} asserts the difference the pair exists for.
 */
class TerritoryIsRecomputableFromTheSiteListTest {
	private static final long SEED = 0x3C1F_0007L;

	private static final RegionTables TABLES = RegionTables.of(
			ShippedLexicon.load(), ShippedNameTypes.load(), ShippedRaces.load());

	private static final CivTemplates TEMPLATES = ShippedCivTemplates.load();

	/** The pre-history dial. Irrelevant here — no year is run — and pinned so the run is stated. */
	private static final int FOUNDED_THROUGH = 300;

	/**
	 * The whole property, over a real founded world: stamp incrementally the way {@code
	 * CivFounding.commit} does, then rebuild from the site list, and get the same record.
	 */
	@Test
	void aRebuildFromTheSiteListEqualsWhatTheFoundingStamped() {
		World world = found();

		assertFalse(world.stamped().isEmpty(), "nothing was founded, so this proves nothing");
		assertEquals(world.stamped(), TerritoryStamp.rebuild(world.sites(), world.extent()),
				"the claims a founding stamped are not the claims its sites imply");
	}

	/**
	 * The rebuild is over {@link Site} records rather than over remembered positions — the site list
	 * as it will exist once the founding door mints one (D1), read the way the claim reads it.
	 *
	 * <p><b>Who holds a site is the caller's answer.</b> The positions are keyed by the civilization
	 * that holds each site, never by {@link Site#maker}: a maker is provenance and stays true of a
	 * site its builders lost centuries ago (D12). Here the two coincide because nothing has changed
	 * hands yet, and the key is still taken from the holder so the rebuild does not quietly acquire a
	 * dependency on provenance.
	 */
	@Test
	void theRebuildRunsOffSiteRecordsAndNotOffTheSeatsTheyWereFoundedAt() {
		World world = found();
		Map<CivId, List<RegionPos>> positions = new LinkedHashMap<>();

		for (CivFounder.Founding founding : world.founded()) {
			Site site = allocate(founding);

			assertEquals(founding.site().position(), site.position(),
					"the allocator moved the site");
			positions.computeIfAbsent(founding.civilization().id(), civ -> new ArrayList<>())
					.add(site.position());
		}

		assertEquals(world.stamped(), TerritoryStamp.rebuild(positions, world.extent()));
	}

	/**
	 * A second stamp of the same sites changes nothing, and the rebuild is order-independent: the two
	 * together are what make an interrupted founding safe to re-commit (§S3.4).
	 */
	@Test
	void rebuildingTwiceInEitherOrderGivesTheSameRecord() {
		World world = found();
		Map<CivId, List<RegionPos>> reversed = new LinkedHashMap<>();
		List<Map.Entry<CivId, List<RegionPos>>> rows = new ArrayList<>(world.sites().entrySet());

		for (int i = rows.size() - 1; i >= 0; i--) {
			List<RegionPos> sites = new ArrayList<>(rows.get(i).getValue());
			Collections.reverse(sites);
			reversed.put(rows.get(i).getKey(), sites);
		}

		Territory rebuilt = TerritoryStamp.rebuild(world.sites(), world.extent());
		Territory again = TerritoryStamp.rebuild(reversed, world.extent());

		assertEquals(rebuilt.holdings().size(), again.holdings().size());

		for (Territory.Holding holding : rebuilt.holdings()) {
			Territory.Holding other = again.of(holding.civ()).orElseThrow();

			assertEquals(holding.territory(), other.territory());
			assertEquals(holding.influence(), other.influence());
		}
	}

	/**
	 * The two indexes hold different content, which is the condition §S3.4.3 named for the influence
	 * index being a store at all rather than a byte-identical copy of the ownership one.
	 */
	@Test
	void theTwoIndexesAreNotTheSameBitmap() {
		World world = found();

		assertNotEquals(world.stamped().claimedRegions(), world.stamped().influencedRegions(),
				"ground held and ground reached came out the same, so one of the two stamps is "
						+ "writing the other's shape");
		assertTrue(world.stamped().claimedRegions() < world.stamped().influencedRegions(),
				"a world reaches at least as far as it stands");

		for (Territory.Holding holding : world.stamped().holdings()) {
			assertTrue(holding.influence().containsAll(holding.territory()),
					holding.civ().display() + " holds ground it does not reach");
		}
	}

	/**
	 * The lazy half (D13): a region computes what is true of it from the sites within
	 * {@link RegionNeighbourhood#LOAD_DISTANCE_REGIONS}, and gets the same answer as a rebuild that
	 * read every site in the world.
	 *
	 * <p>This is what the load distance being the influence radius <em>buys</em>. A neighbourhood one
	 * region shorter would answer differently for some region of some world, and a region generated
	 * on demand would go out with a claim missing from it and nothing to report.
	 */
	@Test
	void aRegionCanComputeItsOwnClaimsFromItsNeighbourhoodAlone() {
		World world = found();
		Territory whole = TerritoryStamp.rebuild(world.sites(), world.extent());
		int reached = 0;

		for (RegionPos region : world.extent().ordered()) {
			Territory local = TerritoryStamp.rebuildAround(region, world.sites(), world.extent());

			assertEquals(whole.claimants(region), local.claimants(region),
					region + " is held by different civilizations depending on how far the rebuild "
							+ "looked");
			assertEquals(whole.influencers(region), local.influencers(region),
					region + " is reached by different civilizations depending on how far the "
							+ "rebuild looked");

			reached += whole.influencers(region).isEmpty() ? 0 : 1;
		}

		assertTrue(reached > 0, "nobody reached anywhere, so the per-region rebuild proved nothing");
	}

	/** One founded world: what its founding stamped, and where its civilizations' sites stand. */
	private record World(Territory stamped, Map<CivId, List<RegionPos>> sites,
			List<CivFounder.Founding> founded, CivilizedExtent extent) {
	}

	/**
	 * The shipped default, founded through {@link CivFounding#place} — the seam with no server in
	 * reach — and stamped into a {@link Territory} exactly the way {@code CivFounding.commit} does.
	 *
	 * <p><b>The site list is now the sites.</b> It was the seats, standing in for the settlements the
	 * year-1 pass did not yet found; F1.2 landed that door, so the positions are read off the
	 * {@link com.dwarfcraft.sim.site.Site} records the founding secured. The substitution
	 * {@link TerritoryStamp} argued for is spent, and what this test fixes is unchanged: the record is
	 * a function of those positions, whatever produced them.
	 */
	private static World found() {
		Skeleton skeleton = SkeletonGenerator.generate(SEED, WorldShape.DEFAULT.over(FOUNDED_THROUGH));
		CivilizedExtent extent = skeleton.extent();

		FoundingAttempts.Founded<CivFounding.Roster> world = FoundingAttempts.found(SEED, RejectPolicy.DEFAULT,
				FoundingAbort.never(), FoundingWatch.none(),
				(stream, attempt) -> CivFounding.place(SEED, 0, CivilizationCount.CAP, TABLES,
						TEMPLATES, ShippedRegistries.values(), extent, RegionSurvey.UNSURVEYED, TestGround.EVERYWHERE, stream),
				FoundingAttempts.Years.none());

		CivFounding.Roster roster = world.world();
		Territory stamped = Territory.EMPTY;
		Map<CivId, List<RegionPos>> sites = new LinkedHashMap<>();

		for (CivFounder.Founding founding : roster.founded()) {
			CivId civ = founding.civilization().id();

			stamped = stamped.with(civ, founding.claim());
			sites.computeIfAbsent(civ, id -> new ArrayList<>()).add(founding.site().position());
		}

		return new World(stamped, sites, roster.founded(), extent);
	}

	/**
	 * The site this civilization founded at its seat: its own template, its own people, and the seat
	 * for a position — which is the founding door's call once D1 lands.
	 */
	private static Site allocate(CivFounder.Founding founding) {
		CivId civ = founding.civilization().id();
		CivTemplate template = TEMPLATES.get(founding.civilization().template()).orElseThrow();
		Race people = TABLES.races().get(founding.civilization().race()).orElseThrow();
		RegionPos where = founding.site().position();

		return SiteAllocator.allocate(SiteId.of(where.id(SEED), 0), template, people,
				Optional.of(civ), new FoundingTile(TilePos.in(where, 0, 0), false),
				CivFounding.FOUNDING_YEAR,
				TABLES.requireLexicon(), TABLES.requireGrammar(), RandomSource.create(SEED));
	}
}
