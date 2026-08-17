package com.dwarfcraft.sim.value;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.ethics.ShippedRegistries;
import com.dwarfcraft.sim.figure.DeedCounts;
import com.dwarfcraft.sim.figure.Figure;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.figure.TombstoneLedgerData;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.history.CivEntityValues;
import com.dwarfcraft.sim.history.Civilization;
import com.dwarfcraft.sim.history.WorldHistory;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.EntityId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.profession.ProfessionMint;
import com.dwarfcraft.sim.race.CivTemplates;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.race.ShippedCivTemplates;
import com.dwarfcraft.sim.race.ShippedRaces;
import com.dwarfcraft.sim.region.RegionPos;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * T1.5: <b>a figure's values resolve through the entity they belong to, and through nothing they
 * used to belong to</b> (§E4, §E6).
 *
 * <p>The three claims here are one claim seen from three sides. Values come from the slot; changing
 * the slot changes them; and no step in between is needed to make that true. The third is the one
 * worth a test — a chain assembled per query and a chain flattened at mint agree on every assertion
 * anybody writes about a figure who never moves, so the only thing that separates them is a figure
 * who does.
 *
 * <p>Two civilizations of one people are what the reassignment moves between, deliberately. Their
 * value blocks differ because their ids do (§S3.1.2) and for no other reason, so a resolver reading
 * the race, the template or the pack instead of the slot would see two identical entities and pass
 * everything below.
 */
class PrimaryEntityValuesTest {
	private static final long SEED = 0x0C1F_2E3D_4A5B_6C7DL;

	private static final Values VALUES = ShippedRegistries.values();
	private static final Races RACES = ShippedRaces.load();
	private static final CivTemplates TEMPLATES = ShippedCivTemplates.load();

	private static final Identifier DWARF = id("dwarf");
	private static final Identifier MOUNTAIN = id("mountain");
	private static final Identifier MASON = Identifier.withDefaultNamespace("mason");

	private static final RegionId REGION = new RegionPos(3, 5).id(SEED);
	private static final SiteId HOME = SiteId.of(REGION, 0);

	private static final Name NAME = new Name(id("dwarvish"), id("civ"),
			List.of(new Name.Part(id("iron"), id("noun"))));

	private static final Civilization FIRST = Civilization.founded(CivId.of(SEED, 0), MOUNTAIN,
			DWARF, NAME, new RegionPos(0, 0), 1);
	private static final Civilization SECOND = Civilization.founded(CivId.of(SEED, 1), MOUNTAIN,
			DWARF, NAME, new RegionPos(1, 0), 1);

	private static final WorldHistory HISTORY = WorldHistory.EMPTY.with(FIRST).with(SECOND);

	private static final CivEntityValues ENTITIES = new CivEntityValues(HISTORY, VALUES, TEMPLATES);

	/**
	 * A minted figure, resolved through the ledger's own record: what their civilization holds is
	 * what they inherit, and the tier that answers says where it came from.
	 */
	@Test
	void aFiguresValuesResolveThroughTheirPrimaryEntity() {
		Figure minted = mint(draft(0).withPrimaryEntity(FIRST.id()));

		assertEquals(Optional.of(FIRST.id()), minted.primaryEntity(),
				"the mint dropped the affiliation the draft carried");

		ValueChain chain = chainFor(minted.id(), minted.race(), minted.primaryEntity());
		ValueProfile held = FIRST.values(VALUES, TEMPLATES);
		List<Identifier> inherited = new ArrayList<>();

		for (Identifier type : VALUES.ids()) {
			ValueResolution resolved = ValueResolution.of(chain, type);

			if (resolved.tier().equals(Optional.of(ValueTier.ENTITY))) {
				inherited.add(type);
				assertEquals(held.strength(type).orElseThrow(), resolved.strength(),
						() -> "the entity tier answered " + type + " with something the civ does not hold");
			}
		}

		assertFalse(inherited.isEmpty(), "nothing at all was inherited, so the tier proves nothing");
	}

	/**
	 * The same person, pointed at a different civilization: their values move, and nothing was
	 * refreshed, invalidated or re-minted to make them.
	 *
	 * <p>Everything above the slot is asserted to have stayed put. A resolver that rebuilt more than
	 * the entity tier would pass the first half of this and quietly re-roll what a figure cares about
	 * in their own right, which is the one thing §E5 says never moves because they changed
	 * affiliation.
	 */
	@Test
	void reassigningTheSlotChangesTheResolvedValuesWithNoRefreshStep() {
		FigureDraft before = draft(1).withPrimaryEntity(FIRST.id());
		FigureDraft after = before.withPrimaryEntity(SECOND.id());

		assertEquals(before.id(), after.id(), "the reassignment produced a different person");

		ValueChain chainBefore = chainFor(before.id(), before.race(), before.primaryEntity());
		ValueChain chainAfter = chainFor(after.id(), after.race(), after.primaryEntity());

		assertEquals(chainBefore.personal(), chainAfter.personal(),
				"reassignment moved what this figure holds of their own (§E5)");
		assertNotEquals(chainBefore.entity(), chainAfter.entity(),
				"two civs of one people drew the same block, so the fixture cannot see a change");

		List<Identifier> moved = new ArrayList<>();

		for (Identifier type : VALUES.ids()) {
			int first = ValueResolution.of(chainBefore, type).strength();
			int second = ValueResolution.of(chainAfter, type).strength();

			if (first != second) {
				moved.add(type);
			}
		}

		assertFalse(moved.isEmpty(), "the slot changed and every value this figure holds stayed");
	}

