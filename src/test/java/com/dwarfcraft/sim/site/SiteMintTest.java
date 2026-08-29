package com.dwarfcraft.sim.site;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.lexicon.Lexicon;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;
import com.dwarfcraft.sim.name.NameGrammar;
import com.dwarfcraft.sim.name.NameTypes;
import com.dwarfcraft.sim.name.ShippedNameTypes;
import com.dwarfcraft.sim.race.CivTemplate;
import com.dwarfcraft.sim.race.CivTemplates;
import com.dwarfcraft.sim.race.Race;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.race.ShippedCivTemplates;
import com.dwarfcraft.sim.race.ShippedRaces;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.region.TilePos;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

/**
 * F2.1: <b>one constructor produces a fully-formed site</b> (§59.4).
 *
 * <p>The split under test is that a site's identity comes from its founder and its elaboration from
 * its tile. Both halves are asserted against each other rather than separately, because either
 * alone passes on the wrong code: a type that tracked the tile would still be a type, and a farming
 * ladder that tracked the template would still be a ladder.
 */
class SiteMintTest {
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

	/**
	 * The identity half. Two peoples founding on one tile disagree about what they built, so the
	 * type is not a property of the ground.
	 */
	@Test
	void theTypeComesFromTheFounderAndNotFromTheTile() {
		assertEquals(SiteTypes.MOUNTAIN_HALL, dwarvenHall(MOUNTAIN).type());
		assertEquals(SiteTypes.MOUNTAIN_HALL, dwarvenHall(FLAT).type(),
				"a dwarven hall founded off a mountain stopped being a hall");
		assertEquals(SiteTypes.FOREST_RETREAT, elvenRetreat(MOUNTAIN).type(),
				"the elves founded a hall because the tile was mountainous");
	}

	/** The name is composed in the founder's tongue, at the site row, and is a bare compound. */
	@Test
	void theNameIsTheFoundersAndTheSiteRows() {
		Race elves = people("elf");

		assertEquals(elves.language(), elvenRetreat(FLAT).name().language());
		assertEquals(NameTypes.SITE, elvenRetreat(FLAT).name().nameType());
		assertNotEquals(dwarvenHall(FLAT).name().language(), elvenRetreat(FLAT).name().language(),
				"two peoples named their settlements in one tongue");
	}

	/**
	 * The elaboration half, and the pair that the founding door's gate reads. A hall dug into a
	 * mountain reaches below the surface and farms underground; the same founder off a mountain
	 * farms the surface and reaches nothing. Both arms are asserted because {@code (0,0)} and
	 * {@code (1,1)} are equally plausible-looking and mean opposite things.
	 */
	@Test
	void theGroundDecidesDepthAndFarmingAndOnlyForAHall() {
		Site dugIn = dwarvenHall(MOUNTAIN);

		assertEquals(new Site.Depth(1, 1), dugIn.depth());
		assertEquals(new Site.Farming(50, 0, 50, 0), dugIn.farming());

		Site above = dwarvenHall(FLAT);

		assertEquals(Site.Depth.SURFACE, above.depth());
		assertEquals(new Site.Farming(70, 10, 0, 0), above.farming());

		// The arm is inside one type. A retreat on a mountain is not a hall and does not get a hall's
		// ground, which is the branch a reader tidying this into "if mountainous" would erase.
		assertEquals(Site.Depth.SURFACE, elvenRetreat(MOUNTAIN).depth());
		assertEquals(Site.Farming.NONE, elvenRetreat(MOUNTAIN).farming(),
				"an elven retreat picked up the mountain arm's farming");
	}

	/**
	 * A site with no maker is founded, not refused. Seven of DF's creators leave the field unset,
	 * and this is the door the ones that do come through.
	 */
	@Test
	void aSiteMayHaveNoMaker() {
		assertEquals(Optional.empty(), dwarvenHall(FLAT).maker());

		CivId builder = CivId.of(SEED, 0);

		assertEquals(Optional.of(builder),
				allocate(template("mountain"), people("dwarf"), Optional.of(builder), FLAT).maker());
	}

