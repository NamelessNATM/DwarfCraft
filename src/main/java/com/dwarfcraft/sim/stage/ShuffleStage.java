package com.dwarfcraft.sim.stage;

/**
 * Shuffles every work-list built this year (§A4 stage 3, §A5).
 *
 * <p>A stable order is systematically biased: whoever sits early always acts first, always gets
 * first pick of mates, targets and opportunities. Over three hundred years that compounds into
 * low-ordinal figures quietly dominating history — a bias nobody put there and nobody can see.
 *
 * <p>Shuffling inside the stage's own seeded stream gives determinism <em>and</em> fairness. A
 * stable sweep in id order gives only the first, which is why this supersedes any suggestion of
 * sweeping figures in {@code FigureId} order.
 */
public final class ShuffleStage implements Stage {
	public static final String NAME = "shuffle";

	@Override
	public String name() {
		return NAME;
	}

	@Override
	public StagePhase phase() {
		return StagePhase.BUILD;
	}

	@Override
	public void run(StageContext context) {
		context.lists().shuffleAll(context.random());
	}
}
