package com.dwarfcraft.sim.skeleton;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.sizing.WorldShape;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * §S4.1 says regions read the Skeleton and never mutate it, and item 19 is only done when that is
 * impossible rather than merely discouraged. These are the checks that make it impossible: they
 * fail the build the day someone adds the first setter, not the day a region-tier write corrupts a
 * save that already shipped.
 */
class SkeletonImmutabilityTest {
	/** Every type a region-tier caller can reach from a {@link Skeleton}. */
	private static final List<Class<?>> REACHABLE = List.of(
			Skeleton.class, CivilizedExtent.class, RegionPos.class);

	private static final Set<String> MUTATOR_PREFIXES = Set.of(
			"set", "add", "put", "remove", "clear", "insert", "merge", "replace", "sort", "install");

	@Test
	void everyTypeReachableFromTheSkeletonIsFinalWithFinalFields() {
		for (Class<?> type : REACHABLE) {
			assertTrue(Modifier.isFinal(type.getModifiers()),
					type.getSimpleName() + " must be final; a mutable subclass would be a Skeleton "
							+ "that lies about being one");

			for (Field field : type.getDeclaredFields()) {
				assertTrue(Modifier.isFinal(field.getModifiers()),
						type.getSimpleName() + "." + field.getName() + " must be final");
			}
		}
	}

	@Test
	void nothingReachableFromTheSkeletonExposesAMutator() {
		for (Class<?> type : REACHABLE) {
			for (Method method : type.getDeclaredMethods()) {
				if (!Modifier.isPublic(method.getModifiers()) || method.isSynthetic()) {
					continue;
				}

				for (String prefix : MUTATOR_PREFIXES) {
					if (method.getName().startsWith(prefix)) {
						fail(type.getSimpleName() + "." + method.getName() + " looks like a mutator; "
								+ "the Skeleton is written once at world creation (§S4.1)");
					}
				}
			}
		}
	}

	@Test
	void everyCollectionHandedOutRefusesToBeWrittenTo() {
		Skeleton skeleton = SkeletonGenerator.generate(0x1234_5678_9ABC_DEF0L, WorldShape.DEFAULT.over(300));

		for (Object value : List.of(skeleton, skeleton.extent())) {
			for (Method method : value.getClass().getDeclaredMethods()) {
				if (!Modifier.isPublic(method.getModifiers()) || method.getParameterCount() != 0) {
					continue;
				}

				if (!Collection.class.isAssignableFrom(method.getReturnType())
						&& !Map.class.isAssignableFrom(method.getReturnType())) {
					continue;
				}

				assertUnwritable(method, value);
			}
		}
	}

	/**
	 * The one mutable thing in the package is the {@link net.minecraft.world.level.saveddata.SavedData}
	 * holder, and this is what keeps it out of everyone else's hands: the class is not public, so no
	 * code outside this package can name it, hold it, or be handed it by accident.
	 */
	@Test
	void theMutableHolderIsNotNameableOutsideThisPackage() {
		int modifiers = SkeletonData.class.getModifiers();

		assertFalse(Modifier.isPublic(modifiers), "SkeletonData must stay package-private");
		assertTrue(Modifier.isFinal(modifiers), "SkeletonData must be final");

		for (Field field : SkeletonData.class.getDeclaredFields()) {
			assertTrue(Modifier.isFinal(field.getModifiers()),
					"SkeletonData." + field.getName() + " must be final; a world's Skeleton is not "
							+ "replaced after creation");
		}
	}

	@Test
	void thePublicSurfaceOfTheStorageHandsOutOnlyTheImmutableValue() {
		for (Method method : SkeletonStorage.class.getDeclaredMethods()) {
			if (!Modifier.isPublic(method.getModifiers())) {
				continue;
			}

			assertFalse(SkeletonData.class.isAssignableFrom(method.getReturnType()),
					"SkeletonStorage." + method.getName() + " leaks the mutable holder");

			for (Class<?> parameter : method.getParameterTypes()) {
				assertFalse(SkeletonData.class.isAssignableFrom(parameter),
						"SkeletonStorage." + method.getName() + " takes the mutable holder, which "
								+ "means something outside this package holds one");
			}
		}
	}

	private static void assertUnwritable(Method accessor, Object owner) {
		Object returned;

		try {
			returned = accessor.invoke(owner);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("could not read " + accessor, e);
		}

		String what = owner.getClass().getSimpleName() + "." + accessor.getName();

		if (returned instanceof Collection<?> collection) {
			assertThrowsUnsupported(what, () -> uncheckedAdd(collection));
			assertThrowsUnsupported(what, collection::clear);
		} else if (returned instanceof Map<?, ?> map) {
			assertThrowsUnsupported(what, map::clear);
		}
	}

	@SuppressWarnings("unchecked")
	private static void uncheckedAdd(Collection<?> collection) {
		((Collection<Object>) collection).add(new Object());
	}

	private static void assertThrowsUnsupported(String what, Runnable write) {
		try {
			write.run();
		} catch (UnsupportedOperationException expected) {
			return;
		} catch (RuntimeException e) {
			// A ClassCastException or NPE from a defensive collection still means the write was
			// refused; anything else is a collection that accepted it and then failed elsewhere.
			if (e instanceof ClassCastException || e instanceof NullPointerException) {
				return;
			}

			throw e;
		}

		fail(what + " handed out a writable collection; a region could edit the Skeleton through it");
	}
}
