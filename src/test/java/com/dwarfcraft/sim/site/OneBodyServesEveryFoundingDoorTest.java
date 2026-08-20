package com.dwarfcraft.sim.site;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import com.dwarfcraft.sim.ethics.ShippedRegistries;
import com.dwarfcraft.sim.harness.SourceScan;
import com.dwarfcraft.sim.history.Civilization;
import com.dwarfcraft.sim.id.GovernmentId;
import com.dwarfcraft.sim.race.CivTemplates;
import com.dwarfcraft.sim.race.ShippedCivTemplates;
import com.dwarfcraft.sim.value.Values;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;

/**
 * F2.6's shared-body guard: <b>the year-1 path and the conquest path are one function</b> (§59.8,
 * T3.5).
 *
 * <p>DF's government mint reads no year, no game mode and no stage global anywhere in its 60 KB
 * placement caller's reach: worldgen civ placement and both stage-8 expansion doors push identical
 * arguments into an identical body. That is a finding rather than a tidy-up — it is what says the
 * year-1 founding takes no shortcut the conquest path does not also get — and the way to keep it is
 * to leave the mint nothing to arm on.
 *
 * <p><b>Neither door exists yet</b> (D1 is unbuilt), so this is written against the mint rather than
 * against a founding, the same way F2.5's two-link guard was. What it pins meanwhile is the property
 * that makes one body possible: the derivation is a pure function of its five arguments, and none of
 * the five can tell it which door called.
 */
class OneBodyServesEveryFoundingDoorTest {
	private static final Path MINT =
			Path.of("src/main/java/com/dwarfcraft/sim/site/GovernmentMint.java");

	private static final CivTemplates TEMPLATES = ShippedCivTemplates.load();

	private static final Values VALUES = ShippedRegistries.values();

	/** One door. A second construction site is a second copy free to drift from this one. */
	@Test
	void thereIsOneDoor() {
		assertEquals(List.of("GovernmentMint.java"),
				List.copyOf(SourceScan.filesMatching(Pattern.compile("new\\s+SiteGovernment\\s*\\("))),
				"something other than the mint builds a site government");
	}

	/**
	 * And nothing it could arm on. A year would let the mint behave differently at founding from at
	 * conquest; a mode or a stage would let it behave differently in worldgen from in play. DF reads
	 * none of the three, and there is no parameter here that carries any of them.
	 */
	@Test
	void nothingTellsTheMintWhichDoorCalledIt() {
		String code = SourceScan.code(read(MINT));

		for (String arm : List.of("year", "Year", "stage", "Stage", "gamemode", "GameMode",
				"conquest", "founding", "Founding", "worldgen", "Chronicle", "PreHistory")) {
			assertFalse(code.contains(arm),
					() -> "the government mint names " + arm + ". Civ placement and both expansion "
							+ "doors pass identical arguments into an identical body, so a mint that "
							+ "can tell them apart is one that will eventually be asked to");
		}
	}

	/**
	 * Same arguments, same government — which is what lets two callers share a body without either
	 * having to know about the other.
	 */
	@Test
	void theDerivationIsAPureFunctionOfItsArguments() {
		Civilization parent = Fixtures.civilization("mountain", "dwarf", 0);
		GovernmentId id = GovernmentId.of(Fixtures.SITE, 0);

		assertEquals(derive(id, parent, SiteTypes.MOUNTAIN_HALL),
				derive(id, parent, SiteTypes.MOUNTAIN_HALL));
	}

	/**
	 * <b>Conquest mints a fresh government rather than transferring one</b> (§S3.5). Governments
	 * accumulate over a site's history, so their count is not a function of site count in either
	 * direction — and the mint has no way to find an existing one even if it wanted to.
	 *
	 * <p>The two are equal in everything the copy carries and differ only in id, which is the
	 * assertion that separates "a second government exists" from "the first one was handed to the
	 * conqueror".
	 */
	@Test
	void conquestMintsAFreshGovernmentForASiteThatAlreadyHasOne() {
		Civilization founder = Fixtures.civilization("mountain", "dwarf", 0);
		Civilization conqueror = Fixtures.civilization("mountain", "dwarf", 0);

		SiteGovernment first = derive(GovernmentId.of(Fixtures.SITE, 0), founder,
				SiteTypes.MOUNTAIN_HALL);
		SiteGovernment second = derive(GovernmentId.of(Fixtures.SITE, 1), conqueror,
				SiteTypes.MOUNTAIN_HALL);

		assertNotEquals(first.id(), second.id(),
				"the second government of a site took the first one's id, so a site can only ever "
						+ "have had one and the ledger cannot hold both");
		assertEquals(first.template(), second.template());
		assertEquals(first.positions(), second.positions());
		assertEquals(first.values(), second.values());
	}

	private static SiteGovernment derive(GovernmentId id, Civilization parent, Identifier siteType) {
		return GovernmentMint.derive(id, parent, TEMPLATES, VALUES, siteType);
	}

	private static String read(Path path) {
		try {
			return Files.readString(path);
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + path.toAbsolutePath(), failure);
		}
	}
}
