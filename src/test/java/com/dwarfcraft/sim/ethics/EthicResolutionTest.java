package com.dwarfcraft.sim.ethics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.figure.FigureView;
import com.dwarfcraft.sim.figure.TombstoneLedgerData;
import com.dwarfcraft.sim.harness.ForbiddenRegionStorage;
import com.dwarfcraft.sim.harness.TestPacks;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;

import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.CloseableResourceManager;

import org.junit.jupiter.api.Test;
import org.opentest4j.AssertionFailedError;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * §E2's two roots and §E3's chain, over the shipped registries.
 *
 * <p>The cases that matter here are the disagreements. A chain everybody agrees with resolves the
 * same from either end and proves nothing about the design; the reason ethics has two entry points
 * rather than one is the figure who breaks a law they do not believe in, and that is what most of
 * this file is about.
 */
class EthicResolutionTest {
	private static final Ethics ETHICS = shippedEthics();

	private static final Identifier THEFT = id("theft");
	private static final Identifier TREASON = id("treason");
	private static final Identifier LYING = id("lying");

	private static final Identifier ACCEPTABLE = id("acceptable");
	private static final Identifier MISGUIDED = id("misguided");
	private static final Identifier SHUN = id("shun");
	private static final Identifier PUNISH_SERIOUS = id("punish_serious");
	private static final Identifier PUNISH_CAPITAL = id("punish_capital");

	/**
	 * §E2's worked example: the thief who does not think theft is wrong. One chain, one stance
	 * table, and the disagreement is expressible because the two consumers enter at different
	 * points — not because anything stores their positions separately.
	 */
	@Test
	void aFigureCanFindAcceptableWhatTheirCivPunishes() {
		EthicChain chain = new EthicChain(ETHICS, baseline(Map.of(THEFT, PUNISH_SERIOUS)),
				EthicLayer.empty(EthicTier.CULTURE),
				personal(Map.of(THEFT, ACCEPTABLE)));

		EthicResolution believed = EthicResolution.forFigure(chain, THEFT);
		EthicResolution prescribed = EthicResolution.forJurisdiction(chain, THEFT);

		assertEquals(ACCEPTABLE, believed.stance().id());
		assertEquals(Optional.of(EthicTier.PERSONAL), believed.tier());
		assertFalse(believed.formalSanction());

		assertEquals(PUNISH_SERIOUS, prescribed.stance().id());
		assertEquals(Optional.of(EthicTier.CIV), prescribed.tier());
		assertTrue(prescribed.formalSanction());
	}

	/**
	 * The jurisdiction root does not read the personal tier — not "skips it when empty". A
	 * magistrate's answer cannot depend on who is standing in front of them, so a personal layer
	 * with an opinion on every trigger must change nothing about what the law prescribes.
	 */
	@Test
	void jurisdictionResolutionIgnoresPersonalOverridesEntirely() {
		EthicLayer civ = baseline(Map.of());
		EthicChain lawAlone = EthicChain.of(ETHICS, civ);

		Map<Identifier, Identifier> everything = new HashMap<>();
		ETHICS.triggers().forEach(trigger -> everything.put(trigger, ACCEPTABLE));
		EthicChain withOverrides = new EthicChain(ETHICS, civ, EthicLayer.empty(EthicTier.CULTURE),
				personal(everything));

		for (Identifier trigger : ETHICS.triggers()) {
			EthicResolution bare = EthicResolution.forJurisdiction(lawAlone, trigger);
			EthicResolution overridden = EthicResolution.forJurisdiction(withOverrides, trigger);

			assertEquals(bare.stance(), overridden.stance(), () -> "a personal override moved the "
					+ "jurisdiction's position on " + trigger);
			assertEquals(Optional.of(EthicTier.CIV), overridden.tier());
			assertEquals(ACCEPTABLE, EthicResolution.forFigure(withOverrides, trigger).stance().id(),
					() -> "the same override is invisible to the figure root for " + trigger);
		}
	}

