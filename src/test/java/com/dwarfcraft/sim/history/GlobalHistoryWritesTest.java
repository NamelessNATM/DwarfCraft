package com.dwarfcraft.sim.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.actor.ActorRoster;
import com.dwarfcraft.sim.harness.TestRaces;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.stage.AnnualCycle;
import com.dwarfcraft.sim.stage.Stage;
import com.dwarfcraft.sim.stage.StageContext;
import com.dwarfcraft.sim.stage.StageMachine;
import com.dwarfcraft.sim.stage.StagePhase;
import com.dwarfcraft.sim.time.WorldAge;
import com.dwarfcraft.sim.worklist.WorkListScope;
import com.dwarfcraft.sim.region.RegionPos;

import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * §A8: the global pass can write world-scale state, not only read it.
 *
 * <p>The read half is {@link DatedWorldStateTest}'s. This is the other one: a stage running at
 * global scope ends a reign, the next year of the same run sees the successor, and the world that
 * reopens has both. Before the scope handed out a handle it could only ever hand out the state as it
 * stood when the scope was built, which made every one of those three sentences false in a way
 * nothing failed on.
 */
class GlobalHistoryWritesTest {
	private static final long SEED = 0x0FED_CBA9_8765_4321L;
	private static final RegionId REGION = RegionId.of(SEED, 0, 0);
	private static final CivId MOUNTAINHOME = CivId.of(SEED, 0);

	private static final Name NAME = new Name(id("dwarvish"), id("person"),
			List.of(new Name.Part(id("iron"), id("noun"))));

	/** Kings die every {@code REIGN_LENGTH} years, which is the only thing this succession models. */
	private static final int REIGN_LENGTH = 3;
	private static final int YEARS = 20;

	/** The first king accedes in year 1, so the last one is the one ruling in the final year. */
	private static final int KINGS = (YEARS - 1) / REIGN_LENGTH + 1;

	/**
	 * <b>The done criterion.</b> A pre-history whose stages depose kings leaves a line of succession
	 * on disk: each year saw what the year before it wrote, and the record was marked dirty for the
	 * save rather than lost with the scope.
	 */
	@Test
	void aGlobalStageCanEndAReignAndTheWorldKeepsIt() {
		WorldHistoryData data = founded();
		Succession succession = runPreHistory(data.chronicle(), YEARS);

		List<Reign> line = data.history().lineOf(MOUNTAINHOME);

		assertEquals(KINGS, line.size(),
			"a twenty-year founding at three years a king left " + line.size() + " reigns");
		assertTrue(data.isDirty(), "the reigns were written but the record was never marked for saving");

		// Every king but the last has an end, and the next one acceded in the year it fell: a line,
		// not a pile of accessions that happen not to overlap.
		for (int i = 0; i < line.size() - 1; i++) {
			assertEquals(line.get(i).span().until().orElseThrow(), line.get(i + 1).span().from(),
				"reign " + i + " and its successor do not meet");
		}

		// And the run itself agreed at the time, which is the part a captured snapshot got wrong.
		assertEquals(succession.rulersSeen, line.stream().map(Reign::ruler).toList(),
			"the pass resolved a different line than the one it left behind");
	}

	/**
	 * Each year sees the world as of that year. The founding year's snapshot is not what year 19 is
	 * handed — the rulers it resolved are the ones the years before it acceded.
	 */
	@Test
	void eachYearSeesWhatTheYearsBeforeItWrote() {
		Succession succession = runPreHistory(founded().chronicle(), YEARS);

		for (int year = 1; year <= YEARS; year++) {
			FigureId expected = king((year - 1) / REIGN_LENGTH);

			assertEquals(Optional.of(expected), Optional.ofNullable(succession.ruledIn.get(year)),
				"year " + year + " resolved the wrong ruler; a scope that captured its history at "
						+ "founding would answer " + king(0).display() + " for every one of them");
		}
	}

