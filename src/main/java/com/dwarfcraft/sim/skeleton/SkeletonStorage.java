package com.dwarfcraft.sim.skeleton;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.sizing.SizingEstimate;
import com.dwarfcraft.sim.sizing.WorldSizing;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.List;
import net.minecraft.world.level.storage.SavedDataStorage;

/**
 * Generates the Skeleton once at world creation and hands it out read-only thereafter (§S4).
 *
 * <p>Hung off the overworld and resident for the life of the server: the Skeleton never unloads
 * (§S6.2), and a region asking whether it is civilized must never pay a disk read for the answer.
 *
 * <p>Every public method here returns {@link Skeleton}. The mutable holder is package-private, so
 * this class is the whole of the Skeleton's public surface and that surface is immutable — a
 * region-tier caller has nothing to mutate (§S4.1).
 */
public final class SkeletonStorage {
	// LEVEL is the closest vanilla category; Skeleton.DATA_VERSION does the real migration work,
	// and vanilla fixers never touch a compound they do not know.
	private static final SavedDataType<SkeletonData> TYPE = new SavedDataType<>(
			DwarfCraft.id("skeleton"),
			SkeletonStorage::refuseImplicitCreation,
			SkeletonData.CODEC,
			DataFixTypes.LEVEL);

	private SkeletonStorage() {
	}

	/** For the load-time integrity check (§S6.5). */
	public static List<SavedDataType<?>> types() {
		return List.of(TYPE);
	}

	/**
	 * Generates the Skeleton if this world has never had one, and does nothing at all otherwise.
	 * Registered on server start; server thread only.
	 *
	 * <p>Once, at world creation, is the whole contract: a world that already carries a Skeleton
	 * keeps the one it was founded with, whatever the generator would produce today. A world
	 * created before this feature existed generates its Skeleton the first time it starts, which is
	 * the same case — it has no history pointing at one yet.
	 *
	 * <p>{@code sizing} is the dials as the world-creation screen left them, read by the caller
	 * rather than here for the same reason {@code WorldAgeStorage} takes its dial as a parameter:
	 * the player's choice enters the simulation at exactly one point, and the simulation never
	 * reaches for a game rule of its own. Ignored entirely for a world that already has a
	 * Skeleton — the extent is what history references, so it is settled once and read forever.
	 */
	public static void generateOnce(MinecraftServer server, WorldSizing sizing) {
		ServerLevel overworld = server.overworld();
		SavedDataStorage storage = overworld.getDataStorage();
		SkeletonData existing = storage.get(TYPE);

		if (existing != null) {
			checkSeed(existing.skeleton(), overworld.getSeed());
			return;
		}

		Skeleton skeleton = SkeletonGenerator.generate(overworld.getSeed(), sizing);
		SkeletonData data = new SkeletonData(skeleton);
		data.setDirty();
		storage.set(TYPE, data);

		SizingEstimate estimate = sizing.estimate();

		// Both numbers, because they are the pair worth watching: the menu promised the second and
		// the world got the first. Frontier membership is a per-region draw, so they never match
		// exactly — a gap wider than a few percent means the estimate and the generator have come
		// apart, and this line is where that shows up first.
		DwarfCraft.LOGGER.info("Generated the Skeleton at {}: {} civilized regions within radius {} "
				+ "(the sizing menu estimated {})", sizing.shape(), skeleton.extent().size(),
				skeleton.extent().radiusRegions(), estimate.civilizedRegions());
	}

	/**
	 * Whether this world has a Skeleton yet. The one question that is safe to ask before
	 * {@link #generateOnce} has run — a world waiting to be founded has to be able to say what it is
	 * still missing without the ask being the wiring bug {@link #get} exists to catch.
	 */
	public static boolean isGenerated(MinecraftServer server) {
		return server.overworld().getDataStorage().get(TYPE) != null;
	}

	/**
	 * The world's Skeleton. Immutable, resident, and the same instance for the life of the server.
	 *
	 * <p>Throws if it is asked for before {@link #generateOnce} has run, which is a wiring bug: a
	 * caller that got an empty Skeleton instead would generate a region as uncivilized and commit
	 * that mistake to the save.
	 */
	public static Skeleton get(MinecraftServer server) {
		SkeletonData data = server.overworld().getDataStorage().get(TYPE);

		if (data == null) {
			throw new IllegalStateException("the Skeleton was requested before it was generated; "
					+ "SkeletonStorage.generateOnce must run on server start");
		}

		return data.skeleton();
	}

	/**
	 * A stored Skeleton whose seed is not this world's means the save has been moved between worlds
	 * or hand-edited. The stored one still wins — history already points at it, and regenerating
	 * would invalidate every reference — but it is loud, because from here on the world's history
	 * and its terrain were built from different seeds.
	 */
	private static void checkSeed(Skeleton skeleton, long worldSeed) {
		if (skeleton.worldSeed() != worldSeed) {
			DwarfCraft.LOGGER.error("The stored Skeleton was generated for world seed {} but this "
					+ "world's seed is {}; keeping the stored Skeleton, since history references it",
					skeleton.worldSeed(), worldSeed);
		}
	}

	/**
	 * The Skeleton is never created implicitly. Vanilla's {@code computeIfAbsent} would build an
	 * empty one on a cache miss, and an empty Skeleton is a world with no civilization that looks
	 * exactly like a world that has not generated yet.
	 */
	private static SkeletonData refuseImplicitCreation() {
		throw new IllegalStateException("the Skeleton cannot be default-constructed; it is generated "
				+ "once at world creation by SkeletonStorage.generateOnce");
	}
}