	/**
	 * Culture sits between the two roots, so a drifted culture moves both — which is what makes it
	 * the jurisdiction's own position rather than a personal one. §E6's walk is on query, so the
	 * drift is visible without reminting anybody.
	 */
	@Test
	void aDriftedCultureMovesBothRoots() {
		EthicChain chain = new EthicChain(ETHICS,
				baseline(Map.of(THEFT, PUNISH_SERIOUS)),
				culture(Map.of(THEFT, SHUN)),
				personal(Map.of(TREASON, ACCEPTABLE)));

		assertEquals(SHUN, EthicResolution.forFigure(chain, THEFT).stance().id());
		assertEquals(SHUN, EthicResolution.forJurisdiction(chain, THEFT).stance().id());
		assertEquals(Optional.of(EthicTier.CULTURE),
				EthicResolution.forJurisdiction(chain, THEFT).tier());

		// The personal tier still only answers the figure root.
		assertEquals(ACCEPTABLE, EthicResolution.forFigure(chain, TREASON).stance().id());
		assertEquals(PUNISH_CAPITAL, EthicResolution.forJurisdiction(chain, TREASON).stance().id());
	}

	/** The tier a resolution reports is the tier that answered, top-down (§E3). */
	@Test
	void theNearestTierWithAnOpinionWins() {
		EthicChain chain = new EthicChain(ETHICS,
				baseline(Map.of(LYING, PUNISH_SERIOUS)),
				culture(Map.of(LYING, SHUN)),
				personal(Map.of(LYING, ACCEPTABLE)));

		assertEquals(Optional.of(EthicTier.PERSONAL), EthicResolution.forFigure(chain, LYING).tier());
		assertEquals(Optional.of(EthicTier.CULTURE),
				EthicResolution.forJurisdiction(chain, LYING).tier());
	}

	/**
	 * §E3: the baseline is complete, so no registered trigger reaches the fallback from either
	 * root. This is the property that makes NOT_APPLICABLE mean "not a thing anyone has a position
	 * on" rather than "the data has a hole here".
	 */
	@Test
	void everyRegisteredTriggerIsAnsweredByTheBaseline() {
		EthicChain chain = EthicChain.of(ETHICS, baseline(Map.of()));

		for (Identifier trigger : ETHICS.triggers()) {
			for (EthicResolution resolved : List.of(EthicResolution.forFigure(chain, trigger),
					EthicResolution.forJurisdiction(chain, trigger))) {
				assertFalse(resolved.isDefault(), () -> trigger + " fell through a complete baseline");
				assertEquals(Optional.of(EthicTier.CIV), resolved.tier());
				assertEquals(trigger, resolved.trigger());
			}
		}
	}

	/**
	 * §E6: resolution never fails. Ids nobody registered, ids from another namespace, and the
	 * stance ids themselves passed where a trigger belongs — every one answers with the documented
	 * default rather than throwing or handing back null.
	 */
	@Test
	void anythingAtAllResolvesToTheDefaultRatherThanFailing() {
		EthicChain chain = new EthicChain(ETHICS, baseline(Map.of()), culture(Map.of(THEFT, SHUN)),
				personal(Map.of(THEFT, ACCEPTABLE)));

		List<Identifier> strangers = List.of(id("no_such_act"), id("theft2"),
				Identifier.parse("minecraft:theft"), Identifier.parse("othermod:kill_animal"),
				PUNISH_CAPITAL, id("law"));

		for (Identifier stranger : strangers) {
			for (EthicResolution resolved : List.of(EthicResolution.forFigure(chain, stranger),
					EthicResolution.forJurisdiction(chain, stranger))) {
				assertNotNull(resolved, () -> "null resolution for " + stranger);
				assertTrue(resolved.isDefault(), () -> stranger + " resolved to a real opinion");
				assertSame(ETHICS.notApplicable(), resolved.stance());
				assertEquals(Optional.empty(), resolved.tier());
			}
		}
	}

	/**
	 * §E6: resolution performs no region load. The probe is the whole point of the case — the
	 * signature already admits no storage, so what this guards is the surrounding read path, where
	 * a "look the site up and ask it" fallback would actually be written. It is the consumer's real
	 * shape: find the figure, then ask what they think.
	 */
	@Test
	void neitherRootTouchesRegionStorage() {
		FigureLedger ledger = new FigureLedger(new FigureLedgerData(), new TombstoneLedgerData(),
				ForbiddenRegionStorage.INSTANCE);
		EthicChain chain = new EthicChain(ETHICS, baseline(Map.of(THEFT, PUNISH_SERIOUS)),
				culture(Map.of(LYING, SHUN)), personal(Map.of(THEFT, ACCEPTABLE)));

		for (int ordinal = 0; ordinal < 200; ordinal++) {
			FigureId subject = FigureId.of(RegionId.of(0xE721, ordinal, -ordinal), ordinal);
			Optional<FigureView> found = ledger.resolve(subject);

			assertTrue(found.isEmpty(), () -> "unminted " + subject.display() + " has a record");

			for (Identifier trigger : ETHICS.triggers()) {
				assertNotNull(EthicResolution.forFigure(chain, trigger).stance());
				assertNotNull(EthicResolution.forJurisdiction(chain, trigger).stance());
			}
		}
	}

