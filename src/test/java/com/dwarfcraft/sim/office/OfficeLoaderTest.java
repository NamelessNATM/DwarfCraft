package com.dwarfcraft.sim.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.harness.TestPacks;
import com.dwarfcraft.sim.race.CivTemplate;
import com.dwarfcraft.sim.race.CivTemplates;
import com.dwarfcraft.sim.race.ShippedCivTemplates;
import com.dwarfcraft.sim.sizing.SizingConstants;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * V0.1's done-criterion: every shipped office declares a precedence and a population threshold, and
 * the pair is loaded from data rather than named in Java.
 *
 * <p>Driven through the loader the server runs, with the failure cases written as datapacks — a
 * check that only fires when a test calls a constructor is not a check the load performs.
 */
class OfficeLoaderTest {
	/** The offices the three shipped rosters name between them; diplomat is named by two. */
	private static final int SHIPPED_OFFICES = 11;

	@Test
	void theShippedOfficesLoad() {
		Offices offices = ShippedOffices.load();

		assertEquals(SHIPPED_OFFICES, offices.size());
		assertEquals(new Office(id("dwarfcraft:monarch"), 1, 0, Set.of(), true),
				offices.get(id("dwarfcraft:monarch")).orElseThrow(),
				"the throne of a mortal people declares hereditary succession, which is the bit the "
						+ "declared-rule function switches the heir arm on (§6)");
	}

	/**
	 * <b>The criterion itself.</b> Not "every file parses" — every office a shipped roster
	 * <em>names</em> resolves, which is the relation that can silently break. The loaders have no
	 * ordering between them and neither cross-checks the other on purpose ({@link OfficeLoader}), so
	 * a roster entry with no office behind it is a load that succeeds twice and a seat with no
	 * precedence at fill time.
	 *
	 * <p>Both fields are required by the codec, so resolving is the whole of declaring both: there
	 * is no partial office to find.
	 */
	@Test
	void everyOfficeAShippedRosterNamesDeclaresBothFields() {
		Offices offices = ShippedOffices.load();

		assertEquals(new TreeSet<String>(), new TreeSet<>(rosterOffices().stream()
				.filter(office -> offices.get(office).isEmpty())
				.map(Identifier::toString).toList()),
				"a shipped roster names an office no pack declares. The dereference degrades by "
						+ "design (§S3.6.3), so nothing at load time would have said so — the seat "
						+ "would simply have no precedence and no threshold when the pass reached it");
	}

	/**
	 * §S3.1: a civilization is never headless, and §8.2's threshold is what makes a seat real. So
	 * the office a template seats its first ruler in — the last one its roster declares — has to be
	 * active at the founding, and a threshold above the founding headcount is a world founded with
	 * no ruler in it.
	 */
	@Test
	void everyRulersOfficeIsActiveFromTheFounding() {
		Offices offices = ShippedOffices.load();

		for (CivTemplate template : ShippedCivTemplates.load().all()) {
			Office ruler = offices.get(template.lawMakingOffice()).orElseThrow();

			assertEquals(0, ruler.populationThreshold(),
					template.id() + " seats its ruler in " + ruler + ", which a year-1 settlement "
							+ "has to meet; a civilization is never headless (§S3.1)");
		}
	}

	/**
	 * The two orderings have to agree. Which office a founding seats is roster <em>declaration
	 * order</em> — the backwards scan, so the last entry — and which seat the pass fills last is
	 * precedence (§4.1). Nothing forces the two to name the same office, and a roster where they
	 * disagree is a world its hammerer rules while its monarch's seat sorts as the throne.
	 *
	 * <p>Shipped data, checked as shipped data: this is not a rule the loader imposes, because a
	 * pack is allowed to write that world on purpose.
	 */
	@Test
	void theOfficeAFoundingSeatsIsTheMostSeniorOnItsRoster() {
		Offices offices = ShippedOffices.load();

		for (CivTemplate template : ShippedCivTemplates.load().all()) {
			Office ruler = offices.get(template.lawMakingOffice()).orElseThrow();

			for (Identifier named : template.positions()) {
				Office office = offices.get(named).orElseThrow();

				assertTrue(office.equals(ruler) || ruler.outranks(office),
						template.id() + " seats its ruler in " + ruler + " and also declares "
								+ office + ", which is at least as senior; lower is more senior "
								+ "(§7.4) and the ruler is the throne");
			}
		}
	}

	/**
	 * §8.2's threshold is sticky once crossed (§8.1) and settlements do not yet grow: a site is
	 * founded full at {@link SizingConstants#WORKSTATIONS_PER_SITE} and only ever shrinks, by
	 * promotion. So an office declaring more than that is a seat that is never active, never
	 * scanned, never filled and never reported — the same silent hole §7.1's appointer opens, by a
	 * different door.
	 *
	 * <p>Asserted against the founding constant rather than a literal, so the day settlements grow
	 * this stops being the ceiling and the assertion says which number moved.
	 */
	@Test
	void noShippedOfficeAsksForMorePeopleThanASettlementIsFoundedWith() {
		for (Office office : ShippedOffices.load().all()) {
			assertTrue(office.isMetBy(SizingConstants.WORKSTATIONS_PER_SITE),
					office + " is never active: a settlement is founded holding "
							+ SizingConstants.WORKSTATIONS_PER_SITE + " and does not yet grow, so "
							+ "nothing can cross that threshold and the seat is filled by nobody");
		}
	}

