package com.dwarfcraft.sim.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;
import com.dwarfcraft.sim.name.ShippedNameTypes;
import com.dwarfcraft.sim.quota.ActorDrafts;
import com.dwarfcraft.sim.race.CivTemplate;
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
import com.dwarfcraft.sim.ethics.ShippedRegistries;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * T3.2: the ruler is seated, in an office, from day one and on no condition at all (§S3.1).
 *
 * <p>T3.1 minted the figure and deliberately left the backwards scan unwritten, because a scan whose
 * answer is discarded reads as a mechanism that is present. {@link Incumbency} is where the answer
 * goes, and everything below is about the two properties that follow from it: <b>which</b> office
 * fills, and that <b>nothing</b> can stop one filling.
 */
class RulerSeatingTest {
	private static final long SEED = 0x3C2F_0002L;

	private static final RegionTables TABLES = RegionTables.of(
			ShippedLexicon.load(), ShippedNameTypes.load(), ShippedRaces.load());

	private static final CivTemplates TEMPLATES = ShippedCivTemplates.load();

	/**
	 * §S3.1's headline, stated as the invariant the whole section exists to hold: <b>every civilization
	 * a founding produces has exactly one ruler, and that ruler is alive.</b>
	 *
	 * <p>Exactly one is checked against the reign, the office and the ledger draft together, because
	 * the three are separate writes: a founding that seated a figure but no office, or that wrote two
	 * incumbencies for one seat, would still pass a test that only counted rulers.
	 */
	@Test
	void everyFoundedCivilizationHasExactlyOneLivingRuler() {
		List<CivFounder.Founding> founded = place(CivilizationCount.CAP).founded();
		assertEquals(CivilizationCount.CAP, founded.size(), "the dial was not seated");

		WorldHistory history = commit(founded);

		for (CivFounder.Founding founding : founded) {
			CivId civ = founding.civilization().id();
			FigureDraft ruler = founding.ruler();

			assertFalse(ruler.isDead(), civ.display() + " was founded by a dead ruler");
			assertEquals(ActorDrafts.UNEXPLAINED, ruler.profession(), "the profession was not reset");

			Reign reign = history.rulerOf(civ, CivFounding.FOUNDING_YEAR).orElseThrow(
					() -> new AssertionError(civ.display() + " is headless in its founding year"));

			assertEquals(ruler.id(), reign.ruler());

			// Exactly one, and it is the law-making office rather than whichever seat happened to be
			// written: every other office on the roster is vacant at founding (§S3.2).
			List<Incumbency> offices = history.officesOf(civ, CivFounding.FOUNDING_YEAR);
			assertEquals(1, offices.size(), civ.display() + " filled " + offices.size() + " offices");

			Incumbency office = offices.getFirst();
			assertEquals(ruler.id(), office.holder(), "the office and the reign name two people");
			assertEquals(Incumbency.MAXIMUM, office.strength());
			assertEquals(lawMakerOf(founding), office.position());
			assertTrue(office.heldIn(CivFounding.FOUNDING_YEAR));
		}
	}

	/**
	 * <b>Unconditional, and this is the half that is easy to lose later.</b> §S3.1 says civ placement
	 * contains zero reads of the position population requirement — the Entry 9b/9c latch governs
	 * offices claimed by a living world, not the seat a world is founded with.
	 *
	 * <p>A civilization at year 1 has a population of nobody: no region has been generated, no
	 * settlement exists and the founding ruler is the only person the world has. So <em>every</em> civ
	 * in this test is one whose population is below any requirement a position could state, and every
	 * one of them still has a ruler.
	 *
	 * <p>The stronger statement is structural and is made by the seam rather than by an assertion:
	 * {@link CivFounding#place} takes tables, an extent and a stream. There is no population source in
	 * reach of it, so no requirement <em>can</em> be consulted — the same argument that makes the seam
	 * unable to write.
	 */
	@Test
	void aCivilizationBelowEveryPositionRequirementIsStillSeated() {
		for (CivFounder.Founding founding : place(CivilizationCount.CAP).founded()) {
			assertEquals(Incumbency.MAXIMUM, founding.office().strength(),
					founding.civilization().id().display() + " was seated at a reduced link");
			assertEquals(founding.ruler().id(), founding.office().holder());
		}
	}

