package com.dwarfcraft.sim.ethics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.claim.ClaimLedger;
import com.dwarfcraft.sim.claim.ClaimLedgerData;
import com.dwarfcraft.sim.figure.Figure;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.figure.FigureView;
import com.dwarfcraft.sim.figure.TombstoneLedgerData;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.harness.PooledRegionStorage;
import com.dwarfcraft.sim.id.EventId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.profession.ProfessionMint;

import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * §E5's write path: what happened to a figure persists, and the figure does not move.
 *
 * <p>The three things worth breaking here are the three the criterion names — a figure that turned
 * out to be mutable after all, a second shift that quietly replaced the first, and a "sparse" store
 * that wrote a row for everyone who was merely asked.
 */
class EthicShiftTest {
	private static final long SEED = 0x1234_5678_9ABC_DEF0L;
	private static final RegionId REGION = RegionId.of(SEED, -3, 42);
	private static final SiteId ORIGIN = SiteId.of(REGION, 0);

	private static final Identifier DWARF = id("dwarf");
	private static final Identifier THEFT = id("theft");
	private static final Identifier TREASON = id("treason");
	private static final Identifier UNTHINKABLE = id("unthinkable");
	private static final Identifier ACCEPTABLE = id("acceptable");
	private static final Identifier SHUN = id("shun");
	private static final Identifier PUNISH_CAPITAL = id("punish_capital");

	private static final Name NAME = new Name(id("dwarvish"), id("person"),
			List.of(new Name.Part(id("iron"), id("noun"))));

	private static final Ethics ETHICS = ShippedRegistries.ethics();

	/** The robbery in year 212, and the one that finished the job in year 240. */
	private static final EventId ROBBED = EventId.of(REGION, 0);
	private static final EventId ROBBED_AGAIN = EventId.of(REGION, 1);

	private static final int FIGURES = 200;

	/**
	 * <b>The done criterion, first part.</b> A figure is robbed, hardens, and is the same record
	 * afterwards — by equality and by encoded bytes. §E5's divergence is load-bearing exactly here:
	 * everything holding a {@code FigureId} keeps its guarantee because the shift went somewhere
	 * else.
	 */
	@Test
	void aFigureIsUnchangedByAShift() {
		World world = new World();
		Figure victim = world.mint(0);
		Tag before = world.encodeFigures();

		world.shifts.record(victim.id(), new EthicShift(THEFT, UNTHINKABLE, 212, ROBBED));

		FigureView after = world.figures.resolve(victim.id()).orElseThrow();

		assertEquals(victim, after, "the stored record is not the one that was minted");
		assertEquals(before, world.encodeFigures(), "the figure store changed when a stance did");
		assertEquals(UNTHINKABLE, world.shifts.shifts(victim.id()).latest(THEFT).orElseThrow().stance(),
				"the shift went nowhere");
	}

	/**
	 * The reflective half of the same criterion: {@link Figure} has no mutable field and no method
	 * that could set a stance, so {@code Figure.setEthic} is not a thing that was left out — it is a
	 * thing that cannot be added without this test failing.
	 */
	@Test
	void nothingCanSetAStanceOnAFigure() {
		for (Field field : Figure.class.getDeclaredFields()) {
			assertTrue(Modifier.isFinal(field.getModifiers()),
					() -> "Figure." + field.getName() + " is not final; §E5's whole divergence is "
							+ "that this record does not change after mint");

			assertNotEquals(EthicShifts.class, field.getType(),
					() -> "Figure." + field.getName() + " holds a shift log; it belongs to the claim "
							+ "ledger, not to the person");
			assertNotEquals(EthicLayer.class, field.getType(),
					() -> "Figure." + field.getName() + " holds a stance layer (§E5)");
		}

		for (Class<?> type : List.of(Figure.class, FigureView.class, FigureLedger.class,
				FigureLedgerData.class)) {
			for (Method method : type.getDeclaredMethods()) {
				String name = method.getName().toLowerCase(Locale.ROOT);

				assertFalse(name.contains("ethic") || name.contains("stance") || name.contains("shift"),
						() -> type.getSimpleName() + "." + method.getName() + " puts ethics on the "
								+ "figure side of the split; the write path is EthicShiftLedger (§E5)");

				for (Class<?> parameter : method.getParameterTypes()) {
					assertNotEquals(EthicShift.class, parameter,
							() -> type.getSimpleName() + "." + method.getName() + " takes a shift");
					assertNotEquals(EthicShifts.class, parameter,
							() -> type.getSimpleName() + "." + method.getName() + " takes a shift log");
				}
			}
		}
	}

