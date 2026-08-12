package com.dwarfcraft.sim.region;

import com.dwarfcraft.sim.random.RandomScope;

import net.minecraft.util.RandomSource;

/**
 * One thing that happens to a region in one year (§S7.3). The unit History is written in.
 *
 * <p>A step is handed the region's scratch buffer, a stream of its own, and the year — and nothing
 * else. In particular it is <em>not</em> told whether the year it is running is being witnessed or
 * caught up on, because there is no such distinction: the pass runs every year the same way and the
 * filter that separates the two applies at commit. A step that could branch on it would make a
 * caught-up century differ from a lived one in kind rather than in resolution, which is the whole
 * thing §S7.2 rules out.
 *
 * <p>Steps run on a worker thread inside {@link AnnualPass}. The same rule as the rest of §S4.5
 * applies and the signature is the enforcement: what a step can reach is a thread-confined buffer
 * and a stream, so no lock is needed and the year is a pure function of its inputs. A step that
 * needs a global fact reads the immutable {@link com.dwarfcraft.sim.skeleton.Skeleton} through the
 * buffer's own view of it, never a ledger and never a level.
 *
 * <p>{@link #name()} is a provenance tag, not a label: it names the step's random stream inside the
 * year (§S5.3). It must be stable forever — changing it re-rolls that step in every save — and
 * unique within a pass, which {@link AnnualPass} checks.
 */
public interface AnnualStep {
	/**
	 * This step's stable stream name. Becomes a {@link RandomScope} tag, so it may not contain a
	 * slash.
	 */
	String name();

	/**
	 * Runs this step for {@code year}, writing whatever it produced into {@code region}.
	 *
	 * <p>{@code random} belongs to this step in this year and to nothing else. Draws taken here
	 * cannot shift another step's stream, another year's, or the region's, so a step that starts
	 * rolling one more number does not re-roll the rest of history.
	 */
	void run(RegionScratch region, RandomSource random, int year);

	/**
	 * The same year, for a step that addresses sub-streams of its own rather than drawing from one.
	 *
	 * <p>{@link AnnualPass} calls this, and it delegates to the {@link RandomSource} form so that a
	 * step which just needs numbers implements one method and sees no scope. A step that runs a
	 * machine underneath it — the annual cycle is one (§A1) — overrides this instead, because its
	 * children must address their own streams by name (§S5.3) rather than share the one stream this
	 * step would otherwise have had.
	 *
	 * <p>Overriding is not an escape hatch from the addressing rule; it is the rule one level down.
	 * The scope handed over is already this step's own, so anything pushed onto it stays inside
	 * {@code region / year / step} and cannot perturb a sibling.
	 */
	default void run(RegionScratch region, RandomScope stream, int year) {
		run(region, stream.random(), year);
	}
}