	/**
	 * The scan runs backwards, so the office that fills is the one the roster declared <b>last</b>.
	 *
	 * <p>Asserted against a template built here rather than against a shipped one, because what is
	 * being checked is the direction of the scan and not the content of a pack: a forwards scan passes
	 * every test that only reads the shipped data, since a shipped roster's first and last entries are
	 * both plausible-looking ids.
	 */
	@Test
	void theOfficeIsTheLastOneDeclaredAndNotTheFirst() {
		CivTemplate roster = rosterOf(List.of(
				DwarfCraft.id("first_declared"), DwarfCraft.id("middle"), DwarfCraft.id("last_declared")));

		assertEquals(DwarfCraft.id("last_declared"), roster.lawMakingOffice());
	}

	/**
	 * <b>Registry order decides who rules, and a reorder that looks cosmetic is not.</b> The same
	 * roster in two orders seats two different offices — which is the property {@code CivTemplate}
	 * carries the note about, and the reason the note is there rather than the reason the note is
	 * true.
	 */
	@Test
	void reorderingARosterChangesWhichOfficeRules() {
		List<Identifier> declared = List.of(DwarfCraft.id("monarch"), DwarfCraft.id("hammerer"));

		assertNotEquals(rosterOf(declared).lawMakingOffice(),
				rosterOf(declared.reversed()).lawMakingOffice());
	}

	/**
	 * And what the shipped packs currently say, pinned by name.
	 *
	 * <p>This is the test that makes a cosmetic reorder loud. Without it, moving {@code monarch} up a
	 * line in {@code mountain.json} is a diff that looks like tidying and a world whose hammerer holds
	 * the throne — the failure §S3.1 warns about, and one nothing else here would catch, because every
	 * other property of a founding survives it intact.
	 */
	@Test
	void theShippedRostersDeclareTheirThroneLast() {
		Map<String, String> thrones = Map.of(
				"mountain", "monarch",
				"forest", "druid",
				"evil", "demon");

		thrones.forEach((template, throne) -> {
			CivTemplate shipped = TEMPLATES.get(DwarfCraft.id(template)).orElseThrow(
					() -> new AssertionError("no shipped template " + template));

			assertEquals(DwarfCraft.id(throne), shipped.lawMakingOffice(),
					"the " + template + " roster no longer declares " + throne + " last, so its "
							+ "civilizations are now ruled by " + shipped.lawMakingOffice()
							+ " (§S3.1: roster order is load-bearing)");
		});
	}

	/**
	 * One seat, two holders in one year, refused where the record is built (§A8.3) — the shape a
	 * succession that seated an heir without ending the old tenure would leave behind.
	 */
	@Test
	void oneOfficeCannotBeHeldByTwoPeopleAtOnce() {
		CivId civ = CivId.of(SEED, 0);
		Identifier throne = DwarfCraft.id("monarch");

		WorldHistory seated = WorldHistory.EMPTY
				.with(Incumbency.seated(civ, throne, FigureId.ofWorld(SEED, 0), 1));

		IllegalArgumentException contested = assertThrows(IllegalArgumentException.class,
				() -> seated.with(Incumbency.seated(civ, throne, FigureId.ofWorld(SEED, 1), 1)));

		assertTrue(contested.getMessage().contains("two holders"), contested.getMessage());

		// Two different offices of one civilization is the ordinary case and must not be refused.
		seated.with(Incumbency.seated(civ, DwarfCraft.id("hammerer"), FigureId.ofWorld(SEED, 1), 1));
	}

