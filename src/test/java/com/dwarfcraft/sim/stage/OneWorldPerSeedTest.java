package com.dwarfcraft.sim.stage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

import com.dwarfcraft.sim.actor.ActorRoster;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.worklist.WorkListConsumer;
import com.dwarfcraft.sim.worklist.WorkListKey;
import com.dwarfcraft.sim.worklist.WorkListKeys;
import com.dwarfcraft.sim.worklist.WorkListRegistry;
import com.dwarfcraft.sim.worklist.WorkListScope;
import com.dwarfcraft.sim.worklist.WorkListSnapshot;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * A seed must give one world (§S7.7): nothing on the way from a registration to a shuffled list may
 * iterate in an order the JVM chose.
 *
 * <p><b>What this is guarding against, concretely.</b> Two runs of one seed founded the same world
 * twice and disagreed about how many relationships it held — 6,734 bonds against 6,706 — while every
 * other figure in the census was identical. The chain was: a consumer declared its lists as a
 * {@code Set}, the registry copied the consumed names with {@code Set.copyOf}, the snapshot copied
 * the built lists with {@code Map.copyOf}, and {@link YearLists#shuffleAll} then walked the lists in
 * that order drawing every one of them from a single stream. Java's immutable collections iterate in
 * an order salted from {@code System.nanoTime()} once per JVM, so the actor list was shuffled from a
 * different offset in every process — a different permutation, therefore different neighbours,
 * therefore a different web. Counts survived because the number of draws never changed; only who
 * ended up next to whom did.
 *
 * <p><b>Why a guard and not a sort.</b> Sorting the lists at the end of the chain would fix the
 * symptom and lose §A5 — the shuffle exists precisely so that order is not stable — and the next
 * unordered collection added anywhere upstream would go back to producing a world per process. What
 * has to hold is that nothing in the chain is unordered in the first place, so this asserts that
 * property directly, over the objects production actually builds.
 */
class OneWorldPerSeedTest {
	/**
	 * The collection types whose iteration order is a fact about what was put in them, rather than
	 * about this process. Anything else on the path is a defect, including the immutable collections:
	 * {@code Set.of}, {@code Map.of} and their {@code copyOf} forms are the salted ones.
	 */
	private static final Set<Class<?>> ORDERED = Set.of(LinkedHashMap.class, LinkedHashSet.class,
			TreeMap.class, TreeSet.class, EnumMap.class);

	/** The order the shipped cycle declares its lists in, which is the order they must be built in. */
	private static final List<Identifier> DECLARED = List.of(
			WorkListKeys.CIV.id(), WorkListKeys.SITE.id(), WorkListKeys.BEAST.id(),
			WorkListKeys.CIV_ACTOR.id(), WorkListKeys.PLOTTER.id(), WorkListKeys.SCRIBE.id(),
			WorkListKeys.SINGLE.id(), WorkListKeys.RESIDENT.id(),

			// The government list, appended rather than inserted: everything above it keeps the
			// place it had, so no existing world's shuffle moves (§S7.7, V3.1).
			WorkListKeys.GOVERNMENT.id());

	@Test
	void nothingOnThePathFromRegistrationToShuffleIteratesUnordered() {
		WorkListRegistry registry = AnnualCycle.registry();
		WorkListSnapshot snapshot = registry.rebuild(scope(), 1);

		YearLists lists = new YearLists();
		lists.install(snapshot);

		List<String> unordered = new ArrayList<>();
		walk(registry, unordered);
		walk(snapshot, unordered);
		walk(lists, unordered);

		if (!unordered.isEmpty()) {
			fail("the list-building path holds a collection whose iteration order the JVM picks, so "
					+ "one seed founds a different world in every process (§S7.7): "
					+ String.join(", ", unordered));
		}
	}

	/**
	 * The order itself, as a fact rather than as a type: registration order is build order is the
	 * order the shuffle draws in.
	 */
	@Test
	void listsAreBuiltInTheOrderTheyWereRegistered() {
		WorkListRegistry registry = AnnualCycle.registry();

		assertEquals(DECLARED, List.copyOf(registry.built()),
				"the registry builds its lists in some order other than the one they were consumed in");
		assertEquals(DECLARED, List.copyOf(registry.rebuild(scope(), 1).built()),
				"a rebuild returns its lists in an order that is not the registry's");
	}

	/** A consumer's declaration is a sequence, because the registry turns it into build order. */
	@Test
	void aConsumerDeclaresItsListsInOrder() {
		List<WorkListKey<?>> declared = List.of(WorkListKeys.CIV, WorkListKeys.SITE,
				WorkListKeys.BEAST, WorkListKeys.CIV_ACTOR, WorkListKeys.PLOTTER);

		assertEquals(declared,
				WorkListConsumer.of("guard", declared.toArray(WorkListKey<?>[]::new)).consumes(),
				"a consumer reordered the lists it declared");
	}

	/** Nothing is on the lists; this test is about the shape of the path, not what walks it. */
	private static WorkListScope scope() {
		return WorkListScope.of("guard", List.<FigureId>of(), List.<SiteId>of(), ActorRoster.EMPTY);
	}

	/**
	 * Every set and map reachable from {@code root} through DwarfCraft's own objects, checked for an
	 * ordered implementation. Reachability rather than a list of fields: a field added next year to
	 * anything on this path is covered without anyone remembering to add it here.
	 */
	private static void walk(Object root, List<String> unordered) {
		Set<Object> seen = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
		Deque<Object> pending = new ArrayDeque<>();
		pending.add(root);
		seen.add(root);

		while (!pending.isEmpty()) {
			Object value = pending.removeFirst();

			if (value instanceof Map<?, ?> map) {
				check(value, unordered);
				enqueue(map.values(), seen, pending);
				continue;
			}

			if (value instanceof Collection<?> collection) {
				check(value, unordered);
				enqueue(collection, seen, pending);
				continue;
			}

			for (Field field : value.getClass().getDeclaredFields()) {
				if (Modifier.isStatic(field.getModifiers())) {
					continue;
				}

				field.setAccessible(true);
				Object held;

				try {
					held = field.get(value);
				} catch (IllegalAccessException denied) {
					throw new AssertionError("cannot read " + field + "; the guard cannot see the "
							+ "path it is guarding", denied);
				}

				enqueue(held, seen, pending);
			}
		}
	}

	private static void enqueue(Collection<?> values, Set<Object> seen, Deque<Object> pending) {
		for (Object value : values) {
			enqueue(value, seen, pending);
		}
	}

	/**
	 * Our own objects and any collection, and nothing else: descending into an {@code Identifier} or
	 * a {@code String} would walk the JDK, where there is nothing this is about and where
	 * {@code setAccessible} is refused anyway.
	 */
	private static void enqueue(Object value, Set<Object> seen, Deque<Object> pending) {
		boolean ours = value != null
				&& (value instanceof Collection<?> || value instanceof Map<?, ?>
						|| value.getClass().getName().startsWith("com.dwarfcraft."));

		if (ours && seen.add(value)) {
			pending.add(value);
		}
	}

	/** A list is ordered by being one. Everything else has to be one of the ordered kinds. */
	private static void check(Object collection, List<String> unordered) {
		if (collection instanceof List<?> || ORDERED.contains(collection.getClass())) {
			return;
		}

		unordered.add(collection.getClass().getName());
	}
}
