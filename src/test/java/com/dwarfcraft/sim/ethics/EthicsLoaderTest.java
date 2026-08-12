package com.dwarfcraft.sim.ethics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.harness.TestPacks;
import com.dwarfcraft.sim.value.Values;

import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.CloseableResourceManager;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The registries of §E1, driven through the loader the server runs. Nothing here parses a registry
 * file down a side path, and the failure cases are datapacks rather than hand-built tables — a
 * check that only runs when a test calls a constructor is not a check the load performs.
 */
class EthicsLoaderTest {
	@Test
	void shippedRegistriesLoad() {
		EthicsLoader.Tables tables = load(List.of(TestPacks.SHIPPED));
		Ethics ethics = tables.ethics();

		assertEquals(22, ethics.triggerCount(), "Entry 7's trigger taxonomy");
		assertEquals(17, ethics.stanceCount(), "Entry 7's stance taxonomy");
		assertEquals(33, tables.values().size(), "Entry 7's value taxonomy");

		assertTrue(ethics.trigger(id("dwarfcraft:theft")).isPresent());
		assertTrue(tables.values().type(id("dwarfcraft:law")).isPresent());
	}

	/**
	 * §E6's resolution bottoms out on NOT_APPLICABLE, so a pack without one has no answer for an
	 * unstanced trigger. That has to fail at load: by the time a consumer asks, resolution has
	 * already promised never to fail.
	 */
	@Test
	void aMissingNotApplicableStanceFailsTheLoad(@TempDir Path pack) throws IOException {
		writeMinimalPack(pack);
		Files.delete(file(pack, "ethic_stance", "not_applicable"));

		IllegalArgumentException thrown =
				assertThrows(IllegalArgumentException.class, () -> load(List.of(pack)));

		assertTrue(thrown.getMessage().contains("not_applicable"), thrown.getMessage());
	}

	/**
	 * §E1.2's key spaces are disjoint. A pack declaring one id in two registries is told which two
	 * files disagree — "duplicate id" without the sources is a message that starts a search.
	 */
	@Test
	void aDuplicateIdAcrossRegistriesFailsNamingBothSources(@TempDir Path pack) throws IOException {
		writeMinimalPack(pack);
		Files.writeString(file(pack, "value_type", "theft"), "{}");

		IllegalStateException thrown =
				assertThrows(IllegalStateException.class, () -> load(List.of(pack)));

		assertTrue(thrown.getMessage().contains("ethic_trigger/theft.json"), thrown.getMessage());
		assertTrue(thrown.getMessage().contains("value_type/theft.json"), thrown.getMessage());
	}

	/** A pack overriding a shipped entry is an override, not a duplicate — §E9.2 curates by editing. */
	@Test
	void overridingAShippedEntryIsNotADuplicate(@TempDir Path pack) throws IOException {
		Files.createDirectories(dir(pack, "ethic_stance"));
		Files.writeString(file(pack, "ethic_stance", "shun"), "{\"position\": 105}");

		Ethics ethics = load(List.of(TestPacks.SHIPPED, pack)).ethics();

		assertEquals(105, ethics.stance(id("dwarfcraft:shun")).orElseThrow().position());
		assertEquals(17, ethics.stanceCount());
	}

	/**
	 * §E7: malformed hard-fails naming the file and the token. A misspelt field is the dangerous
	 * case — ignoring it would leave crime holding a PUNISH_* stance that quietly stopped saying it
	 * was a formal sanction.
	 */
	@Test
	void anUnknownFieldFailsTheLoadNamingIt(@TempDir Path pack) throws IOException {
		writeMinimalPack(pack);
		Files.writeString(file(pack, "ethic_stance", "punish_exile"),
				"{\"position\": 140, \"formal_sanctions\": true}");

		IllegalStateException thrown =
				assertThrows(IllegalStateException.class, () -> load(List.of(pack)));

		assertTrue(thrown.getMessage().contains("formal_sanctions"), thrown.getMessage());
		assertTrue(thrown.getMessage().contains("punish_exile.json"), thrown.getMessage());
	}

	@Test
	void aStanceMissingItsPositionFailsTheLoad(@TempDir Path pack) throws IOException {
		writeMinimalPack(pack);
		Files.writeString(file(pack, "ethic_stance", "shun"), "{}");

		assertThrows(IllegalStateException.class, () -> load(List.of(pack)));
	}

	/** §E2's continuum cannot order two responses at one point. */
	@Test
	void twoStancesAtOnePositionFailTheLoad(@TempDir Path pack) throws IOException {
		writeMinimalPack(pack);
		Files.writeString(file(pack, "ethic_stance", "shun"), "{\"position\": 20}");

		IllegalArgumentException thrown =
				assertThrows(IllegalArgumentException.class, () -> load(List.of(pack)));

		assertTrue(thrown.getMessage().contains("position 20"), thrown.getMessage());
	}