	/**
	 * The cave arm refuses rather than minting. It is the kobold adoption path, and the failure this
	 * exists for is a pack reaching a dispatch that decides a site's size and hidden flag and is not
	 * built.
	 */
	@Test
	void theHeldCaveTypeIsRefusedRatherThanMinted() {
		CivTemplate mountain = template("mountain");

		// It has to tolerate what it founds or the record refuses it first, and the refusal under
		// test is the allocator's.
		SiteShaping shaping = SiteShaping.of(mountain.siteShaping().support(),
				List.copyOf(mountain.siteShaping().foundBiomes()),
				List.copyOf(mountain.siteShaping().settleBiomes()),
				List.copyOf(mountain.siteShaping().likedSites()), List.of(SiteTypes.CAVE),
				mountain.siteShaping().farming());

		CivTemplate kobolds = new CivTemplate(id("kobold"), SiteTypes.CAVE, shaping,
				mountain.ethics(), mountain.values(), mountain.positions(), mountain.races());

		IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
				() -> allocate(kobolds, people("dwarf"), Optional.empty(), FLAT));

		assertTrue(refused.getMessage().contains("held"), refused.getMessage());
	}

	/** No shipped template reaches the refusal above, which is what makes it a guard and not a wall. */
	@Test
	void noShippedTemplateFoundsACave() {
		for (Identifier declared : TEMPLATES.ids()) {
			assertNotEquals(SiteTypes.CAVE, TEMPLATES.get(declared).orElseThrow().defaultSiteType(),
					() -> declared + " declares the held cave type");
		}
	}

	/** One draw, and it is the name's: the same founder on either tile takes the same numbers. */
	@Test
	void theTileArmIsABranchAndNotARoll() {
		assertEquals(dwarvenHall(MOUNTAIN).name(), dwarvenHall(FLAT).name(),
				"the ground moved the stream, so a site's name depends on the tile it stands on");
	}

	/** It is written down as it stands. */
	@Test
	void aSiteSurvivesASave() {
		Site founded = allocate(template("mountain"), people("dwarf"),
				Optional.of(CivId.of(SEED, 2)), MOUNTAIN);

		assertEquals(founded, roundTrip(founded));

		// The absent maker is the case a codec is most likely to lose, because absence and a default
		// look the same in NBT until something reads the field back.
		Site unmade = dwarvenHall(FLAT);

		assertEquals(unmade, roundTrip(unmade));
		assertEquals(Optional.empty(), roundTrip(unmade).maker());
	}

	/** A depth that ends above where it starts, and a ladder in the wrong units, are both refused. */
	@Test
	void aMalformedSiteCannotBeBuilt() {
		assertThrows(IllegalArgumentException.class, () -> new Site.Depth(1, 0));
		assertThrows(IllegalArgumentException.class, () -> new Site.Depth(-1, 0));
		assertThrows(IllegalArgumentException.class, () -> new Site.Farming(0, 0, 0, 101));
		assertThrows(NullPointerException.class, () -> new FoundingTile(null, false));
	}

	private static Site roundTrip(Site site) {
		Tag written = Site.CODEC.encodeStart(NbtOps.INSTANCE, site).getOrThrow();

		return Site.CODEC.parse(NbtOps.INSTANCE, written).getOrThrow();
	}

	private static Site dwarvenHall(FoundingTile tile) {
		return allocate(template("mountain"), people("dwarf"), Optional.empty(), tile);
	}

	private static Site elvenRetreat(FoundingTile tile) {
		return allocate(template("forest"), people("elf"), Optional.empty(), tile);
	}

	private static Site allocate(CivTemplate template, Race people, Optional<CivId> maker,
			FoundingTile tile) {
		return SiteAllocator.allocate(SiteId.of(WHERE.id(SEED), 0), template, people, maker, tile, 1,
				LEXICON, GRAMMAR, RandomSource.create(SEED));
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
