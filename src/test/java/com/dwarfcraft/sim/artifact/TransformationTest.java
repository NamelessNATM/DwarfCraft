package com.dwarfcraft.sim.artifact;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.claim.ClaimLedger;
import com.dwarfcraft.sim.claim.ClaimLedgerData;
import com.dwarfcraft.sim.id.ArtifactId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.save.SaveFormat;
import com.dwarfcraft.sim.title.Binding;
import com.dwarfcraft.sim.title.TitleTuple;

import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

/**
 * AR12: <b>a named item transformed into another form of itself keeps its name and its record</b>
 * (Artifacts §8.2), with its own dated event.
 *
 * <p>This file is the ledger half — the world's account of the change, which is the half that has to
 * be right for anything downstream to say anything true. The item half is
 * {@link InheritanceIsCutTest}, which is where the flag on the stack and vanilla's own recipes are.
 *
 * <p><b>The mutation this exists to catch is the tidy one.</b> A transformation implemented as
 * <em>mint a new record for the new item and copy the name across</em> would look right in play — the
 * sword comes off the table named — and would be §8.3's declined mechanic arriving through the door
 * §8.2 opened: two records for one object, both titled, neither knowing about the other, and a world
 * that quietly multiplies named things every time somebody upgrades one. So the assertions below are
 * about the id staying the same and the ledger not growing, not about the name being present.
 */
class TransformationTest {
	private static final long SEED = 0x0DEA_D0B7_EC70_00CL;
	private static final RegionId REGION = RegionId.of(SEED, 2, 9);

	private static final SiteId HOLD = SiteId.of(REGION, 0);
	private static final ArtifactId SWORD = ArtifactId.of(REGION, 0);
	private static final FigureId SMITH = FigureId.of(REGION, 100);

	private static final Named DIAMOND = Named.thing(id("diamond_sword"));
	private static final Named NETHERITE = Named.thing(id("netherite_sword"));

	private static final int FORGED = 300;
	private static final int UPGRADED = 341;

	private final ArtifactLedgerData records = new ArtifactLedgerData();
	private final ArtifactLedger ledger = new ArtifactLedger(records);
	private final ClaimLedger beliefs = new ClaimLedger(new ClaimLedgerData());

	/**
	 * <b>The done criterion.</b> The blade is upgraded, and everything the world knew about it is
	 * still there afterwards under the same id — its name, who made it, where it is, who wants it —
	 * with two things changed: what it is, and a dated row saying so.
	 *
	 * <p>Asserted across a save rather than in this session's object graph, for
	 * {@code DestructionTest}'s reason: what has to survive is the file, and a row that did not make
	 * it through the codec reads identically until the next load.
	 */
	@Test
	void anUpgradedBladeIsTheSameObjectAndSaysWhatItUsedToBe() {
		ArtifactRecord sword = namedSword();
		ledger.claim(SMITH, SWORD, ClaimKind.treasure(), 320);

		assertTrue(ledger.transform(Transformation.of(sword, NETHERITE, UPGRADED)));

		ArtifactLedger reloaded = reload();
		ArtifactRecord blade = reloaded.resolve(SWORD).orElseThrow(
				() -> new AssertionError("the world lost the sword when the sword was upgraded; a "
						+ "transformation rewrites a slot and mints nothing (§8.2)"));

		assertEquals(1, reloaded.size(),
				"the upgrade produced a second record; the object is the same object (§8.2)");
		assertEquals(NETHERITE, blade.item(), "the record still describes the blade it used to be");
		assertEquals(sword.title(), blade.title(), "the name did not survive the upgrade (§8.2)");
		assertEquals(sword.creation(), blade.creation(), "who forged it stopped being true");
		assertEquals(Whereabouts.kept(HOLD), blade.where(), "the upgrade moved it");
		assertEquals(List.of(SMITH), blade.claims().figures(), "the claim did not follow the object");
		assertEquals(sword.census(), blade.census(), "the world's written-down opinion was rewritten");

		assertEquals(List.of(new Transformation(SWORD, DIAMOND, NETHERITE, UPGRADED)),
				reloaded.formsOf(SWORD), "the change happened with no account of it");
	}

	/**
	 * <b>The trail is a log, which is what the slot alone could never be.</b> Reforged twice, the
	 * record says what the blade is and the log says what it has been — in order, with the first row
	 * still naming the form it was minted as.
	 *
	 * <p>The mutation here is a single {@code transformedFrom} field on the record, which passes every
	 * assertion in the test above and silently answers <em>this was always a netherite sword</em> to a
	 * question about a diamond one.
	 */
	@Test
	void anObjectReforgedTwiceRemembersBothForms() {
		Named ruined = Named.thing(id("iron_sword"));

		namedSword();
		ledger.transform(Transformation.of(records.find(SWORD).orElseThrow(), NETHERITE, UPGRADED));
		ledger.transform(Transformation.of(records.find(SWORD).orElseThrow(), ruined, UPGRADED + 9));

		assertEquals(List.of(new Transformation(SWORD, DIAMOND, NETHERITE, UPGRADED),
					new Transformation(SWORD, NETHERITE, ruined, UPGRADED + 9)),
				reload().formsOf(SWORD), "the trail is not both forms in the order they happened");

		assertEquals(ruined, reload().resolve(SWORD).orElseThrow().item());
	}

	/** An object nobody ever reforged has a history, and the history is that it is what it was. */
	@Test
	void anObjectNothingReforgedHasAnEmptyTrail() {
		namedSword();

		assertEquals(List.of(), ledger.formsOf(SWORD));
		assertEquals(0, records.transformationCount());
	}

