package com.dwarfcraft.sim.site;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.lexicon.Lexicon;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;
import com.dwarfcraft.sim.name.NameGrammar;
import com.dwarfcraft.sim.name.ShippedNameTypes;
import com.dwarfcraft.sim.race.CivTemplate;
import com.dwarfcraft.sim.race.CivTemplates;
import com.dwarfcraft.sim.race.Race;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.race.ShippedCivTemplates;
import com.dwarfcraft.sim.race.ShippedRaces;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.region.TilePos;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

/**
 * F1.4: <b>the ladder the tile offers is gated by flags on the founder's template</b> — DF's 18/19
 * and 51/52, the half F2.1 shipped without (§59.4).
 *
 * <p>F2.1 left it open on purpose and said why: the flags were not authored, and a gate that is
 * always true is an invented rule wearing a transcription's clothes. They are authored now, so what
 * is under test is that the gate is the <b>data's</b> — both arms, and the negative case, because a
 * gate only ever read on templates that open it is the always-true rule again.
 */
class TheFarmingLadderIsTheGroundsOfferAndTheTemplatesAnswerTest {
	private static final Lexicon LEXICON = ShippedLexicon.load();

	private static final NameGrammar GRAMMAR = ShippedNameTypes.load();

	private static final CivTemplates TEMPLATES = ShippedCivTemplates.load();

	private static final Races PEOPLES = ShippedRaces.load();

	private static final long SEED = 0x5175_E1D5_0F17_E4A3L;

	private static final RegionPos WHERE = new RegionPos(3, -7);

	/** One tile of it, stated rather than scored: the allocator takes a tile and not a region. */
	private static final TilePos TILE = TilePos.in(WHERE, 5, 9);

	private static final FoundingTile MOUNTAIN = new FoundingTile(TILE, true);

	private static final FoundingTile FLAT = new FoundingTile(TILE, false);

	/** The shipped dwarves work both, so F2.1's two arms are unchanged by the gate arriving. */
	@Test
	void aPeopleThatWorksBothGroundsGetsWhatTheGroundOffered() {
		assertEquals(new Site.Farming(50, 0, 50, 0), hall(MOUNTAIN, dwarves()).farming());
		assertEquals(new Site.Farming(70, 10, 0, 0), hall(FLAT, dwarves()).farming());
	}

	/**
	 * The indoor half closed. A people that will not farm underground still founds its hall in the
	 * mountain — the rung is zeroed and not refused — and the same people farms normally when the
	 * same hall stands on flat ground, which is what makes this the gate rather than the terrain arm
	 * under another name.
	 */
	@Test
	void aPeopleThatWillNotFarmUndergroundGetsNothingFromAMountain() {
		CivTemplate surfaceOnly = farming(new SiteShaping.FarmingGates(false, true, false, true));

		assertEquals(Site.Farming.NONE, hall(MOUNTAIN, surfaceOnly).farming(),
				"the indoor gate did not close on a hall dug into a mountain");
		assertEquals(new Site.Depth(1, 1), hall(MOUNTAIN, surfaceOnly).depth(),
				"the gate moved the depth; it decides what is worked, never what was dug");
		assertEquals(new Site.Farming(70, 10, 0, 0), hall(FLAT, surfaceOnly).farming());
	}

	/** And the outdoor half, which is the arm every year-1 founding currently takes. */
	@Test
	void aPeopleThatWillNotFarmTheSurfaceGetsNothingOffAMountain() {
		CivTemplate dugInOnly = farming(new SiteShaping.FarmingGates(true, false, true, false));

		assertEquals(new Site.Farming(50, 0, 50, 0), hall(MOUNTAIN, dugInOnly).farming());
		assertEquals(Site.Farming.NONE, hall(FLAT, dugInOnly).farming(),
				"the outdoor gate did not close on a hall standing on flat ground");
	}

	/** Nobody works anything: the goblins' declaration, applied to a ladder that had values. */
	@Test
	void aPeopleThatWorksNoGroundFarmsNothingAnywhere() {
		CivTemplate none = farming(SiteShaping.FarmingGates.NONE);

		assertEquals(Site.Farming.NONE, hall(MOUNTAIN, none).farming());
		assertEquals(Site.Farming.NONE, hall(FLAT, none).farming());
	}

	/**
	 * Two pairs for four rungs, and the split is DF's: pasture, meadow and small crops ride the crop
	 * flag and only the orchard has its own. Asserted directly on the gate, because no shipped site
	 * type writes an orchard rung yet and a test that only went through the allocator would be
	 * asserting a zero that was already zero.
	 */
	@Test
	void theOrchardRungIsGatedApartFromTheCropRungs() {
		Site.Farming full = new Site.Farming(10, 20, 30, 40);
		Site.Depth dugIn = new Site.Depth(1, 1);

		assertEquals(new Site.Farming(10, 20, 30, 0),
				new SiteShaping.FarmingGates(true, false, false, false).gate(full, dugIn));
		assertEquals(new Site.Farming(0, 0, 0, 40),
				new SiteShaping.FarmingGates(false, false, true, false).gate(full, dugIn));

		// Indoors or out is the site's depth and not the tile's ground, so that "dug in" has one
		// statement. A site on the surface reads the other pair of flags entirely.
		assertEquals(new Site.Farming(0, 0, 0, 0),
				new SiteShaping.FarmingGates(true, false, true, false).gate(full, Site.Depth.SURFACE));
	}

	/** What the shipped three actually declare, so the authored half is not silently all-true. */
	@Test
	void theShippedTemplatesDoNotAllOpenEveryGate() {
		assertTrue(gates("mountain").indoorFarming(), "the dwarves stopped farming underground");
		assertFalse(gates("mountain").outdoorOrchards());
		assertFalse(gates("forest").indoorFarming(), "the elves took up underground farming");
		assertTrue(gates("forest").outdoorOrchards());
		assertEquals(SiteShaping.FarmingGates.NONE, gates("evil"),
				"the goblins started farming; they take what other people grow");
	}

	private static SiteShaping.FarmingGates gates(String path) {
		return template(path).siteShaping().farming();
	}

	/** The dwarven template with its farming flags replaced and everything else left alone. */
	private static CivTemplate farming(SiteShaping.FarmingGates gates) {
		CivTemplate dwarves = dwarves();
		SiteShaping shaping = dwarves.siteShaping();

		return new CivTemplate(dwarves.id(), dwarves.defaultSiteType(),
				SiteShaping.of(shaping.support(), List.copyOf(shaping.foundBiomes()),
						List.copyOf(shaping.settleBiomes()), List.copyOf(shaping.likedSites()),
						List.copyOf(shaping.toleratedSites()), gates),
				dwarves.ethics(), dwarves.values(), dwarves.positions(), dwarves.races(),
				dwarves.evil());
	}

	private static Site hall(FoundingTile tile, CivTemplate founder) {
		return SiteAllocator.allocate(SiteId.of(WHERE.id(SEED), 0), founder, people("dwarf"),
				Optional.<CivId>empty(), tile, 1, LEXICON, GRAMMAR, RandomSource.create(SEED));
	}

	private static CivTemplate dwarves() {
		return template("mountain");
	}

	private static CivTemplate template(String path) {
		return TEMPLATES.get(id(path)).orElseThrow();
	}

	private static Race people(String path) {
		return PEOPLES.get(id(path)).orElseThrow();
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