	/** The probe is live: without this the case above would pass against an unreachable storage. */
	@Test
	void theForbiddenStorageActuallyFailsWhenSomethingTouchesIt() {
		assertThrows(AssertionFailedError.class, () ->
				ForbiddenRegionStorage.INSTANCE.debitPopulation(
						com.dwarfcraft.sim.id.SiteId.of(RegionId.of(0xE721, 0, 0), 0), id("dwarf")));
	}

	/**
	 * Completeness is the civ tier's alone (§E3). A sparse tier that claimed it would mean a row
	 * per trigger per figure, which is the storage shape §E5 exists to avoid — so the claim is
	 * asserted here rather than left to whoever adds the next tier.
	 */
	@Test
	void onlyTheCivTierClaimsCompleteness() {
		assertTrue(EthicTier.CIV.complete());

		for (EthicTier tier : EthicTier.values()) {
			if (tier != EthicTier.CIV) {
				assertFalse(tier.complete(), () -> tier + " claims completeness; only the civ "
						+ "baseline is complete (§E3)");
				assertTrue(EthicLayer.empty(tier).isEmpty());
			}
		}

		assertThrows(IllegalArgumentException.class, () -> EthicLayer.empty(EthicTier.CIV));
	}

	/** A baseline with a hole is the silent-fallthrough case; it fails where it is built. */
	@Test
	void aCivLayerMissingATriggerIsRejected() {
		Map<Identifier, Identifier> incomplete = new HashMap<>();
		ETHICS.triggers().forEach(trigger -> incomplete.put(trigger, MISGUIDED));
		incomplete.remove(TREASON);

		IllegalArgumentException thrown = assertThrows(IllegalArgumentException.class,
				() -> EthicLayer.of(EthicTier.CIV, ETHICS, incomplete));

		assertTrue(thrown.getMessage().contains("treason"), thrown.getMessage());
	}

	/** §E6 cannot promise never to fail over a layer holding references to things that do not exist. */
	@Test
	void aLayerReferencingSomethingUnregisteredIsRejected() {
		assertThrows(IllegalArgumentException.class, () -> EthicLayer.of(EthicTier.CULTURE, ETHICS,
				Map.of(THEFT, id("punish_severely"))));

		assertThrows(IllegalArgumentException.class, () -> EthicLayer.of(EthicTier.PERSONAL, ETHICS,
				Map.of(id("jaywalking"), SHUN)));
	}

	/** Which tier a layer is decides which root reads it, so the slot cannot take another's layer. */
	@Test
	void aLayerCannotSitInAnotherTiersSlot() {
		assertThrows(IllegalArgumentException.class, () -> new EthicChain(ETHICS, baseline(Map.of()),
				personal(Map.of(THEFT, ACCEPTABLE)), EthicLayer.empty(EthicTier.PERSONAL)));
	}

	/** Sparseness is real: a chain for the ordinary figure stores nothing above the baseline (§E5). */
	@Test
	void theOrdinaryChainIsEmptyAboveTheBaseline() {
		EthicChain chain = EthicChain.of(ETHICS, baseline(Map.of()));

		assertTrue(chain.culture().isEmpty());
		assertTrue(chain.personal().isEmpty());
		assertEquals(ETHICS.triggerCount(), chain.civ().size());
	}

	/** A complete baseline: MISGUIDED everywhere, with {@code overrides} laid on top. */
	private static EthicLayer baseline(Map<Identifier, Identifier> overrides) {
		Map<Identifier, Identifier> stances = new HashMap<>();
		ETHICS.triggers().forEach(trigger -> stances.put(trigger, MISGUIDED));
		stances.put(TREASON, PUNISH_CAPITAL);
		stances.putAll(overrides);
		return EthicLayer.of(EthicTier.CIV, ETHICS, stances);
	}

	private static EthicLayer culture(Map<Identifier, Identifier> stances) {
		return EthicLayer.of(EthicTier.CULTURE, ETHICS, stances);
	}

	private static EthicLayer personal(Map<Identifier, Identifier> stances) {
		return EthicLayer.of(EthicTier.PERSONAL, ETHICS, stances);
	}

	private static Ethics shippedEthics() {
		try (CloseableResourceManager resources = TestPacks.shipped()) {
			return new EthicsLoader().reloadFrom(resources).ethics();
		}
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