	/**
	 * <b>The done criterion, second part.</b> Hardening twice on one act leaves two records, not
	 * one. The ledger answers with the later stance and the earlier event is still there to be read
	 * — which is the difference between a history and a current value.
	 */
	@Test
	void aSecondShiftOnTheSamePairDoesNotEraseTheFirst() {
		World world = new World();
		Figure victim = world.mint(0);

		world.shifts.record(victim.id(), new EthicShift(THEFT, SHUN, 212, ROBBED));
		EthicShifts after = world.shifts.record(victim.id(),
				new EthicShift(THEFT, UNTHINKABLE, 240, ROBBED_AGAIN));

		assertEquals(2, after.size(), "the second shift overwrote the first");
		assertEquals(List.of(SHUN, UNTHINKABLE),
				after.history(THEFT).stream().map(EthicShift::stance).toList());
		assertEquals(List.of(ROBBED, ROBBED_AGAIN),
				after.history(THEFT).stream().map(EthicShift::cause).toList(),
				"both shifts are attributed, and to different events");

		// The layer wants the last word, and only the layer does.
		assertEquals(UNTHINKABLE, after.layer(ETHICS).stance(THEFT).orElseThrow().id());
		assertEquals(1, after.layer(ETHICS).size());

		// Still one claim: the figure's account grew, it was not filed twice.
		assertEquals(1, world.claims.size());

		// And it survives the save with both entries, in order.
		assertEquals(after, reload(world).shifts(victim.id()));
	}

	/**
	 * <b>The done criterion, third part.</b> Two hundred figures, every one of them asked for their
	 * conscience, and the claim store is byte-identical to one that was never touched. Reading is
	 * not writing, and the derived layer stays derived (§E5.1).
	 */
	@Test
	void aFigureWithNoShiftsAddsNoBytesToTheSave() {
		World world = new World();
		Tag untouched = world.encodeClaims();
		assertEquals(encode(new ClaimLedgerData()), untouched, "an empty claim store is not empty");

		int derived = 0;

		for (int ordinal = 0; ordinal < FIGURES; ordinal++) {
			Figure figure = world.mint(ordinal);

			derived += world.shifts.personal(ETHICS, figure.id(), figure.race(), SEED).size();
			world.shifts.shifts(figure.id());
			world.shifts.latest(figure.id(), THEFT);
		}

		assertTrue(derived > 0, "no figure in the fixture derived an override at all");
		assertEquals(untouched, world.encodeClaims(),
				"asking " + FIGURES + " figures what they think wrote something down");
		assertEquals(0, world.claims.size());

		// The check is only worth having if the store does grow when something actually happens.
		world.shifts.record(FigureId.of(REGION, 0), new EthicShift(THEFT, UNTHINKABLE, 212, ROBBED));
		assertNotEquals(untouched, world.encodeClaims(), "a recorded shift wrote nothing");
	}

