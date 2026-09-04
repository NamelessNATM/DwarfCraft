package com.dwarfcraft.sim.worklist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.actor.ActorCategories;
import com.dwarfcraft.sim.actor.ActorListProducer;
import com.dwarfcraft.sim.actor.ActorRoster;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * §A3: stages consume named lists, the lists are a registry, and membership is derived at rebuild
 * time from durable state rather than assigned when a figure is minted.
 */
class WorkListRegistryTest {
	private static final RegionId REGION = RegionId.of(0x1234_5678_9ABC_DEF0L, 3, -2);

	private static final FigureId ANSWERER = FigureId.of(REGION, 0);
	private static final FigureId SCHEMER = FigureId.of(REGION, 1);
	private static final FigureId BYSTANDER = FigureId.of(REGION, 2);

	private static final SiteId HOLD = SiteId.of(REGION, 0);

	/**
	 * The A1 done condition. A figure whose category changes appears on the new list and not on the
	 * old one at the next rebuild, and nothing called a removal — the old list was not edited, it
	 * was replaced by one derived from the state that changed.
	 */
	@Test
	void aFigureWhoseCategoryChangesMovesListsOnTheNextRebuild() {
		WorkListRegistry registry = actorRegistry();

		ActorRoster before = ActorRoster.EMPTY
				.with(ANSWERER, ActorCategories.CIV_ACTOR, 40)
				.with(SCHEMER, ActorCategories.PLOTTER, 40);

		WorkListSnapshot year40 = registry.rebuild(scope(before), 40);

		assertEquals(List.of(ANSWERER), year40.get(WorkListKeys.CIV_ACTOR).members());
		assertTrue(year40.get(WorkListKeys.BEAST).isEmpty());

		// The night-creature promotion: one write to the durable state, no list touched.
		ActorRoster after = before.with(ANSWERER, ActorCategories.BEAST, 41);

		WorkListSnapshot year41 = registry.rebuild(scope(after), 41);

		assertEquals(List.of(ANSWERER), year41.get(WorkListKeys.BEAST).members());
		assertTrue(year41.get(WorkListKeys.CIV_ACTOR).isEmpty(),
			"the figure is still on civ_actor; membership was remembered rather than derived");
		assertEquals(List.of(SCHEMER), year41.get(WorkListKeys.PLOTTER).members(),
			"promoting one figure disturbed a list they were never on");
	}

	/** And last year's snapshot is last year's: rebuilding does not edit what a stage still holds. */
	@Test
	void aBuiltListIsNotChangedByALaterPromotion() {
		WorkListRegistry registry = actorRegistry();
		ActorRoster before = ActorRoster.EMPTY.with(ANSWERER, ActorCategories.CIV_ACTOR, 40);

		WorkList<FigureId> civActors = registry.rebuild(scope(before), 40).get(WorkListKeys.CIV_ACTOR);

		registry.rebuild(scope(before.with(ANSWERER, ActorCategories.BEAST, 41)), 41);

		assertEquals(List.of(ANSWERER), civActors.members());
	}

	/**
	 * §A2: the year is a parameter. A region catching up in year 40 must not see a promotion that
	 * global history will not make for another two and a half centuries.
	 */
	@Test
	void aStandingThatHasNotBegunYetIsOnNoList() {
		WorkListRegistry registry = actorRegistry();
		ActorRoster roster = ActorRoster.EMPTY.with(ANSWERER, ActorCategories.BEAST, 300);

		assertTrue(registry.rebuild(scope(roster), 40).get(WorkListKeys.BEAST).isEmpty());
		assertEquals(List.of(ANSWERER), registry.rebuild(scope(roster), 300)
				.get(WorkListKeys.BEAST).members());
	}

	/** Scope affects construction and stops there (§A1): a standing outside scope is not in scope. */
	@Test
	void anActorTheScopeCannotSeeIsOnNoList() {
		WorkListRegistry registry = actorRegistry();
		FigureId elsewhere = FigureId.of(RegionId.of(1L, 40, 40), 0);

		ActorRoster roster = ActorRoster.EMPTY.with(elsewhere, ActorCategories.BEAST, 10);

		assertTrue(registry.rebuild(scope(roster), 40).get(WorkListKeys.BEAST).isEmpty());
	}

	/** A figure nothing ever promoted is on no actor list at all — absence is the common case. */
	@Test
	void mostFiguresAreOnNoList() {
		WorkListSnapshot snapshot = actorRegistry().rebuild(scope(ActorRoster.EMPTY), 40);

		for (Identifier id : snapshot.built()) {
			assertTrue(snapshot.get(WorkListKeys.byId(id).orElseThrow()).isEmpty());
		}

		assertFalse(snapshot.built().isEmpty(), "the rebuild built nothing at all");
	}

