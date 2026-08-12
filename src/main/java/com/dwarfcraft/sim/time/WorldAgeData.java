package com.dwarfcraft.sim.time;

import com.mojang.serialization.Codec;

import net.minecraft.world.level.saveddata.SavedData;

import java.util.Objects;

/**
 * The save binding for one {@link WorldAge}. Deliberately package-private, and deliberately final:
 * the age of a world is decided at its creation and there is no operation that changes it, so there
 * is no setter here for one to be added to by accident.
 */
final class WorldAgeData extends SavedData {
	static final Codec<WorldAgeData> CODEC = WorldAge.CODEC.xmap(WorldAgeData::new, WorldAgeData::age);

	private final WorldAge age;

	WorldAgeData(WorldAge age) {
		this.age = Objects.requireNonNull(age, "age");
	}

	WorldAge age() {
		return age;
	}
}