	/**
	 * §E1.2 in the shipped data, not merely in the prose: no act is also an abstraction. The loader
	 * would refuse such a pack, but that only proves the rule is enforceable — this proves the
	 * taxonomy actually obeys it.
	 */
	@Test
	void noValueTypeKeyCollidesWithAnEthicTriggerKey() {
		EthicsLoader.Tables tables = load(List.of(TestPacks.SHIPPED));

		Set<String> shared = new HashSet<>(tables.ethics().triggers().stream()
				.map(Identifier::getPath).toList());
		shared.retainAll(tables.values().ids().stream().map(Identifier::getPath).toList());

		assertEquals(Set.of(), shared, "ethics are keyed by acts and values by abstractions (§E1.2)");
	}

	/** Crime filters the formal sanctions by asking, not by matching id text (§E2). */
	@Test
	void formalSanctionsArePreciselyThePunishStances() {
		Ethics ethics = load(List.of(TestPacks.SHIPPED)).ethics();

		assertEquals(
				List.of("punish_reprimand", "punish_serious", "punish_exile", "punish_capital"),
				ethics.formalSanctions().stream().map(s -> s.id().getPath()).toList());
	}

	@Test
	void theContinuumRunsGentlestFirst() {
		Ethics ethics = load(List.of(TestPacks.SHIPPED)).ethics();
		List<String> order = ethics.continuum().stream().map(s -> s.id().getPath()).toList();

		assertEquals(0, order.indexOf("not_applicable"));
		assertEquals(order.size() - 1, order.indexOf("unthinkable"));
		assertTrue(order.indexOf("shun") < order.indexOf("punish_capital"));
		assertTrue(ethics.stance(id("dwarfcraft:punish_capital")).orElseThrow()
				.harsherThan(ethics.stance(id("dwarfcraft:shun")).orElseThrow()));
	}

	@Test
	void aPackWithNoValueTypesFailsTheLoad(@TempDir Path pack) throws IOException {
		writeMinimalPack(pack);
		Files.delete(file(pack, "value_type", "law"));

		assertThrows(IllegalArgumentException.class, () -> load(List.of(pack)));
	}

	@Test
	void readingBeforeTheFirstReloadThrows() {
		EthicsLoader loader = new EthicsLoader();

		assertThrows(IllegalStateException.class, loader::ethics);
		assertThrows(IllegalStateException.class, loader::values);
	}

	/** Values load through the ethics loader and are otherwise untouched by it (§E1). */
	@Test
	void valuesCarryNothingButTheirName() {
		Values values = load(List.of(TestPacks.SHIPPED)).values();

		assertEquals(values.ids().stream().sorted().toList(), values.ids(),
				"value ids must be sorted for a seeded profile to reproduce");
		assertEquals(id("dwarfcraft:loyalty"),
				values.type(id("dwarfcraft:loyalty")).orElseThrow().id());
	}

	private static EthicsLoader.Tables load(List<Path> roots) {
		try (CloseableResourceManager resources = TestPacks.manager(roots)) {
			return new EthicsLoader().reloadFrom(resources);
		}
	}

	/**
	 * The smallest pack the loader accepts: one trigger, the two stances the cases below move
	 * around, and one value type. Written rather than derived from the shipped files so that a case
	 * about a missing entry is not also a case about which pack wins.
	 */
	private static void writeMinimalPack(Path pack) throws IOException {
		Files.createDirectories(dir(pack, "ethic_trigger"));
		Files.createDirectories(dir(pack, "ethic_stance"));
		Files.createDirectories(dir(pack, "value_type"));
		Files.createDirectories(dir(pack, "value_band"));

		// Prose needs bands to key on, and the bands must tile the scale (§E8); no prose file, so
		// this pack loads with an empty bank. See ValueProseTest for the cases about the bank.
		Files.writeString(file(pack, "value_band", "cold"), "{\"min\": -50, \"max\": -1}");
		Files.writeString(file(pack, "value_band", "indifferent"), "{\"min\": 0, \"max\": 0}");
		Files.writeString(file(pack, "value_band", "fond"), "{\"min\": 1, \"max\": 50}");

		Files.writeString(file(pack, "ethic_trigger", "theft"), "{}");
		Files.writeString(file(pack, "value_type", "law"), "{}");
		Files.writeString(file(pack, "ethic_stance", "not_applicable"), "{\"position\": 0}");
		Files.writeString(file(pack, "ethic_stance", "acceptable"), "{\"position\": 20}");
		Files.writeString(file(pack, "ethic_stance", "shun"), "{\"position\": 100}");
		Files.writeString(file(pack, "ethic_stance", "punish_exile"),
				"{\"position\": 140, \"formal_sanction\": true}");
	}

	private static Path dir(Path pack, String registry) {
		return pack.resolve("data").resolve("dwarfcraft").resolve("dwarfcraft").resolve(registry);
	}

	private static Path file(Path pack, String registry, String entry) {
		return dir(pack, registry).resolve(entry + ".json");
	}

	private static Identifier id(String id) {
		return Identifier.parse(id);
	}
}