	/** And it survives the save, because a founding that is not on disk did not happen (§A8.1). */
	@Test
	void theSuccessionSurvivesASave() {
		WorldHistoryData data = founded();
		runPreHistory(data.chronicle(), YEARS);

		WorldHistoryData loaded = WorldHistoryData.CODEC
				.parse(NbtOps.INSTANCE,
					WorldHistoryData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow())
				.getOrThrow();

		assertEquals(data.history(), loaded.history());
		assertEquals(Optional.of(king(0)), loaded.history().rulerOf(MOUNTAINHOME, 1).map(Reign::ruler));
		assertEquals(Optional.of(king(KINGS - 1)),
			loaded.history().rulerOf(MOUNTAINHOME, YEARS).map(Reign::ruler));
	}

	/**
	 * A scope that never declared a chronicle says so when something writes to it, rather than
	 * accepting the reign and dropping it.
	 */
	@Test
	void aScopeWithNoHistoryRefusesTheWriteInsteadOfLosingIt() {
		Chronicle none = new WorkListScope() {
			@Override
			public String name() {
				return "region:0,0";
			}
		}.history();

		assertTrue(none.state().isEmpty());
		assertThrows(UnsupportedOperationException.class,
			() -> none.record(Reign.acceded(MOUNTAINHOME, king(0), 1)));
	}

	/** What the pass resolved while it ran, so its answers can be checked against what it left. */
	private record Succession(List<FigureId> rulersSeen, Map<Integer, FigureId> ruledIn) {
	}

	/**
	 * Runs {@code years} of the shipped machine over global scope with one extra stage: a succession
	 * that ends the standing reign every {@link #REIGN_LENGTH} years and accedes the next king.
	 *
	 * <p>The shipped {@link com.dwarfcraft.sim.stage.ValidateStage} runs after it every year, so the
	 * spans this writes are checked against the civilization's by the same pass that wrote them.
	 */
	private static Succession runPreHistory(Chronicle chronicle, int years) {
		List<FigureId> rulersSeen = new ArrayList<>();
		Map<Integer, FigureId> ruledIn = new LinkedHashMap<>();

		Stage succession = new Stage() {
			@Override
			public String name() {
				return "succession";
			}

			@Override
			public StagePhase phase() {
				return StagePhase.STEP;
			}

			@Override
			public void run(StageContext context) {
				Chronicle history = context.scope().history();
				int year = context.year();
				Optional<Reign> standing = history.state().rulerOf(MOUNTAINHOME, year);

				if (standing.isEmpty()) {
					accede(history, year);
				} else if (year - standing.get().span().from() >= REIGN_LENGTH) {
					history.record(standing.get().ended(year));
					accede(history, year);
				}

				FigureId ruler = history.state().rulerOf(MOUNTAINHOME, year).orElseThrow().ruler();
				ruledIn.put(year, ruler);
			}

			private void accede(Chronicle history, int year) {
				FigureId heir = king(rulersSeen.size());
				rulersSeen.add(heir);
				history.record(Reign.acceded(MOUNTAINHOME, heir, year));
			}
		};

		List<Stage> stages = new ArrayList<>();
		boolean placed = false;

		for (Stage stage : AnnualCycle.machine().stages()) {
			if (!placed && stage.phase() == StagePhase.STEP) {
				stages.add(succession);
				placed = true;
			}

			stages.add(stage);
		}

		WorkListScope scope = PreHistory.worldScope(chronicle, ActorRoster.EMPTY);

		try (RandomScope worldStream = RandomScope.root(SEED, scope.name())) {
			PreHistory.run(StageMachine.of(stages), scope, new WorldAge(years), worldStream);
		}

		return new Succession(List.copyOf(rulersSeen), ruledIn);
	}

	/** A world with one civilization and no rulers yet: what the founding runs over. */
	private static WorldHistoryData founded() {
		WorldHistoryData data = new WorldHistoryData();
		data.update(WorldHistory.EMPTY.with(Civilization.founded(MOUNTAINHOME, TestRaces.MOUNTAIN,
				TestRaces.DWARF, NAME, new RegionPos(0, 0), 0)));
		data.setDirty(false);
		return data;
	}

	private static FigureId king(int ordinal) {
		return FigureId.of(REGION, ordinal);
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
