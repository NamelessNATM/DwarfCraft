package com.dwarfcraft.sim.region;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import com.mojang.serialization.DataResult;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;

class RegionStateTest {
	private static final RegionPos HOME = new RegionPos(0, 0);

	@Test
	void aFreshlyGeneratedRegionIsCleanAndOwesItsWholeHistory() {
		RegionState state = new RegionState();

		assertTrue(!state.isDirty());
		assertEquals(OptionalInt.empty(), state.lastSimulatedYear());
	}

	/**
	 * The definition of dirty, as a chokepoint rather than a convention: every mutator sets the
	 * flag in the same call that changes the field. This walks the class reflectively, so a field
	 * added later with a mutator that forgets to dirty fails here rather than presenting as a
	 * region that silently loses a write on eviction.
	 */
	@Test
	void everyWritePathIntoARegionMarksItDirty() {
		List<Method> mutators = new ArrayList<>();

		for (Method method : RegionState.class.getDeclaredMethods()) {
			boolean isWrite = Modifier.isPublic(method.getModifiers())
					&& !Modifier.isStatic(method.getModifiers())
					&& method.getReturnType() == void.class;

			if (isWrite) {
				mutators.add(method);
			}
		}

		assertTrue(!mutators.isEmpty(), "no write path found; this test has stopped testing anything");

		for (Method mutator : mutators) {
			RegionState state = new RegionState();

			try {
				mutator.invoke(state, defaultArguments(mutator));
			} catch (ReflectiveOperationException e) {
				throw new AssertionError("could not exercise " + mutator, e);
			}

			if (!state.isDirty()) {
				fail("RegionState." + mutator.getName() + " changes a region without dirtying it; "
						+ "the write would be lost the next time the region is evicted");
			}
		}
	}

	@Test
	void nothingPublicCanDeclareARegionCleanWithoutWritingIt() {
		for (Method method : RegionState.class.getDeclaredMethods()) {
			assertTrue(!method.getName().equals("clearDirty") || !Modifier.isPublic(method.getModifiers()),
					"clearDirty is public; a caller could drop a write by calling it");
		}
	}

	@Test
	void anAnnualPassDirtiesTheRegionAndRecordsHowFarItGot() {
		RegionState state = new RegionState();
		state.markSimulated(240);

		assertTrue(state.isDirty());
		assertEquals(OptionalInt.of(240), state.lastSimulatedYear());
	}

	@Test
	void markingTheSameYearAgainChangesNothing() {
		RegionState state = RegionState.loaded(240);
		state.markSimulated(240);

		assertTrue(!state.isDirty(), "a pass that recorded nothing new must not force a write-back");
	}

	@Test
	void aPassCannotWindTheRegionBackwards() {
		RegionState state = RegionState.loaded(240);

		IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
				() -> state.markSimulated(100));

		assertTrue(refused.getMessage().contains("re-run"), refused.getMessage());
		assertEquals(OptionalInt.of(240), state.lastSimulatedYear());
	}

	@Test
	void aRegionReadBackFromTheSaveStartsClean() {
		RegionState state = RegionState.loaded(77);

		assertTrue(!state.isDirty(), "loading is not a write");
		assertEquals(OptionalInt.of(77), state.lastSimulatedYear());
	}

	@Test
	void onlyRegionsThatWereWrittenToAppearInTheSave() {
		RegionStateData data = new RegionStateData();
		RegionState clean = new RegionState();
		RegionState dirty = new RegionState();
		dirty.markSimulated(12);

		data.flush(HOME, clean);
		data.flush(new RegionPos(1, 0), dirty);

		assertEquals(1, data.size());
		assertTrue(!data.contains(HOME));
		assertTrue(!dirty.isDirty(), "flushing must mark the region clean in the same step");
	}

	@Test
	void theStoreSurvivesASaveAndReloadUnchanged() {
		RegionStateData data = new RegionStateData();

		for (int i = 0; i < 5; i++) {
			RegionState state = new RegionState();
			state.markSimulated(100 + i);
			data.flush(new RegionPos(i, -i), state);
		}

		CompoundTag onDisk = save(data);

		assertEquals(RegionStateData.DATA_VERSION, onDisk.getIntOr("dataVersion", -1));

		RegionStateData loaded = parse(onDisk).getOrThrow();

		assertEquals(5, loaded.size());
		assertEquals(OptionalInt.of(103), loaded.load(new RegionPos(3, -3)).orElseThrow().lastSimulatedYear());
		assertEquals(onDisk, save(loaded), "an unchanged store must re-encode to identical bytes");
	}

	@Test
	void aSaveHoldingTwoAnswersForOneRegionIsRefused() {
		RegionStateData data = new RegionStateData();
		RegionState state = new RegionState();
		state.markSimulated(5);
		data.flush(HOME, state);

		CompoundTag duplicated = save(data);
		ListTag regions = duplicated.getList("regions").orElseThrow();
		regions.add(regions.getFirst());
		duplicated.put("regions", regions);

		assertTrue(parse(duplicated).isError(), "which entry wins would decide how far it re-runs");
	}

	private static Object[] defaultArguments(Method method) {
		Class<?>[] types = method.getParameterTypes();
		Object[] arguments = new Object[types.length];

		for (int i = 0; i < types.length; i++) {
			arguments[i] = types[i] == int.class ? 1
					: types[i] == long.class ? 1L
					: types[i] == boolean.class ? Boolean.TRUE
					: null;

			if (arguments[i] == null) {
				fail("RegionState." + method.getName() + " takes a " + types[i].getSimpleName()
						+ "; teach this test how to exercise it so the dirty check keeps covering it");
			}
		}

		return arguments;
	}

	private static CompoundTag save(RegionStateData data) {
		return (CompoundTag) RegionStateData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
	}

	private static DataResult<RegionStateData> parse(CompoundTag tag) {
		return RegionStateData.CODEC.parse(NbtOps.INSTANCE, tag);
	}
}