	/** §A3: adding a list, or a consumer for one, touches nothing that already runs. */
	@Test
	void addingAListDoesNotChangeTheOnesAlreadyThere() {
		ActorRoster roster = ActorRoster.EMPTY.with(SCHEMER, ActorCategories.PLOTTER, 10);

		WorkListSnapshot before = actorRegistry().rebuild(scope(roster), 40);

		WorkListRegistry widened = actorBuilder()
				.produce(SiteListProducer.INSTANCE)
				.consume(WorkListConsumer.of("per-site step", WorkListKeys.SITE))
				.build();

		WorkListSnapshot after = widened.rebuild(scope(roster), 40);

		assertEquals(List.of(HOLD), after.get(WorkListKeys.SITE).members());

		for (Identifier id : before.built()) {
			WorkListKey<?> key = WorkListKeys.byId(id).orElseThrow();
			assertEquals(before.get(key).members(), after.get(key).members(),
				"adding the site list changed " + key);
		}
	}

	/** A list nobody reads is not built, and asking for it says so rather than answering empty. */
	@Test
	void aListNobodyConsumesIsNotBuilt() {
		WorkListRegistry registry = WorkListRegistry.builder()
				.produce(SiteListProducer.INSTANCE)
				.build();

		WorkListSnapshot snapshot = registry.rebuild(scope(ActorRoster.EMPTY), 40);

		assertTrue(snapshot.built().isEmpty());
		assertFalse(snapshot.has(WorkListKeys.SITE));
		assertThrows(IllegalArgumentException.class, () -> snapshot.get(WorkListKeys.SITE));
	}

	/** The wiring error that would otherwise run for centuries as an empty list. */
	@Test
	void consumingAListNothingProducesIsRefused() {
		WorkListRegistry.Builder builder = WorkListRegistry.builder()
				.consume(WorkListConsumer.of("per-civ step", WorkListKeys.CIV));

		assertThrows(IllegalStateException.class, builder::build);
	}

	@Test
	void oneListTakesOneProducer() {
		WorkListRegistry.Builder builder = WorkListRegistry.builder()
				.produce(SiteListProducer.INSTANCE);

		assertThrows(IllegalArgumentException.class, () -> builder.produce(SiteListProducer.INSTANCE));
	}

	/** Fail loudly, and name the producer: every consumer of the list would read what it filled. */
	@Test
	void aProducerThatEmitsTheSameMemberTwiceIsRefused() {
		WorkListProducer<SiteId> doubled = new WorkListProducer<>() {
			@Override
			public WorkListKey<SiteId> produces() {
				return WorkListKeys.SITE;
			}

			@Override
			public Collection<SiteId> produce(WorkListScope scope, int year) {
				return List.of(HOLD, HOLD);
			}
		};

		WorkListRegistry registry = WorkListRegistry.builder()
				.produce(doubled)
				.consume(WorkListConsumer.of("per-site step", WorkListKeys.SITE))
				.build();

		IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
			() -> registry.rebuild(scope(ActorRoster.EMPTY), 40));

		assertTrue(failure.getMessage().contains(WorkListKeys.SITE.toString()));
	}

	/** The named lists of §A3 and §2.4, and no further one nobody declared. */
	@Test
	void theShippedListsAreTheOnesTheAnnualCycleNames() {
		Set<String> named = new HashSet<>();

		for (Identifier id : WorkListKeys.all().keySet()) {
			assertEquals(DwarfCraft.MOD_ID, id.getNamespace());
			named.add(id.getPath());
		}

		assertEquals(Set.of("civ", "site", "government", "religion", "beast", "civ_actor", "plotter",
				"scribe", "single", "resident"),
			named);
	}

	/** Two rebuilds of an unchanged world agree; nothing about a rebuild is order-dependent. */
	@Test
	void rebuildingTwiceOverUnchangedStateAgrees() {
		WorkListRegistry registry = actorRegistry();
		ActorRoster roster = ActorRoster.EMPTY
				.with(ANSWERER, ActorCategories.CIV_ACTOR, 10)
				.with(SCHEMER, ActorCategories.PLOTTER, 10);

		assertEquals(registry.rebuild(scope(roster), 40).get(WorkListKeys.PLOTTER).members(),
			registry.rebuild(scope(roster), 40).get(WorkListKeys.PLOTTER).members());
	}

	private static WorkListRegistry actorRegistry() {
		return actorBuilder().build();
	}

	private static WorkListRegistry.Builder actorBuilder() {
		WorkListRegistry.Builder builder = WorkListRegistry.builder();
		List<WorkListKey<?>> keys = new ArrayList<>();

		for (ActorListProducer producer : ActorListProducer.standard()) {
			builder.produce(producer);
			keys.add(producer.produces());
		}

		return builder.consume(WorkListConsumer.of("actor step", keys.toArray(WorkListKey<?>[]::new)));
	}

	private static WorkListScope scope(ActorRoster actors) {
		return WorkListScope.of("region:3,-2", List.of(ANSWERER, SCHEMER, BYSTANDER),
				List.of(HOLD), actors);
	}
}