	/**
	 * §E5.2 over §E5.1: the derivation says where a conscience starts, and what happened to someone
	 * is read above it. An act nothing happened on still answers with the derived stance, and the
	 * law is not moved by either.
	 */
	@Test
	void aShiftIsReadAboveTheDerivedOverride() {
		World world = new World();
		FigureId figure = someoneWhoDerivesAnOverride();

		EthicLayer beforeShift = world.shifts.personal(ETHICS, figure, DWARF, SEED);
		assertEquals(PersonalEthics.derive(ETHICS, figure, DWARF, SEED), beforeShift,
				"a figure with no shifts resolves to exactly their derived layer");

		Identifier rolled = ETHICS.triggers().stream().filter(beforeShift::covers).findFirst()
				.orElseThrow();

		world.shifts.record(figure, new EthicShift(TREASON, ACCEPTABLE, 212, ROBBED));

		EthicLayer afterShift = world.shifts.personal(ETHICS, figure, DWARF, SEED);

		assertEquals(ACCEPTABLE, afterShift.stance(TREASON).orElseThrow().id());
		assertEquals(beforeShift.size() + 1, afterShift.size(),
				"the shift replaced the derived overrides instead of joining them");

		for (Identifier trigger : ETHICS.triggers()) {
			if (!trigger.equals(TREASON)) {
				assertEquals(beforeShift.stance(trigger), afterShift.stance(trigger),
						() -> "shifting on treason moved this figure's position on " + trigger);
			}
		}

		// The chain reads it from the personal tier, and resolution still loads nothing.
		EthicChain chain = new EthicChain(ETHICS, baseline(), EthicLayer.empty(EthicTier.CULTURE),
				afterShift);
		EthicResolution resolved = EthicResolution.forFigure(chain, TREASON);

		assertEquals(ACCEPTABLE, resolved.stance().id());
		assertEquals(Optional.of(EthicTier.PERSONAL), resolved.tier());
		assertEquals(PUNISH_CAPITAL, EthicResolution.forJurisdiction(chain, TREASON).stance().id(),
				"a personal shift moved what the law prescribes");
		assertEquals(beforeShift.stance(rolled).orElseThrow().id(),
				EthicResolution.forFigure(chain, rolled).stance().id(),
				"an act nothing happened on stopped resolving to the derived stance");
	}

	/** History commits forward. A shift dated before one already written is a caller bug (§E5). */
	@Test
	void aBackdatedShiftIsRefused() {
		World world = new World();
		Figure victim = world.mint(0);

		world.shifts.record(victim.id(), new EthicShift(THEFT, SHUN, 240, ROBBED));

		assertThrows(IllegalArgumentException.class, () -> world.shifts.record(victim.id(),
				new EthicShift(THEFT, UNTHINKABLE, 212, ROBBED_AGAIN)));
		assertEquals(1, world.shifts.shifts(victim.id()).size(), "the refused shift landed anyway");
	}

	/**
	 * A pack that drops a trigger does not make history not have happened. The row stays in the
	 * ledger and stops reaching the chain, which is the only pair of answers that keeps both §E6's
	 * "resolution never fails" and §S8's "ledgers do not lose records".
	 */
	@Test
	void aShiftOnAnActNoPackDeclaresIsKeptAndSkipped() {
		EthicShifts shifts = EthicShifts.EMPTY
				.append(new EthicShift(id("duelling"), SHUN, 212, ROBBED))
				.append(new EthicShift(THEFT, id("tolerated_on_tuesdays"), 213, ROBBED))
				.append(new EthicShift(THEFT, UNTHINKABLE, 214, ROBBED_AGAIN));

		assertEquals(3, shifts.size(), "a record was dropped for naming an unloaded token");
		assertEquals(1, shifts.layer(ETHICS).size());
		assertEquals(UNTHINKABLE, shifts.layer(ETHICS).stance(THEFT).orElseThrow().id());
	}

	/** The log is written, read back and still the same log, through the one claim ledger. */
	@Test
	void theLogRoundTripsThroughTheClaimLedger() {
		World world = new World();
		Figure victim = world.mint(0);
		Figure witness = world.mint(1);

		world.shifts.record(victim.id(), new EthicShift(THEFT, SHUN, 212, ROBBED));
		world.shifts.record(witness.id(), new EthicShift(THEFT, UNTHINKABLE, 240, ROBBED_AGAIN));

		ClaimLedgerData reloaded = ClaimLedgerData.CODEC.parse(NbtOps.INSTANCE, world.encodeClaims())
				.getOrThrow();
		EthicShiftLedger after = new EthicShiftLedger(new ClaimLedger(reloaded));

		assertEquals(2, reloaded.size(), "two figures, two accounts, one ledger");
		assertEquals(world.shifts.shifts(victim.id()), after.shifts(victim.id()));
		assertEquals(world.shifts.shifts(witness.id()), after.shifts(witness.id()));
		assertEquals(world.encodeClaims(), encode(reloaded),
				"an unchanged ledger of shifts re-encoded differently");

		// The claim is dated by the shift, not by when it was written down.
		assertEquals(212, after.shifts(victim.id()).entries().getFirst().year());
	}

