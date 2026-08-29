package com.dwarfcraft.sim.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.ethics.ShippedRegistries;
import com.dwarfcraft.sim.id.EntityId;
import com.dwarfcraft.sim.id.GovernmentId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;
import com.dwarfcraft.sim.name.NameTypes;
import com.dwarfcraft.sim.name.ShippedNameTypes;
import com.dwarfcraft.sim.race.CivTemplate;
import com.dwarfcraft.sim.race.CivTemplates;
import com.dwarfcraft.sim.race.ShippedCivTemplates;
import com.dwarfcraft.sim.race.ShippedRaces;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.region.RegionSurvey;
import com.dwarfcraft.sim.region.TestGround;
import com.dwarfcraft.sim.region.RegionTables;
import com.dwarfcraft.sim.site.EntitySiteLink;
import com.dwarfcraft.sim.site.Site;
import com.dwarfcraft.sim.site.SiteGovernment;
import com.dwarfcraft.sim.site.SiteLinkFlag;
import com.dwarfcraft.sim.site.SiteLinkType;
import com.dwarfcraft.sim.site.SiteTypes;
import com.dwarfcraft.sim.sizing.CivilizationCount;
import com.dwarfcraft.sim.skeleton.CivilizedExtent;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * F1.2, D1: <b>the year-1 placement pass mints no civilization without a site</b> — and says so about
 * the pass rather than about the type.
 *
 * <p>DF gates year-1 placement on a per-civ "site secured" flag whose false branch is the function
 * epilogue: the countdown decrement and the entity mint both sit below it, so the dial counts
 * civilizations minted <em>after</em> a site was secured. Our tree founded sites during region
 * generation, which runs after the world tier's years, so no site existed during history at all and
 * the civilization was the thing that came first. This is the reordering, asserted at its outputs.
 *
 * <h2>Scoped to the pass, deliberately</h2>
 *
 * <p>{@link Civilization} has no site field and this test asserts that it does not. A type-level "no
 * entity without a site" would read as the stronger guarantee and would block nomadic groups and
 * outcast bands permanently — they are born siteless by design — as well as a civilization that has
 * lost every site it ever held. What is unbuildable is a civilization coming out of <em>this</em>
 * transaction without one.
 */
class TheYearOnePassSecuresASiteFirstTest {
	private static final long SEED = 0x51_7E_01L;

	private static final RegionTables TABLES = RegionTables.of(
			ShippedLexicon.load(), ShippedNameTypes.load(), ShippedRaces.load());

	private static final CivTemplates TEMPLATES = ShippedCivTemplates.load();

	/** The whole of D1: every civilization the pass produced stands on a settlement it built. */
	@Test
	void everyCivilizationThisPassMintsStandsOnASiteItBuilt() {
		CivFounding.Roster roster = place(CivilizationCount.CAP, extent(4));

		assertEquals(CivilizationCount.CAP, roster.size(), "the founding this test reads seated nothing");
		assertEquals(roster.size(), roster.sites().size(),
				"a civilization came out of the year-1 pass without a site of its own");

		Set<SiteId> ids = new HashSet<>();

		for (CivFounder.Founding founding : roster.founded()) {
			Site site = founding.site();

			assertTrue(ids.add(site.id()), "two civilizations were founded on one site");
			assertEquals(Optional.of(founding.civilization().id()), site.maker(),
					"a site was founded by somebody other than the civilization it belongs to");
			assertEquals(SiteId.ofWorld(SEED, roster.founded().indexOf(founding)), site.id(),
					"a year-1 site is named out of a region's ordinal space, which that region's own "
							+ "generation pass will hand out again");
			assertEquals(NameTypes.SITE, site.name().nameType());
		}
	}

	/**
	 * And the type carries no such constraint: a civilization is a record about a people and a span,
	 * with nowhere to put a site even if a later pass wanted to.
	 */
	@Test
	void theConstraintIsOnThePassAndNotOnTheRecord() {
		List<String> components = Arrays.stream(Civilization.class.getRecordComponents())
				.map(RecordComponent::getName)
				.toList();

		for (String forbidden : List.of("site", "sites", "capital", "government")) {
			assertFalse(components.contains(forbidden), () -> "a civilization carries a " + forbidden
					+ " field, so a siteless one is now unrepresentable. Nomads and outcasts are born "
					+ "siteless by design and a civilization that loses every site persists; the site "
					+ "belongs to the year-1 constructor, not to the entity (D1)");
		}
	}