	/**
	 * Nothing is carried out of an affiliation that has been left, and nothing is carried out of one
	 * the world no longer has.
	 *
	 * <p>Stated over the types where the two civilizations actually disagree, because those are the
	 * only ones a stale answer is visible in: on a type they happen to agree about, a resolver
	 * reading the wrong entity gives the right number.
	 */
	@Test
	void nobodyCarriesValuesFromAnAffiliationTheyNoLongerHold() {
		FigureDraft figure = draft(2);

		ValueProfile first = FIRST.values(VALUES, TEMPLATES);
		ValueProfile second = SECOND.values(VALUES, TEMPLATES);

		ValueChain reassigned = chainFor(figure.id(), figure.race(), Optional.of(SECOND.id()));

		// A slot naming a civilization this world does not have: an id resolves or it does not, and a
		// dangling one is a member inheriting nothing rather than a load failure (§S3.6.3).
		ValueChain orphaned =
				chainFor(figure.id(), figure.race(), Optional.of(CivId.of(SEED, 99)));

		List<Identifier> disagreed = new ArrayList<>();

		for (Identifier type : VALUES.ids()) {
			OptionalInt held = first.strength(type);

			if (held.isEmpty() || held.equals(second.strength(type))) {
				continue;
			}

			disagreed.add(type);

			ValueResolution current = ValueResolution.of(reassigned, type);

			if (current.tier().equals(Optional.of(ValueTier.ENTITY))) {
				assertEquals(second.strength(type).orElseThrow(), current.strength(),
						() -> "the entity tier still answered " + type + " for the civ they left");
			}

			ValueResolution stray = ValueResolution.of(orphaned, type);

			assertNotEquals(Optional.of(ValueTier.ENTITY), stray.tier(),
					() -> "a civilization the world does not have answered for " + type);
		}

		assertFalse(disagreed.isEmpty(),
				"the two civilizations agree about everything, so a stale answer would be invisible");

		assertTrue(orphaned.entity().isEmpty(), "a dangling affiliation produced a populated tier");
	}

	/** Belonging to nothing is a state: the tier is empty and the walk falls through it. */
	@Test
	void anUnaffiliatedFigureResolvesWithAnEmptyEntityTier() {
		FigureDraft figure = draft(3);

		assertEquals(Optional.empty(), figure.primaryEntity(),
				"a draft acquired an affiliation nothing founded");

		ValueChain chain = chainFor(figure.id(), figure.race(), figure.primaryEntity());

		assertTrue(chain.entity().isEmpty());

		for (Identifier type : VALUES.ids()) {
			assertNotEquals(Optional.of(ValueTier.ENTITY), ValueResolution.of(chain, type).tier(),
					() -> "an empty entity tier answered for " + type);
		}
	}

	/** The slot is on the record, so it survives the save the record is written to (§S6.5). */
	@Test
	void theSlotIsPersistedAndAVersionFiveWorldLoadsUnaffiliated() {
		FigureLedgerData data = new FigureLedgerData();
		mintInto(data, draft(4).withPrimaryEntity(SECOND.id()));

		CompoundTag written = (CompoundTag) FigureLedgerData.CODEC
				.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
		FigureLedgerData reloaded = FigureLedgerData.CODEC.parse(NbtOps.INSTANCE, written).getOrThrow();

		assertEquals(FigureLedgerData.DATA_VERSION, written.getIntOr("dataVersion", 0));
		assertEquals(Optional.of(SECOND.id()), reloaded.entries().getFirst().primaryEntity());

		// A v5 world: nothing in it could be belonged to, so nobody in it comes back affiliated.
		CompoundTag entry = new CompoundTag();
		entry.putIntArray("id", UUIDUtil.uuidToIntArray(FigureId.of(REGION, 40).uuid()));
		entry.put("name", Name.CODEC.encodeStart(NbtOps.INSTANCE, NAME).getOrThrow());
		entry.putString("race", DWARF.toString());
		entry.putInt("birthYear", 1102);
		entry.putString("profession", MASON.toString());

		ListTag figures = new ListTag();
		figures.add(entry);

		CompoundTag ledger = new CompoundTag();
		ledger.putInt("dataVersion", 5);
		ledger.put("figures", figures);

		FigureLedgerData old = FigureLedgerData.CODEC.parse(NbtOps.INSTANCE, ledger).getOrThrow();

		assertEquals(Optional.empty(), old.entries().getFirst().primaryEntity());
		assertEquals(FigureLedgerData.DATA_VERSION,
				((CompoundTag) FigureLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, old).getOrThrow())
						.getIntOr("dataVersion", 0));
	}

	/** Assembled per call, out of the slot as it reads at this instant — never held (§E6). */
	private static ValueChain chainFor(FigureId id, Identifier race, Optional<EntityId> entity) {
		return ValueChains.of(VALUES, id, race, SEED, entity, ENTITIES);
	}

	private static FigureDraft draft(int ordinal) {
		return new FigureDraft(FigureId.of(REGION, ordinal), NAME, DWARF, 1102, OptionalInt.empty(),
				Optional.empty(), MASON, Optional.of(HOME), Optional.empty(), DeedCounts.EMPTY,
				Genome.EMPTY);
	}

	private static Figure mint(FigureDraft draft) {
		return mintInto(new FigureLedgerData(), draft);
	}

	private static Figure mintInto(FigureLedgerData data, FigureDraft draft) {
		FigureLedger ledger = new FigureLedger(data, new TombstoneLedgerData(), (site, race) -> {
		});

		return new ProfessionMint(ledger).professionTaken(HOME, draft);
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