	/**
	 * <b>A replayed row is a no-op</b>, which is what lets a pass run twice install one history
	 * (§S4.5). Both recognitions are exercised: the object's current form answers it for a trail of
	 * one row, and the log answers it for an object reforged since.
	 */
	@Test
	void reapplyingATransformationChangesNothing() {
		namedSword();
		Transformation upgrade = Transformation.of(records.find(SWORD).orElseThrow(), NETHERITE,
				UPGRADED);

		assertTrue(ledger.transform(upgrade));
		assertFalse(ledger.transform(upgrade), "the same upgrade applied twice was recorded twice");

		Named ruined = Named.thing(id("iron_sword"));
		ledger.transform(Transformation.of(records.find(SWORD).orElseThrow(), ruined, UPGRADED + 9));

		assertFalse(ledger.transform(upgrade),
				"a replayed row was read as a conflict once the object had been reforged again");
		assertEquals(2, records.transformationCount());
		assertEquals(ruined, records.find(SWORD).orElseThrow().item(), "the replay rewound the slot");
	}

	/**
	 * A row whose origin is neither what the object is nor what it is becoming is refused rather than
	 * applied: something else reforged it in between, and the ledger has no way to say which of the
	 * two happened later. The same posture {@code displace} takes for the same reason.
	 */
	@Test
	void aRowFromAFormTheObjectIsNotInIsRefused() {
		namedSword();
		ledger.transform(Transformation.of(records.find(SWORD).orElseThrow(), NETHERITE, UPGRADED));

		assertThrows(IllegalStateException.class, () -> ledger.transform(
				new Transformation(SWORD, Named.thing(id("iron_sword")), Named.thing(id("mace")),
						UPGRADED + 1)));

		assertEquals(NETHERITE, records.find(SWORD).orElseThrow().item(),
				"the refused row was applied anyway");
	}

	/** And nothing reforges a thing that no longer exists (§7.2). */
	@Test
	void aDestroyedObjectCannotBeReforged() {
		namedSword();
		ledger.destroy(SWORD, Destruction.inPlay(UPGRADED), beliefs);

		assertThrows(IllegalStateException.class, () -> ledger.transform(
				new Transformation(SWORD, DIAMOND, NETHERITE, UPGRADED + 1)));
	}

	/** An object the ledger never heard of has no slot to rewrite. */
	@Test
	void aRowNamingNoObjectIsRefused() {
		assertThrows(IllegalArgumentException.class, () -> ledger.transform(
				new Transformation(SWORD, DIAMOND, NETHERITE, UPGRADED)));
	}

	/**
	 * <b>A row saying a thing became what it already was is not an event.</b> This is what an armour
	 * trim, an anvil repair and a re-enchant are — the object comes out the form it went in — and the
	 * type refuses to express one rather than leaving every fold over the log to filter them out.
	 */
	@Test
	void aTransformationIntoTheSameFormIsNotSayable() {
		assertThrows(IllegalArgumentException.class,
				() -> new Transformation(SWORD, DIAMOND, DIAMOND, UPGRADED));
	}

	/**
	 * <b>A save written before AR12 still reads, with nothing ever having been reforged.</b> That is
	 * what those files hold rather than a gap: a v9 world had no transform path, and the one live
	 * transformation there is went unrecorded in it.
	 */
	@Test
	void aVersionNineSaveLoadsWithAnEmptyTrail() {
		ArtifactRecord sword = namedSword();

		Tag file = NbtOps.INSTANCE.mapBuilder()
				.add(SaveFormat.VERSION_KEY, NbtOps.INSTANCE.createInt(9))
				.add("artifacts", NbtOps.INSTANCE.createList(List.of(
						ArtifactRecord.CODEC.encodeStart(NbtOps.INSTANCE, sword).getOrThrow()).stream()))
				.build(NbtOps.INSTANCE.empty())
				.getOrThrow();

		ArtifactLedgerData loaded = ArtifactLedgerData.CODEC.parse(NbtOps.INSTANCE, file).getOrThrow();

		assertEquals(List.of(), loaded.transformations());
		assertEquals(sword.item(), new ArtifactLedger(loaded).resolve(SWORD).orElseThrow().item(),
				"the entry a v9 file did record was lost");
	}

	/** And the format still writes what this version claims to write. */
	@Test
	void theWrittenVersionIsTheOneTheReadersAreListedUnder() {
		assertEquals(ArtifactLedgerData.DATA_VERSION, ArtifactLedgerData.FORMAT.writeVersion());
		assertTrue(ArtifactLedgerData.FORMAT.readableVersions().contains(9),
				"a save written by the previous version is no longer readable");
	}

	/** A blade the world knows by name, censused where it was forged. */
	private ArtifactRecord namedSword() {
		records.put(ArtifactRecord.unclaimed(SWORD, DIAMOND,
				Optional.of(new TitleTuple(id("regalia"), 3, Binding.FALLBACK, 77L)),
				Creation.byFigure(SMITH, HOLD, FORGED), Whereabouts.kept(HOLD)));

		CensusPass.take(ledger);

		return records.find(SWORD).orElseThrow();
	}

	/** The ledger as a later load will find it, rather than as this session happens to hold it. */
	private ArtifactLedger reload() {
		Tag saved = ArtifactLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, records).getOrThrow();
		return new ArtifactLedger(ArtifactLedgerData.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow());
	}

	private static Identifier id(String path) {
		return Identifier.withDefaultNamespace(path);
	}
}
