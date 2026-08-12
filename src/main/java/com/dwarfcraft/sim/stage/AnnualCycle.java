package com.dwarfcraft.sim.stage;

import com.dwarfcraft.sim.actor.ActorListProducer;
import com.dwarfcraft.sim.history.CivListProducer;
import com.dwarfcraft.sim.worklist.ScribeListProducer;
import com.dwarfcraft.sim.worklist.SiteListProducer;
import com.dwarfcraft.sim.worklist.WorkListConsumer;
import com.dwarfcraft.sim.worklist.WorkListKey;
import com.dwarfcraft.sim.worklist.WorkListKeys;
import com.dwarfcraft.sim.worklist.WorkListRegistry;

import java.util.List;
import java.util.Objects;

/**
 * The shipped annual cycle: twelve stages in five phases (§A4), and the work-list registry they run
 * over (§A3).
 *
 * <p>Eleven of them are DF's seventeen minus what dissolves (§A9) — event pruning, which has no
 * input here because nothing is culled; stage 0, which is a no-op there; and the mid-cycle year
 * increment, which moved to the end (§A4.2). The twelfth is composition (§2.4), which DF does inside
 * its per-site step and which is separated here because the cap that bounds it is per author rather
 * than per site.
 *
 * <p>Inserting it changed nothing above it: streams are addressed by stage name and not by position
 * (§S5.3), so the years of an existing world draw exactly what they drew before for every stage
 * except the new one. That property is why §A4.1 declares empty slots rather than omitting them,
 * and it is what makes adding a system to the cycle additive.
 *
 * <p><b>Two of the eleven are declared no-ops today</b> — the economy sweep and the religion step.
 * That is §A4.1 rather than an unfinished machine: each is a system of its own, and its slot exists
 * now so that inserting it later changes no ordering — and therefore no random stream — above it.
 *
 * <p><b>Deferred stages consume nothing.</b> A list is built when something reads it (§A3), so a
 * no-op declaring itself a consumer would have the machine rebuild a list every year of every
 * catch-up for a stage that does nothing with it. The consumption arrives with the content.
 */
public final class AnnualCycle {
	private AnnualCycle() {
	}

	/**
	 * The registry the shipped stages run over: the producers that exist, and the consumers that
	 * actually read something.
	 *
	 * <p>{@code religion} has no producer in this build and so nothing may consume it yet — the first
	 * religion system registers both halves and touches nothing here. {@code civ} was in that
	 * position until §A8 gave the world civilizations to list.
	 */
	public static WorkListRegistry registry() {
		WorkListRegistry.Builder builder = WorkListRegistry.builder()
				.produce(SiteListProducer.INSTANCE)
				.produce(CivListProducer.INSTANCE)
				.produce(ScribeListProducer.INSTANCE);

		for (ActorListProducer producer : ActorListProducer.standard()) {
			builder.produce(producer);
		}

		return builder
				.consume(WorkListConsumer.of(ValidateStage.NAME, WorkListKeys.CIV, WorkListKeys.SITE,
						WorkListKeys.BEAST, WorkListKeys.CIV_ACTOR, WorkListKeys.PLOTTER))
				.consume(WorkListConsumer.of(QuotaTopUpStage.NAME,
						QuotaTopUpStage.counts().toArray(WorkListKey<?>[]::new)))
				.consume(WorkListConsumer.of(PerSiteStage.NAME,
						PerSiteStage.consumes().toArray(WorkListKey<?>[]::new)))
				.consume(WorkListConsumer.of(CompositionStage.NAME,
						CompositionStage.consumes().toArray(WorkListKey<?>[]::new)))
				.consume(WorkListConsumer.of(ActorStepStage.NAME,
						ActorStepStage.consumes().toArray(WorkListKey<?>[]::new)))
				.build();
	}

	/** The stage list, in order, over {@code registry}. */
	public static StageMachine machine(WorkListRegistry registry) {
		Objects.requireNonNull(registry, "registry");

		return StageMachine.of(
				// Build (§A4 1–3)
				new BuildListsStage("build_entity_lists", registry,
						List.<WorkListKey<?>>of(WorkListKeys.CIV, WorkListKeys.SITE,
								WorkListKeys.RELIGION)),
				new BuildListsStage("build_actor_lists", registry,
						List.<WorkListKey<?>>of(WorkListKeys.BEAST, WorkListKeys.CIV_ACTOR,
								WorkListKeys.PLOTTER, WorkListKeys.SCRIBE)),
				new ShuffleStage(),

				// Maintain (§A4 4, §A6)
				new QuotaTopUpStage(),

				// Step (§A4 5–8)
				new DeferredStage("per_civ", StagePhase.STEP, "the economy sweep (§A9)"),
				new PerSiteStage(),

				// After the sites have copied, so a work composed this year is copyable from next
				// year rather than in the same one. Order does not affect randomness — streams are
				// addressed by stage name (§S5.3) — so this is a statement about how fast a new work
				// can become famous, and one year is the smallest honest answer.
				new CompositionStage(),

				new DeferredStage("per_religion", StagePhase.STEP, "religions"),
				new ActorStepStage(),

				// Universal (§A4 9, §A7)
				new AgingAndDeathStage(),

				// Close (§A4 10–11)
				new ValidateStage(),
				new AdvanceYearStage());
	}

	/** The shipped machine over the shipped registry. */
	public static StageMachine machine() {
		return machine(registry());
	}
}