	/** One office, several rosters — the relation the table's shape is decided by (T2.4b). */
	@Test
	void oneOfficeIsNamedByMoreThanOneRoster() {
		CivTemplates templates = ShippedCivTemplates.load();

		assertEquals(2, templates.all().stream()
				.filter(template -> template.positions().contains(id("dwarfcraft:diplomat")))
				.count(),
				"the shipped diplomat stopped being shared. That is a data decision, and it is the "
						+ "one that says an office cannot be a block on a template");
	}

	/**
	 * A misspelt field is the dangerous case: {@code precedance} leaves the codec reporting a
	 * missing {@code precedence}, which names the field that is right rather than the one that is
	 * wrong.
	 */
	@Test
	void anUnknownFieldFailsTheLoadNamingFileAndToken(@TempDir Path pack) throws IOException {
		write(pack, "castellan", "{\"precedance\": 30, \"population_threshold\": 0}");

		IllegalStateException thrown = assertThrows(IllegalStateException.class, () -> load(pack));

		assertTrue(thrown.getMessage().contains("office/castellan.json"), thrown.getMessage());
		assertTrue(thrown.getMessage().contains("precedance"), thrown.getMessage());
	}

	/** Neither field has a default: an office that says nothing about seniority does not load. */
	@Test
	void anOfficeMissingItsPrecedenceFailsTheLoad(@TempDir Path pack) throws IOException {
		write(pack, "castellan", "{\"population_threshold\": 0}");

		IllegalStateException thrown = assertThrows(IllegalStateException.class, () -> load(pack));

		assertTrue(thrown.getMessage().contains("precedence"), thrown.getMessage());
	}

	/** And the same for the threshold, which would otherwise default a seat into being active. */
	@Test
	void anOfficeMissingItsPopulationThresholdFailsTheLoad(@TempDir Path pack) throws IOException {
		write(pack, "castellan", "{\"precedence\": 30}");

		IllegalStateException thrown = assertThrows(IllegalStateException.class, () -> load(pack));

		assertTrue(thrown.getMessage().contains("population_threshold"), thrown.getMessage());
	}

	/** Lower is more senior, so 0 is an office above the throne of the civilization declaring it. */
	@Test
	void anOfficeMoreSeniorThanTheThroneFailsTheLoad(@TempDir Path pack) throws IOException {
		write(pack, "castellan", "{\"precedence\": 0, \"population_threshold\": 0}");

		IllegalStateException thrown = assertThrows(IllegalStateException.class, () -> load(pack));

		assertTrue(thrown.getMessage().contains("office/castellan.json"), thrown.getMessage());
		assertTrue(thrown.getMessage().contains("precedence 0"), thrown.getMessage());
	}

	/** A negative threshold is what 0 already says, written by somebody who meant something else. */
	@Test
	void aNegativeThresholdFailsTheLoad(@TempDir Path pack) throws IOException {
		write(pack, "castellan", "{\"precedence\": 30, \"population_threshold\": -1}");

		assertThrows(IllegalStateException.class, () -> load(pack));
	}

	/** A pack adds an office by adding a file, which is the whole reason this is not a Java table. */
	@Test
	void aPackAddsAnOfficeByAddingAFile(@TempDir Path pack) throws IOException {
		write(pack, "castellan", "{\"precedence\": 30, \"population_threshold\": 12}");

		Offices offices = ShippedOffices.load(List.of(TestPacks.SHIPPED, pack));

		assertEquals(SHIPPED_OFFICES + 1, offices.size());
		assertEquals(Optional.of(new Office(id("dwarfcraft:castellan"), 30, 12)),
				offices.get(id("dwarfcraft:castellan")));
	}

	/** And curates one by editing it — an override is not a duplicate. */
	@Test
	void overridingAShippedOfficeIsNotADuplicate(@TempDir Path pack) throws IOException {
		write(pack, "hammerer", "{\"precedence\": 35, \"population_threshold\": 20}");

		Offices offices = ShippedOffices.load(List.of(TestPacks.SHIPPED, pack));

		assertEquals(SHIPPED_OFFICES, offices.size());
		assertEquals(35, offices.get(id("dwarfcraft:hammerer")).orElseThrow().precedence());
	}

	/**
	 * A pack with no offices loads empty rather than failing: every roster entry then dangles, which
	 * is the same state one deleted file produces and which the dereference already degrades on
	 * (§S3.6.3). Refusing it here would make "curate the offices down" impossible instead of
	 * curated.
	 */
	@Test
	void aPackWithNoOfficesLoadsAnEmptyTable(@TempDir Path pack) throws IOException {
		Files.createDirectories(pack);

		assertTrue(load(pack).isEmpty());
	}

	private static List<Identifier> rosterOffices() {
		return ShippedCivTemplates.load().all().stream()
				.flatMap(template -> template.positions().stream())
				.distinct()
				.toList();
	}

	private static Offices load(Path pack) {
		return ShippedOffices.load(List.of(pack));
	}

	private static void write(Path pack, String office, String json) throws IOException {
		Path file = pack.resolve("data/dwarfcraft/dwarfcraft/office/" + office + ".json");
		Files.createDirectories(file.getParent());
		Files.writeString(file, json);
	}

	private static Identifier id(String id) {
		return Identifier.parse(id);
	}
}
