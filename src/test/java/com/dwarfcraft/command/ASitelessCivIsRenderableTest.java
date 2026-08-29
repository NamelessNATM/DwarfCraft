package com.dwarfcraft.command;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.figure.Liveness;
import com.dwarfcraft.sim.figure.TombstoneLedgerData;
import com.dwarfcraft.sim.harness.ForbiddenRegionStorage;
import com.dwarfcraft.sim.history.Civilization;
import com.dwarfcraft.sim.history.Dissolution;
import com.dwarfcraft.sim.history.FoundingOutcome;
import com.dwarfcraft.sim.history.WorldHistory;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;
import com.dwarfcraft.sim.language.ShippedLanguages;
import com.dwarfcraft.sim.name.EnglishRenderer;
import com.dwarfcraft.sim.name.Grammar;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.name.NativeRenderer;
import com.dwarfcraft.sim.population.CivPopulations;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.site.Site;
import com.dwarfcraft.sim.site.SiteData;
import com.dwarfcraft.sim.site.SiteLinkFlag;
import com.dwarfcraft.sim.site.SiteLinkType;
import com.dwarfcraft.sim.site.SiteLinks;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

/**
 * F4.3 — <b>absence is a state, and every reader of a civilization has to render one</b> (§S3.6.2,
 * D14, §59.13).
 *
 * <p>The world this exercises is the one nothing founds on purpose: a civilization whose every link
 * has been archived, standing on a settlement nobody wrote a builder for. It is reachable — a seat
 * sacked, a holding lost, a site the world did not raise — and none of the three absences is an
 * error. What would be an error is a report that printed a blank for any of them, because a blank is
 * what a reader that failed to look also prints, and a player cannot tell the two apart.
 *
 * <p><b>Three readers, asserted together because the guard is about the state rather than about any
 * one of them:</b> the roster query, the report, and the dissolution predicate. Each survives the
 * civilization, and the report says which absence it found.
 */
class ASitelessCivIsRenderableTest {
	private static final long SEED = 0x0DEA_D51E_1E55_C1F0L;

	private static final CivId CIV = CivId.of(SEED, 0);
	private static final CivId STRANGER = CivId.of(SEED, 1);

	private static final SiteId HOLD = SiteId.ofWorld(SEED, 0);

	private static final Identifier DWARVISH = id("dwarvish");

	private static final Name CIV_NAME = new Name(DWARVISH, id("civ"), List.of(
			part("iron", "front_compound"),
			part("oath", "rear_compound")));

	private static final Name SITE_NAME = new Name(DWARVISH, id("site"), List.of(
			part("gem", "front_compound"),
			part("anvil", "rear_compound")));

	private static final CivsCommand.Naming NAMING = naming();

	/**
	 * <b>The done criterion.</b> Every link archived, and all three readers answer rather than throw.
	 * Asserted as one case because the three are one claim: the civilization is still a thing the
	 * world can talk about after everything tying it to the map has lapsed.
	 */
	@Test
	void aCivWithEveryLinkArchivedSurvivesAllThreeReaders() {
		SiteData sites = worldWithASackedSeat();
		WorldHistory history = history();

		assertEquals(List.of(), history.rosterOf(CIV), "a roster query must answer, not refuse");
		assertTrue(Dissolution.dissolves(CIV, history, Liveness.unknown(), CivPopulations.none()),
				"a civilization naming nobody and owning no pool is over (§S3.6.1)");
		assertDoesNotThrow(() -> report(history, sites), "the report died on an archived link");
	}

	/** A seat that lapsed does not read as a seat that never was — the archive word said out loud. */
	@Test
	void aSackedSeatReadsDifferentlyFromASeatNeverHeld() {
		String sacked = line(report(history(), worldWithASackedSeat()), "seat:");
		String never = line(report(history(), worldWithNoLinksAtAll()), "seat:");

		assertTrue(sacked.startsWith("none now"), sacked);
		assertTrue(sacked.contains("lapsed"), sacked);
		assertTrue(never.contains("never"), never);
		assertFalse(never.contains("lapsed"), "a civilization never seated has lost nothing");
	}

	/** Sitelessness is two states, and a civilization tied to nothing says which one it is. */
	@Test
	void aCivTiedToNothingSaysSoRatherThanPrintingAnEmptyList() {
		String tied = line(report(history(), worldWithNoLinksAtAll()), "sites:");
		String lapsed = line(report(history(), worldWithASackedSeat()), "sites:");

		assertTrue(tied.startsWith("none"), tied);
		assertEquals("1 tied, 0 still meaning anything", lapsed);
	}

