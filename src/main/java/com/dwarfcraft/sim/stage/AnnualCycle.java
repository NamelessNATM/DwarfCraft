package com.dwarfcraft.sim.stage;

import com.dwarfcraft.sim.actor.ActorListProducer;
import com.dwarfcraft.sim.history.CivListProducer;
import com.dwarfcraft.sim.marriage.SingleListProducer;
import com.dwarfcraft.sim.site.GovernmentListProducer;
import com.dwarfcraft.sim.worklist.ResidentListProducer;
import com.dwarfcraft.sim.worklist.ScribeListProducer;
import com.dwarfcraft.sim.worklist.SiteListProducer;
import com.dwarfcraft.sim.worklist.WorkListConsumer;
import com.dwarfcraft.sim.worklist.WorkListKey;
import com.dwarfcraft.sim.worklist.WorkListKeys;
import com.dwarfcraft.sim.worklist.WorkListRegistry;

import java.util.List;
import java.util.Objects;

/**
 * The shipped annual cycle: sixteen stages in five phases (§A4), and the work-list registry they
 * run over (§A3).
 *
 * <p>Eleven of them are DF's seventeen minus what dissolves (§A9) — event pruning, which has no
 * input here because nothing is culled; stage 0, which is a no-op there; and the mid-cycle year
 * increment, which moved to the end (§A4.2). The twelfth is composition (§2.4), which DF does inside
 * its per-site step and which is separated here because what bounds it is who is eligible to write,
 * which is a fact about an author rather than about a site. Then marriage's two phases (§3.1) — the proposal, and the finalisation that honours
 * what an earlier one promised. They are separate stages from the per-site step and from each other
 * for the reason the phases are two: what makes a match a promise rather than a marriage is that a
 * whole year of the cycle runs between them. The fifteenth is widowhood (§3.4), which is DF's
 * family-tree work reduced to the one part marriage cannot do without: ending. It sits with the
 * deaths and not with the marriages, because what it reads is who died. The sixteenth is the site
 * sweep (§4), which turns a per-site quota into booked conceptions — a stage of its own rather than
 * part of the per-site step, because what it steps is a pool of couples and the per-site step has a
 * site.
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
				.produce(ScribeListProducer.INSTANCE)
				.produce(SingleListProducer.INSTANCE)
				.produce(ResidentListProducer.INSTANCE);

		for (ActorListProducer producer : ActorListProducer.standard()) {
			builder.produce(producer);
		}

		// Registered after every producer that already existed, for the reason the consumers below
		// are appended rather than inserted (§S7.7): a list nothing had is a list nothing can have
		// moved, and this one is built and shuffled last.
		builder.produce(GovernmentListProducer.INSTANCE);

		return builder
				.consume(WorkListConsumer.of(ValidateStage.NAME, WorkListKeys.CIV, WorkListKeys.SITE,
						WorkListKeys.BEAST, WorkListKeys.CIV_ACTOR, WorkListKeys.PLOTTER))
				.consume(WorkListConsumer.of(QuotaTopUpStage.NAME,
						QuotaTopUpStage.counts().toArray(WorkListKey<?>[]::new)))

				// A second consumer of the civ list, which the validator already declares above — so
				// the succession pass arrives at the head of the per-civ step without moving any
				// list's place in the build order or the shuffle (§S7.7).
				.consume(WorkListConsumer.of(PerCivStage.NAME,
						PerCivStage.consumes().toArray(WorkListKey<?>[]::new)))

				.consume(WorkListConsumer.of(PerSiteStage.NAME,
						PerSiteStage.consumes().toArray(WorkListKey<?>[]::new)))
				.consume(WorkListConsumer.of(CompositionStage.NAME,
						CompositionStage.consumes().toArray(WorkListKey<?>[]::new)))
				.consume(WorkListConsumer.of(ActorStepStage.NAME,
						ActorStepStage.consumes().toArray(WorkListKey<?>[]::new)))

				// Registered last, which is what keeps adding it additive (§S7.7): registration order
				// is build order is the order the shuffle draws in, so a list appended here is
				// shuffled after every list that already existed and none of their permutations move.
				.consume(WorkListConsumer.of(ProposalStage.NAME,
						ProposalStage.consumes().toArray(WorkListKey<?>[]::new)))

				// After it, and reading a list it already consumes: a second consumer of a list that
				// is already built adds nothing to the build order, so the finalisation arrives
				// without moving any list's place in the shuffle either (§S7.7).
				.consume(WorkListConsumer.of(FinalisationStage.NAME,
						FinalisationStage.consumes().toArray(WorkListKey<?>[]::new)))

				// And after them, reading one list that is already built and one that is new. The
				// new list is registered last for the reason the proposal's were (§S7.7): build
				// order is the order the shuffle draws in, so a list appended here is shuffled after
				// every list that already existed and none of their permutations move.
				.consume(WorkListConsumer.of(BirthSweepStage.NAME,
						BirthSweepStage.consumes().toArray(WorkListKey<?>[]::new)))

				// And the two hops after it, both reading the one list the sweep already built. A
				// second and third consumer of a list that exists adds nothing to the build order, so
				// the drains arrive without moving any list's place in the shuffle (§S7.7).
				.consume(WorkListConsumer.of(ConceptionStage.NAME,
						ConceptionStage.consumes().toArray(WorkListKey<?>[]::new)))
				.consume(WorkListConsumer.of(BirthStage.NAME,
						BirthStage.consumes().toArray(WorkListKey<?>[]::new)))

				// And the close's second reader of the civ list, which the validator already builds.
				// A consumer of a list that exists adds nothing to the build order, so dissolution
				// arrives without moving any list's place in the shuffle either (§S7.7).
				.consume(WorkListConsumer.of(DissolutionStage.NAME,
						DissolutionStage.consumes().toArray(WorkListKey<?>[]::new)))

				// And last of all, the one new list this entry declares. Registered here for the
				// reason every list before it was: consumer registration order is build order is the
				// order the shuffle draws in, so a list appended at the end is shuffled after every
				// list that already existed and none of their permutations move (§S7.7).
				.consume(WorkListConsumer.of(PerGovernmentStage.NAME,
						PerGovernmentStage.consumes().toArray(WorkListKey<?>[]::new)))
				.build();
	}

	/** The stage list, in order, over {@code registry}. */
	public static StageMachine machine(WorkListRegistry registry) {
		Objects.requireNonNull(registry, "registry");

		return StageMachine.of(
				// Build (§A4 1–3)
				// The government list is named last, which is what keeps adding it additive: a build
				// stage walks the registry's consumption order and keeps only the keys it was named
				// (§A3), so a key appended here is built after every list that already existed and
				// none of their permutations move in the shuffle below (§S7.7).
				new BuildListsStage("build_entity_lists", registry,
						List.<WorkListKey<?>>of(WorkListKeys.CIV, WorkListKeys.SITE,
								WorkListKeys.RELIGION, WorkListKeys.GOVERNMENT)),
				new BuildListsStage("build_actor_lists", registry,
						List.<WorkListKey<?>>of(WorkListKeys.BEAST, WorkListKeys.CIV_ACTOR,
								WorkListKeys.PLOTTER, WorkListKeys.SCRIBE, WorkListKeys.SINGLE,
								WorkListKeys.RESIDENT)),
				new ShuffleStage(),

				// Maintain (§A4 4, §A6)
				new QuotaTopUpStage(),

				// Step (§A4 5–8)

				// The succession pass at the head of the per-civ step, which is what makes a seat
				// vacated by last year's deaths fill this year and no earlier (§5, §60.2). The stage
				// keeps the name the no-op held, so no existing world's streams move (§S5.3); the
				// economy sweep is still absent, below it rather than instead of it.
				new PerCivStage(),

				// The same body over the other kind of entity that declares offices, directly after
				// the civilizations whose promotions can open one of its seats (§S3.5).
				new PerGovernmentStage(),

				new PerSiteStage(),

				// After the sites have copied, so a work composed this year is copyable from next
				// year rather than in the same one. Order does not affect randomness — streams are
				// addressed by stage name (§S5.3) — so this is a statement about how fast a new work
				// can become famous, and one year is the smallest honest answer.
				new CompositionStage(),

				// After the per-site step and before the actor step, which is where DF's marriage
				// scheduling sits relative to both. Order does not affect randomness — streams are
				// addressed by stage name (§S5.3) — so what this says is only that a match is made
				// against the year's sites before the year's actors go and do anything.
				new ProposalStage(),

				// After the proposal, and that order is load-bearing in one direction only. The
				// drain is the only thing in the cycle that writes a spouse link, and the pool both
				// stages read was built in the build phase (§A3) — so a drain running first would
				// hand the proposal a list of singles it had just married, and every year would
				// promise people who were no longer available. Running second, it reads a pool
				// nothing has invalidated, and the rows it drains are last year's, which the
				// proposal above cannot have touched: a match is due the year after it is made.
				new FinalisationStage(),

				// After both marriage phases, and that order is what makes a marriage able to
				// produce children in the year it is made rather than the year after. It reads the
				// spouse links the drain has just written, and nothing it does can affect either
				// phase — it writes no link, and a booking reserves nobody (§4.3).
				new BirthSweepStage(),

				// The second and third of §4.3's three hops, in that order and after the sweep. The
				// ordering is load-bearing in one direction only, and it is not the one it looks
				// like: a row is due the year after the pass that made it, so this year's sweep
				// cannot feed this year's conception and this year's conception cannot feed this
				// year's birth whatever order they run in. What the order does buy is that a child
				// born this year is on next year's lists having been born before the deaths, not
				// after — so a mother who dies in the year she gives birth still gives birth.
				new ConceptionStage(),
				new BirthStage(),

				new DeferredStage("per_religion", StagePhase.STEP, "religions"),
				new ActorStepStage(),

				// Universal (§A4 9, §A7)
				new AgingAndDeathStage(),

				// Directly after the deaths it reads, so a spouse who dies in year 40 leaves a widow
				// in year 40 (§3.4). It consumes no list and draws no numbers, so its arrival moves
				// nothing above it in either the build order or the streams.
				new WidowhoodStage(),

				// Close (§A4 10–11)

				// First in the close, and after the deaths it reads: a civilization whose last member
				// died this year is over this year (§S3.6.1). Before the validator, so the year is
				// checked against the record the dissolution wrote rather than the one it replaced.
				// It draws no numbers, so its arrival moves nothing above it in either the build order
				// or the streams.
				new DissolutionStage(),

				new ValidateStage(),
				new AdvanceYearStage());
	}

	/** The shipped machine over the shipped registry. */
	public static StageMachine machine() {
		return machine(registry());
	}
}
