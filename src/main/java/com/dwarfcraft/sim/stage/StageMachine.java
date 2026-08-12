package com.dwarfcraft.sim.stage;

import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.worklist.WorkListScope;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * The annual machine: one ordered stage list, invoked as {@code runYear(scope, year)} (§A1, §A4).
 *
 * <p><b>One machine, two scopes.</b> Global history and a region catching up run this same list.
 * Two machines were rejected because aging is aging whether the figure is a king or a farmer, and
 * two implementations drift until figures behave differently depending on tier — the exact
 * incoherence the two-tier design exists to hide.
 *
 * <p><b>The year is a parameter, never a global (§A2).</b> It is passed to {@link #runYear} and
 * reaches stages through {@link StageContext#year()}. Nothing in this package can reach a world
 * clock: there is no server, no level and no calendar here, and a source scan over the package
 * keeps it that way. A region catching up from year 40 while global history sits at year 300 must
 * run its stages at 40, and the failure if it does not is silent — every record it writes is dated
 * two and a half centuries wrong.
 *
 * <p><b>The year increments last (§A4.2).</b> DF increments mid-cycle, so its last four stages
 * belong to the following year while the first twelve belong to the previous one. Here the
 * year-advance stage closes the pass, so every stage in one pass stamps the same year. The machine
 * refuses a pass that did not reach it.
 *
 * <p><b>Streams are addressed, not allocated.</b> Each stage draws from a child of the pass's scope
 * named for the stage, so a stage's stream is a pure function of {@code scope / year / stage} and
 * adding a stage — or making one draw more — cannot re-roll any other (§S5.3).
 *
 * <p>Immutable once built. Wiring errors — a duplicate name, a phase out of order, a missing
 * year-advance — are refused at construction, which is the last moment before a machine that is
 * wrong in one of those ways starts writing history.
 */
public final class StageMachine {
	private final List<Stage> stages;

	private StageMachine(List<Stage> stages) {
		Set<String> names = new HashSet<>();
		StagePhase phase = null;
		boolean advances = false;

		for (Stage stage : stages) {
			Objects.requireNonNull(stage, "stage");

			if (!names.add(stage.name())) {
				// Same name, same scope path, same stream: the two stages would draw the same
				// numbers in the same year, which reads as a correlation in the world rather than
				// as a bug in the machine.
				throw new IllegalArgumentException("two stages are both named '" + stage.name()
						+ "'; stage names are stream names and must be unique within a machine");
			}

			if (phase != null && stage.phase().compareTo(phase) < 0) {
				throw new IllegalArgumentException("stage '" + stage.name() + "' is in phase "
						+ stage.phase() + " but follows a " + phase + " stage; the phases of a year "
						+ "run in order (§A4)");
			}

			phase = stage.phase();
			advances |= stage instanceof AdvanceYearStage;
		}

		if (!advances) {
			throw new IllegalArgumentException("no stage closes the year; a pass that never advances "
					+ "it leaves the scope owing the year it has just run (§A4.2)");
		}

		this.stages = List.copyOf(stages);
	}

	public static StageMachine of(Stage... stages) {
		return new StageMachine(List.of(stages));
	}

	public static StageMachine of(List<Stage> stages) {
		return new StageMachine(stages);
	}

	/** The stages this machine runs, in the order it runs them. */
	public List<Stage> stages() {
		return stages;
	}

	/**
	 * Runs one year of history for {@code scope}.
	 *
	 * <p>{@code yearStream} is the caller's stream for this scope <em>and this year</em>: the
	 * machine pushes a child per stage under it and nothing else, so a driver that already addresses
	 * years — a region's catch-up loop does — does not address them twice.
	 *
	 * <p>A stage that throws fails the pass. A broken year surfaces rather than becoming a quiet gap
	 * in the record, which is the one outcome that cannot be distinguished later from a quiet year.
	 */
	public PassReport runYear(WorkListScope scope, int year, RandomScope yearStream) {
		Objects.requireNonNull(scope, "scope");
		Objects.requireNonNull(yearStream, "yearStream");

		YearLists lists = new YearLists();
		StageContext context = new StageContext(scope, year, lists, yearStream.random());
		List<String> ran = new ArrayList<>();
		List<String> skipped = new ArrayList<>();

		for (Stage stage : stages) {
			if (!stage.cadence().isDue(year)) {
				skipped.add(stage.name());
				continue;
			}

			try (RandomScope stageStream = yearStream.push("stage:" + stage.name())) {
				context.stream(stageStream.random());
				stage.run(context);
			}

			ran.add(stage.name());
		}

		if (!context.yearAdvanced()) {
			throw new IllegalStateException("year " + year + " ran for " + scope.name()
					+ " without being advanced; the year-advance stage was skipped, and the scope "
					+ "still owes a year it has already lived (§A4.2)");
		}

		return new PassReport(scope.name(), year, List.copyOf(ran), List.copyOf(skipped));
	}

	@Override
	public String toString() {
		List<String> names = new ArrayList<>(stages.size());

		for (Stage stage : stages) {
			names.add(stage.name());
		}

		return "StageMachine" + names;
	}

	/**
	 * What one pass did: the year every stage in it stamped, and which stages ran or were skipped
	 * by their cadence (§A4.3).
	 *
	 * <p>For legibility, not for control flow. A pass that ran is a pass whose year closed, and
	 * nothing downstream branches on this — but a stage silently not running is otherwise
	 * indistinguishable from a stage that ran and found nothing to do.
	 */
	public record PassReport(String scope, int year, List<String> ran, List<String> skipped) {
		public PassReport {
			Objects.requireNonNull(scope, "scope");
			ran = List.copyOf(ran);
			skipped = List.copyOf(skipped);
		}

		@Override
		public String toString() {
			return "PassReport[" + scope + ", year " + year + ", ran " + ran.size()
					+ (skipped.isEmpty() ? "" : ", skipped " + skipped) + "]";
		}
	}
}