	/** A lapsed tie prints what it used to mean, which is the only reader of the archive word. */
	@Test
	void aLapsedTiePrintsWhatItOnceMeant() {
		String tie = tie(report(history(), worldWithASackedSeat()));

		assertTrue(tie.contains("nothing now, once "), tie);
		assertTrue(tie.contains(SiteLinkFlag.CAPITAL.getSerializedName()), tie);
		assertTrue(tie.contains(SiteLinkFlag.LAND_FOR_HOLDING.getSerializedName()), tie);
	}

	/** A settlement whose builder was never written down renders, and says that is what happened. */
	@Test
	void aMakerlessSiteRendersAsAState() {
		String tie = tie(report(history(), worldWithASackedSeat(Optional.empty())));

		assertTrue(tie.contains("no builder recorded"), tie);
		assertTrue(tie.contains("ordinary state"), tie);
	}

	/** A maker the history has no record of is named rather than dropped, like any other id (§S2.3). */
	@Test
	void aMakerNothingIsRecordedUnderIsStillNamed() {
		String tie = tie(report(history(), worldWithASackedSeat(Optional.of(STRANGER))));

		assertTrue(tie.contains(STRANGER.display()), tie);
		assertTrue(tie.contains("nothing recorded under this id"), tie);
	}

	private static List<String> report(WorldHistory history, SiteData sites) {
		return CivsCommand.report(history, ledger(), sites, Optional.<FoundingOutcome>empty(),
				NAMING, 40, 40);
	}

	private static WorldHistory history() {
		return WorldHistory.EMPTY.with(
				Civilization.founded(CIV, id("mountain"), id("dwarf"), CIV_NAME, 1));
	}

	/** The founding's own two flags on the civilization's link, then all of them cleared. */
	private static SiteData worldWithASackedSeat() {
		return worldWithASackedSeat(Optional.of(CIV));
	}

	private static SiteData worldWithASackedSeat(Optional<CivId> maker) {
		SiteData sites = world(maker);
		SiteLinks links = sites.links();

		links.tie(CIV, HOLD, SiteLinkType.ALL, SiteLinkFlag.LAND_FOR_HOLDING);
		links.seat(CIV, HOLD);
		links.clear(CIV, HOLD, SiteLinkFlag.CAPITAL, SiteLinkFlag.LAND_FOR_HOLDING);

		return sites;
	}

	private static SiteData worldWithNoLinksAtAll() {
		return world(Optional.of(CIV));
	}

	private static SiteData world(Optional<CivId> maker) {
		SiteData sites = new SiteData();
		sites.record(List.of(new Site(HOLD, id("fortress"), SITE_NAME, new RegionPos(3, -4), maker,
				1, Site.Depth.SURFACE, new Site.Farming(0, 0, 0, 0))), List.of());
		return sites;
	}

	private static FigureLedger ledger() {
		return new FigureLedger(new FigureLedgerData(), new TombstoneLedgerData(),
				ForbiddenRegionStorage.INSTANCE);
	}

	/**
	 * The renderers over the shipped tables, with {@link Grammar#EMPTY} in place of the loaded
	 * grammar: every lookup in both renderers widens rather than fails (§S10.4), and what this test
	 * is about is the lines that name nothing at all.
	 */
	private static CivsCommand.Naming naming() {
		return new CivsCommand.Naming(
				new NativeRenderer(Grammar.EMPTY, ShippedLanguages.load(), ShippedLexicon.load()),
				new EnglishRenderer(Grammar.EMPTY, ShippedLexicon.load()));
	}

	/** The one settlement line under the sites block, which is what a lapsed tie prints as. */
	private static String tie(List<String> lines) {
		return lines.get(lines.indexOf(sitesLine(lines)) + 1).trim();
	}

	private static String sitesLine(List<String> lines) {
		for (String text : lines) {
			if (text.startsWith("    sites:")) {
				return text;
			}
		}

		throw new AssertionError("no sites line in " + lines);
	}

	/** What one labelled line of the report says, which is what a player reads off it. */
	private static String line(List<String> lines, String label) {
		for (String text : lines) {
			int at = text.indexOf(label);

			if (at >= 0) {
				return text.substring(at + label.length()).trim();
			}
		}

		throw new AssertionError("no '" + label + "' line in " + lines);
	}

	private static Name.Part part(String concept, String partOfSpeech) {
		return new Name.Part(id(concept), id(partOfSpeech));
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