	/** Nothing appends except {@link EthicShifts#append}, and nothing anywhere takes one away. */
	@Test
	void thereIsNoWayToUnwriteAShift() {
		for (Class<?> type : List.of(EthicShifts.class, EthicShiftLedger.class)) {
			for (Method method : type.getDeclaredMethods()) {
				String name = method.getName().toLowerCase(Locale.ROOT);

				assertFalse(name.contains("remove") || name.contains("clear") || name.contains("delete")
								|| name.contains("erase") || name.contains("set")
								|| name.contains("replace"),
						() -> type.getSimpleName() + "." + method.getName() + " unwrites history; the "
								+ "shift ledger is append-only (§E5)");
			}
		}

		// And a save whose entries are out of order is refused rather than quietly reordered.
		Tag later = entry(new EthicShift(THEFT, SHUN, 240, ROBBED));
		Tag earlier = entry(new EthicShift(TREASON, SHUN, 100, ROBBED));

		assertTrue(EthicShifts.CODEC.parse(NbtOps.INSTANCE,
						NbtOps.INSTANCE.createList(Stream.of(later, earlier))).error().isPresent(),
				"an out-of-order log decoded");
		assertTrue(EthicShifts.CODEC.parse(NbtOps.INSTANCE,
						NbtOps.INSTANCE.createList(Stream.of(earlier, later))).result().isPresent(),
				"a well-ordered log was refused");
	}

	/**
	 * A figure who was rolled at least one outlier stance and none of them on treason, so the merge
	 * has something to merge and the shifted act is genuinely new.
	 */
	private static FigureId someoneWhoDerivesAnOverride() {
		for (int ordinal = 0; ordinal < 10_000; ordinal++) {
			FigureId id = FigureId.of(REGION, ordinal);
			EthicLayer derived = PersonalEthics.derive(ETHICS, id, DWARF, SEED);

			if (!derived.isEmpty() && !derived.covers(TREASON)) {
				return id;
			}
		}

		throw new AssertionError("no figure in ten thousand derives an override");
	}

	/** A complete baseline, since §E3 requires the civ tier to cover every registered trigger. */
	private static EthicLayer baseline() {
		Map<Identifier, Identifier> stances = new LinkedHashMap<>();
		ETHICS.triggers().forEach(trigger -> stances.put(trigger, id("misguided")));
		stances.put(TREASON, PUNISH_CAPITAL);
		return EthicLayer.of(EthicTier.CIV, ETHICS, stances);
	}

	private static EthicShiftLedger reload(World world) {
		return new EthicShiftLedger(new ClaimLedger(ClaimLedgerData.CODEC
				.parse(NbtOps.INSTANCE, world.encodeClaims()).getOrThrow()));
	}

	private static Tag entry(EthicShift shift) {
		return EthicShift.CODEC.encodeStart(NbtOps.INSTANCE, shift).getOrThrow();
	}

	private static Tag encode(ClaimLedgerData data) {
		return ClaimLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}

	/** The two ledgers a shift touches: the one it is written to, and the one it must not touch. */
	private static final class World {
		private final PopulationPoolData pools = new PopulationPoolData();
		private final FigureLedgerData figureData = new FigureLedgerData();
		private final FigureLedger figures;
		private final ClaimLedgerData claimData = new ClaimLedgerData();
		private final ClaimLedger claims = new ClaimLedger(claimData);
		private final EthicShiftLedger shifts = new EthicShiftLedger(claims);

		private World() {
			pools.establish(ORIGIN, 4096);
			pools.credit(ORIGIN, DWARF, 4096);
			figures = new FigureLedger(figureData, new TombstoneLedgerData(),
					new PooledRegionStorage(pools));
		}

		private Figure mint(int ordinal) {
			return new ProfessionMint(figures).professionTaken(ORIGIN, FigureDraft.living(
					FigureId.of(REGION, ordinal), NAME, DWARF, 1102,
					Identifier.withDefaultNamespace("weaponsmith"), Optional.of(ORIGIN), Genome.EMPTY));
		}

		private Tag encodeFigures() {
			return FigureLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, figureData).getOrThrow();
		}

		private Tag encodeClaims() {
			return encode(claimData);
		}
	}
}
