package com.dwarfcraft.sim.site;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.ethics.ShippedRegistries;
import com.dwarfcraft.sim.history.CivFounder;
import com.dwarfcraft.sim.history.CivFounding;
import com.dwarfcraft.sim.id.EntityId;
import com.dwarfcraft.sim.id.GovernmentId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;
import com.dwarfcraft.sim.name.ShippedNameTypes;
import com.dwarfcraft.sim.race.CivTemplates;
import com.dwarfcraft.sim.race.ShippedCivTemplates;
import com.dwarfcraft.sim.race.ShippedRaces;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.region.RegionSurvey;
import com.dwarfcraft.sim.region.TestGround;
import com.dwarfcraft.sim.region.RegionTables;
import com.dwarfcraft.sim.sizing.CivilizationCount;
import com.dwarfcraft.sim.skeleton.CivilizedExtent;

import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * F1.2's other half: <b>a settlement founded in year 1 is on disk, and so is the answer to who holds
 * it</b> — written by the shipped founding, read by the shipped reader.
 *
 * <h2>The owner is persisted as links and derived on the way out</h2>
 *
 * <p>There is no owner column and there must not be one: who holds a site is
 * {@link SiteLinks#holders} evaluated over the link list every time it is asked (D12). What this
 * asserts is therefore not a field surviving a save but a <em>question</em> surviving one — the
 * reopened world answers the same holder, because the links it derives that from came back.
 *
 * <p>DF is the argument for caring: it declared a scalar {@code cur_owner_id}, wired it to nothing,
 * and serializes it in every save. A save file is precisely where such a field looks harmless.
 */
class AFoundedSiteIsSavedWithItsOwnerTest {
	private static final long SEED = 0x51_7E_5AL;

	private static final RegionTables TABLES = RegionTables.of(
			ShippedLexicon.load(), ShippedNameTypes.load(), ShippedRaces.load());

	private static final CivTemplates TEMPLATES = ShippedCivTemplates.load();

	/** Every settlement the founding secured comes back, whole, with its links on both sides. */
	@Test
	void aFoundedWorldsSettlementsComeBack() {
		CivFounding.Roster roster = found();
		SiteData written = commit(roster);

		assertEquals(CivilizationCount.CAP, written.size(), "the founding this test saves founded nothing");

		SiteData loaded = roundTrip(written);

		assertEquals(written.sites(), loaded.sites(), "the settlements did not survive the reader");
		assertEquals(written.links().all(), loaded.links().all(),
				"the ties did not survive the reader");

		for (Site site : written.sites()) {
			assertEquals(site, loaded.site(site.id()).orElseThrow(
					() -> new AssertionError(site.id().display() + " was not read back")));
			assertEquals(2, loaded.links().at(site.id()).size(),
					"a reopened site is missing a link, so one index was rebuilt and the other was not");
		}
	}

	/** And the question the links exist to answer is the same question on the far side of a reload. */
	@Test
	void theOwnerIsStillDerivableAfterAReload() {
		CivFounding.Roster roster = found();
		SiteData loaded = roundTrip(commit(roster));

		Set<EntityId> owners = new HashSet<>();

		for (CivFounder.Founding founding : roster.founded()) {
			SiteId site = founding.site().id();
			GovernmentId government = founding.government().id();

			assertEquals(List.of((EntityId) government), loaded.holders(site),
					"a reopened world does not know who holds " + site.display());
			assertTrue(owners.add(government), "two settlements came back under one government");

			// And the maker is still the maker: provenance is the one entity-facing scalar a site
			// carries, and it is a different question from the one above (§59.10).
			assertEquals(founding.civilization().id(),
					loaded.site(site).orElseThrow().maker().orElseThrow());
		}
	}

	/**
	 * A world that founded nothing reads as a world with no settlements rather than as a missing
	 * store — the same implicit-empty reading {@code TerritoryStorage} takes, and the correct one for
	 * every save written before this store existed.
	 */
	@Test
	void aWorldWithNoSettlementsReadsAsAnEmptyBook() {
		SiteData loaded = roundTrip(new SiteData());

		assertEquals(0, loaded.size());
		assertTrue(loaded.links().all().isEmpty());
		assertTrue(loaded.holders(SiteId.ofWorld(SEED, 0)).isEmpty(),
				"an empty book claims to know who holds a site nobody founded");
	}

	/**
	 * Committing one founding twice leaves one world, which is what the restartable founding path
	 * relies on: every id is derived and every link is keyed by its pair, so the second write lands
	 * over the top of the first rather than beside it.
	 */
	@Test
	void committingTheSameFoundingTwiceIsTheSameWorld() {
		CivFounding.Roster roster = found();
		SiteData once = commit(roster);
		int sites = once.size();
		int links = once.links().all().size();

		once.record(roster.sites(), roster.links().all());

		assertEquals(sites, once.size(), "a restarted founding founded every settlement again");
		assertEquals(links, once.links().all().size(), "a restarted founding doubled the ties");
	}

	/**
	 * And no owner column anywhere in the bytes. Asserted as a round-trip rather than as a field
	 * scan — {@code AFreshSiteHasNoAffiliationTest} does the field scan — because what would make a
	 * stored owner harmful is a reader preferring it, and the reader here has nothing to prefer.
	 */
	@Test
	void theSaveCarriesNoOwnerToPrefer() {
		String encoded = SiteData.CODEC
				.encodeStart(NbtOps.INSTANCE, commit(found())).getOrThrow().toString();

		for (String forbidden : List.of("owner", "holder", "curOwner", "cur_owner")) {
			assertFalse(encoded.contains(forbidden),
					"the settlement save carries a " + forbidden + " key; who holds a site is derived "
							+ "from its links on every ask, and DF's own dead current-owner field is "
							+ "serialized in every one of its saves (D12)");
		}
	}

	// ---- fixtures ----

	/** One founding of the shipped default, through the seam with no server in reach. */
	private static CivFounding.Roster found() {
		try (RandomScope attempts = RandomScope.root(SEED, "founding");
				RandomScope stream = attempts.push("attempt:0")) {
			return CivFounding.place(SEED, 0, CivilizationCount.CAP, TABLES, TEMPLATES,
					ShippedRegistries.values(), extent(4), RegionSurvey.UNSURVEYED, TestGround.EVERYWHERE, stream).placement();
		}
	}

	/** What {@code CivFounding.commit} writes into the store, without the server it needs to reach one. */
	private static SiteData commit(CivFounding.Roster roster) {
		SiteData sites = new SiteData();
		sites.record(roster.sites(), roster.links().all());
		return sites;
	}

	private static SiteData roundTrip(SiteData data) {
		Tag encoded = SiteData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
		return SiteData.CODEC.parse(NbtOps.INSTANCE, encoded).getOrThrow();
	}

	/** A square civilized world of the given radius in regions, every region inside it civilized. */
	private static CivilizedExtent extent(int radius) {
		Set<RegionPos> regions = new HashSet<>();

		for (int x = -radius; x <= radius; x++) {
			for (int z = -radius; z <= radius; z++) {
				regions.add(new RegionPos(x, z));
			}
		}

		return new CivilizedExtent(radius, regions);
	}
}