	/**
	 * §59.9's invariant at the real door, which is where {@code AYear1FoundingWritesTwoLinksTest} said
	 * it would move once one existed: <b>exactly two link objects per founding</b>, whichever arm of
	 * the land-holder gate ran.
	 *
	 * <p>Three means the capital stamp appended instead of getting the link the land-holder arm made;
	 * one means the government's link is missing. Both are silent — every read still returns something
	 * plausible — which is why the count is the assertion.
	 */
	@Test
	void aFoundingWritesExactlyTwoLinksPerSite() {
		CivFounding.Roster roster = place(CivilizationCount.CAP, extent(4));

		assertEquals(2 * roster.size(), roster.links().size(),
				"a founding of " + roster.size() + " civilizations wrote " + roster.links().size()
						+ " links rather than two apiece");

		for (CivFounder.Founding founding : roster.founded()) {
			SiteId site = founding.site().id();
			GovernmentId government = founding.government().id();
			EntityId civ = founding.civilization().id();

			assertEquals(2, roster.links().at(site).size(),
					"the site's own index disagrees about how many links it has");

			EntitySiteLink residence = roster.links().between(government, site).orElseThrow();
			EntitySiteLink held = roster.links().between(civ, site).orElseThrow();

			assertTrue(residence.carries(SiteLinkFlag.RESIDENCE), "the government does not live there");
			assertFalse(residence.carries(SiteLinkFlag.CAPITAL),
					"the seat landed on the government's link; a capital is a bit on the civ's");
			assertTrue(held.carries(SiteLinkFlag.CAPITAL), "the civilization has no seat");
			assertEquals(SiteLinkType.ALL, held.type());
		}
	}

	/**
	 * <b>A civilization does not own the settlement it built.</b> Its link carries the seat and the
	 * land-holding, and neither is a residence — the owner is the body that lives there, and
	 * ownership is that predicate over the link list rather than a field anywhere (§59.10, D12).
	 */
	@Test
	void theSitesOwnerIsItsGovernmentAndNotItsMaker() {
		CivFounding.Roster roster = place(CivilizationCount.CAP, extent(4));

		for (CivFounder.Founding founding : roster.founded()) {
			assertEquals(List.of((EntityId) founding.government().id()),
					roster.links().holders(founding.site().id()),
					"the site's holders are not its government alone");
		}
	}

	/**
	 * The depth pair is this door's stamp over the allocator's, and the land-holder arm reads it back
	 * (§59.9). A mountain hall gets {@code (0,1)} and a dark fortress {@code (0,4)}, so both hold land
	 * for their civilization; a forest retreat stays on the surface and does not, and its capital
	 * stamp is the call that creates its civ's only link.
	 *
	 * <p><b>Asserted per type rather than as "the depth is set"</b>, because the allocator's own value
	 * fails the gate its caller reads: {@code (0,0)} and {@code (1,1)} both fail it and only
	 * {@code (0,1)} passes, so a test that checked the field was populated would pass on the broken
	 * case.
	 */
	@Test
	void theDepthPairIsStampedByThisDoorAndTheLandHolderArmReadsIt() {
		CivFounding.Roster roster = place(CivilizationCount.CAP, extent(4));
		Set<Identifier> seen = new HashSet<>();

		for (CivFounder.Founding founding : roster.founded()) {
			Site site = founding.site();
			Identifier type = site.type();
			seen.add(type);

			if (SiteTypes.MOUNTAIN_HALL.equals(type)) {
				assertEquals(new Site.Depth(0, 1), site.depth());
			} else if (SiteTypes.DARK_FORTRESS.equals(type)) {
				assertEquals(new Site.Depth(0, 4), site.depth());
			} else {
				assertEquals(Site.Depth.SURFACE, site.depth(),
						type + " reaches below the surface; only a hall and a dark fortress do");
			}

			EntitySiteLink held = roster.links()
					.between(founding.civilization().id(), site.id()).orElseThrow();

			assertEquals(site.depth().holdsLand(), held.carries(SiteLinkFlag.LAND_FOR_HOLDING),
					type + "'s land-holder link disagrees with the depth pair that gates it");
		}

		assertTrue(seen.size() > 1, "every civilization in this world founded the same kind of site, "
				+ "so the per-type stamping above was asserted over one arm");
	}

	/**
	 * The government is derived from the civilization and keeps nothing of its estate — its id comes
	 * off the <em>site</em>, so a conquest minting a second government of one settlement does not
	 * collide with this one (§S3.5.1).
	 */
	@Test
	void theGovernmentIsNamedByItsSiteAndInheritsItsParentsWorldview() {
		for (CivFounder.Founding founding : place(CivilizationCount.CAP, extent(4)).founded()) {
			SiteGovernment government = founding.government();
			Civilization civ = founding.civilization();

			assertEquals(GovernmentId.of(founding.site().id(), 0), government.id());
			assertEquals(civ.template(), government.template());
			assertEquals(civ.race(), government.race());

			CivTemplate block = TEMPLATES.get(civ.template()).orElseThrow();

			assertEquals(SiteTypes.isFortress(founding.site().type()) ? List.of() : block.positions(),
					government.positions(), "a site government's roster is not its people's");
		}
	}

	// ---- fixtures ----

	private static CivFounding.Roster place(int asked, CivilizedExtent extent) {
		try (RandomScope attempts = RandomScope.root(SEED, "founding");
				RandomScope stream = attempts.push("attempt:0")) {
			return CivFounding.place(SEED, 0, asked, TABLES, TEMPLATES, ShippedRegistries.values(),
					extent, RegionSurvey.UNSURVEYED, TestGround.EVERYWHERE, stream).placement();
		}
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
