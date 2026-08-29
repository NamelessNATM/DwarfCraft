package com.dwarfcraft.sim.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.ethics.ShippedRegistries;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;
import com.dwarfcraft.sim.name.ShippedNameTypes;
import com.dwarfcraft.sim.race.CivTemplates;
import com.dwarfcraft.sim.race.ShippedCivTemplates;
import com.dwarfcraft.sim.race.ShippedRaces;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.region.RegionAlignment;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.region.RegionSurvey;
import com.dwarfcraft.sim.region.RegionTables;
import com.dwarfcraft.sim.region.TerrainClass;
import com.dwarfcraft.sim.region.TestGround;
import com.dwarfcraft.sim.region.TileProbe;
import com.dwarfcraft.sim.region.TilePos;
import com.dwarfcraft.sim.region.TileTerrain;
import com.dwarfcraft.sim.sizing.CivilizationCount;
import com.dwarfcraft.sim.skeleton.CivilizedExtent;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

/**
 * F4.2, D11: a world that ends up with fewer civilizations than it was asked for says so, says why,
 * and is still a world.
 *
 * <p><b>The shortfall this drives is F1.4's, and it is the only one a played world can reach.</b> A
 * template declares the biomes its people will found in; a world whose civilized extent holds none
 * of them refuses every people it is offered, burns each one's fifty seat attempts, and proceeds
 * short. There is no other world to go and get — the terrain is Minecraft's and the seed is the
 * player's (D19) — so the founding does not fail, and the only thing standing between that world and
 * DF's defect is that the reason is written down.
 *
 * <p><b>Two halves, and the second is the one that used to be wrong.</b> The loop names the cause,
 * and the reject policy leaves it alone: attributing this to the loaded packs would put the shipped
 * Reject default in front of a legal world and refuse it out loud, on behalf of a toggle that could
 * not have fixed it.
 *
 * <p>Drives {@link CivFounding#place}, the serverless seam, for the reason {@code CivFoundingTest}
 * does — the record is what is being asserted, and the commit that writes it to a save needs a
 * server no unit test here stands up.
 */
class AWorldShortOfCivilizationsSaysWhyTest {
	private static final long SEED = 0x3C1F_0004L;

	private static final RegionTables TABLES = RegionTables.of(
			ShippedLexicon.load(), ShippedNameTypes.load(), ShippedRaces.load());

	private static final CivTemplates TEMPLATES = ShippedCivTemplates.load();

	/**
	 * Nothing but plains: dry, buildable, unsavage ground that no shipped template names as founding
	 * country. Every people is offered every region and settles in none of them.
	 */
	private static final TileProbe NOBODYS_COUNTRY = new TileProbe() {
		@Override
		public TileTerrain surveyOf(TilePos tile) {
			return new TileTerrain(TestGround.PLAINS,
					new TerrainClass(true, false, false, RegionAlignment.NORMAL));
		}

		@Override
		public boolean buildable(TilePos tile) {
			return true;
		}
	};

	/** The premise, stated rather than assumed: over ground somebody wants, this dial is seated. */
	@Test
	void aWorldWithGroundSeatsItsDialAndReportsNoCause() {
		CivFounding.Roster roster = place(TestGround.EVERYWHERE);

		assertEquals(CivilizationCount.CAP, roster.size());
		assertFalse(roster.report().stalled());
		assertEquals(ShortfallCause.SEATED_IN_FULL, roster.report().cause());
		assertFalse(FoundingOutcome.of(roster.report()).fellShort());
	}

	/** And the same dial over ground nobody will found on: short, and short for a stated reason. */
	@Test
	void aWorldWithNoFoundingCountrySeatsNobodyAndSaysWhy() {
		CivFounding.Roster roster = place(NOBODYS_COUNTRY);

		assertEquals(0, roster.size(), "somebody founded on ground no shipped template names");
		assertTrue(roster.report().stalled());
		assertEquals(ShortfallCause.NOWHERE_TO_STAND, roster.report().cause());
		assertTrue(roster.report().unseated() > 0,
				"a shortfall nothing was even offered for is a different world from this one");
	}

	/** What a player is left holding: the whole sentence, and it survives the founding that made it. */
	@Test
	void theRecordIsRequestedPlacedAndTheReason() {
		FoundingOutcome outcome = FoundingOutcome.of(place(NOBODYS_COUNTRY).report());

		assertEquals(CivilizationCount.CAP, outcome.asked());
		assertEquals(0, outcome.placed());
		assertEquals(CivilizationCount.CAP, outcome.shortfall());
		assertEquals(ShortfallCause.NOWHERE_TO_STAND, outcome.cause());
		assertTrue(outcome.describe().contains(ShortfallCause.NOWHERE_TO_STAND.description()));
	}

	/**
	 * And it is not a rejection. The world is kept, the shipped Reject default never sees a reason,
	 * and {@code FoundingAttempts} therefore never reaches the refusal it throws for a reason no
	 * further attempt could stop raising — which is what a terrain shortfall used to hit, at world
	 * creation, behind a loading screen.
	 */
	@Test
	void aShortfallForWantOfGroundIsNotAReasonToDiscardTheWorld() {
		FoundingAttempts.Placed<CivFounding.Roster> placed = placement(NOBODYS_COUNTRY);

		assertEquals(Set.of(), placed.raised());
		assertFalse(RejectPolicy.DEFAULT.rejects(RejectReason.NO_ENTITY_DEFINITIONS)
				&& placed.raised().contains(RejectReason.NO_ENTITY_DEFINITIONS),
				"the default policy was handed a reason it could not have fixed");
	}

	private static CivFounding.Roster place(TileProbe ground) {
		return placement(ground).placement();
	}

	private static FoundingAttempts.Placed<CivFounding.Roster> placement(TileProbe ground) {
		try (RandomScope attempts = RandomScope.root(SEED, "founding");
				RandomScope stream = attempts.push("attempt:0")) {
			return CivFounding.place(SEED, 0, CivilizationCount.CAP, TABLES, TEMPLATES,
					ShippedRegistries.values(), extent(4), RegionSurvey.UNSURVEYED, ground, stream);
		}
	}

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