	/** A vacancy is the absence of a record, so a roster's other offices are simply not there. */
	@Test
	void everyOtherOfficeOnTheRosterStartsVacant() {
		List<CivFounder.Founding> founded = place(CivilizationCount.CAP).founded();
		WorldHistory history = commit(founded);

		for (CivFounder.Founding founding : founded) {
			CivTemplate template = TEMPLATES.get(founding.civilization().template()).orElseThrow();
			int vacant = 0;

			for (Identifier position : template.positions()) {
				if (history.holderOf(founding.civilization().id(), position,
						CivFounding.FOUNDING_YEAR).isEmpty()) {
					vacant++;
				}
			}

			assertEquals(template.positions().size() - 1, vacant,
					founding.civilization().id().display() + " filled more than its throne");
		}
	}

	/** An incumbency survives a round trip, which is what makes the office a fact the save keeps. */
	@Test
	void anOfficeIsWrittenAndReadBack() {
		WorldHistory seated = commit(place(CivilizationCount.CAP).founded());

		WorldHistory decoded = WorldHistory.CODEC
				.encodeStart(JsonOps.INSTANCE, seated)
				.flatMap(json -> WorldHistory.CODEC.parse(JsonOps.INSTANCE, json))
				.getOrThrow(error -> new AssertionError("a seated world did not round trip: " + error));

		assertEquals(seated.incumbencies(), decoded.incumbencies());
	}

	/**
	 * A history written before offices existed decodes as a world whose offices are all vacant, which
	 * is what it was. No save version, because there is no old value to salvage — see
	 * {@link WorldHistory}.
	 */
	@Test
	void aHistoryWithNoOfficesInItStillReads() {
		JsonObject old = new JsonObject();
		old.add("civilizations", new JsonArray());
		old.add("reigns", new JsonArray());
		old.add("wars", new JsonArray());

		WorldHistory decoded = WorldHistory.CODEC
				.parse(JsonOps.INSTANCE, old)
				.getOrThrow(error -> new AssertionError("a pre-offices history did not read: " + error));

		assertTrue(decoded.incumbencies().isEmpty());
	}

	// ---- fixtures ----

	/** The office the roster this civilization was drawn from declares last. */
	private static Identifier lawMakerOf(CivFounder.Founding founding) {
		return TEMPLATES.get(founding.civilization().template()).orElseThrow(
				() -> new AssertionError("no template " + founding.civilization().template()))
				.lawMakingOffice();
	}

	/**
	 * What {@link CivFounding#commit} writes into world history, minus the two stores that need a
	 * server. The seam itself writes nothing, so a test that wants to read a founding back has to
	 * play it in.
	 */
	private static WorldHistory commit(List<CivFounder.Founding> founded) {
		WorldHistory history = WorldHistory.EMPTY;

		for (CivFounder.Founding founding : founded) {
			history = history.with(founding.civilization()).with(founding.reign())
					.with(founding.office());
		}

		return history;
	}

	private static CivFounding.Roster place(int asked) {
		try (RandomScope attempts = RandomScope.root(SEED, "founding");
				RandomScope stream = attempts.push("attempt:0")) {
			return CivFounding.place(SEED, 0, asked, TABLES, TEMPLATES, ShippedRegistries.values(),
					extent(4), RegionSurvey.UNSURVEYED, TestGround.EVERYWHERE, stream).placement();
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

	/** A shipped template with its roster swapped, so a scan can be tested on data it did not ship. */
	private static CivTemplate rosterOf(List<Identifier> positions) {
		CivTemplate mountain = TEMPLATES.get(DwarfCraft.id("mountain")).orElseThrow();

		return new CivTemplate(mountain.id(), mountain.defaultSiteType(), mountain.siteShaping(),
				mountain.ethics(), mountain.values(), positions, mountain.races(), mountain.evil());
	}
}
