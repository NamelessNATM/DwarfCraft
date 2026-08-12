package com.dwarfcraft.sim.time;

import com.dwarfcraft.DwarfCraft;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.SavedDataStorage;

import java.util.List;

/**
 * Captures the world-age dial once, at world creation, and answers what year it is thereafter
 * (§A9).
 *
 * <p><b>The dial is an input to creation, not a setting of the world.</b> It arrives from a game
 * rule, which is a mutable thing a player or an operator can change at any time; what is written
 * here is the number the world was founded on, and from that moment the game rule is only a record
 * of what was asked for. A later change to it is reported and ignored, because every year already
 * written down — every birth, every reign, every region baseline — is dated against the captured
 * value, and re-reading the rule would move the origin of a calendar that records already point at.
 *
 * <p>Hung off the overworld and resident: {@link #currentYear} is asked on every tick of the region
 * pipeline, and it must not be a disk read.
 */
public final class WorldAgeStorage {
	// LEVEL is the closest vanilla category; WorldAge.DATA_VERSION does the real migration work,
	// and vanilla fixers never touch a compound they do not know.
	private static final SavedDataType<WorldAgeData> TYPE = new SavedDataType<>(
			DwarfCraft.id("world_age"),
			WorldAgeStorage::refuseImplicitCreation,
			WorldAgeData.CODEC,
			DataFixTypes.LEVEL);

	private WorldAgeStorage() {
	}

	/** For the load-time integrity check (§S6.5). */
	public static List<SavedDataType<?>> types() {
		return List.of(TYPE);
	}

	/**
	 * Writes down how old this world is, if it has never been asked. Server thread only.
	 *
	 * <p>{@code chosenYears} is the dial as the world-creation screen left it. It is read by the
	 * caller rather than here so that the simulation never reaches for a game rule of its own: the
	 * choice enters the simulation at exactly one point, which is this call.
	 *
	 * <p>A world created before this feature existed has no record and captures one on its first
	 * start. That is the same case as creation and not a migration — it has no history dated against
	 * an older origin, because a world with no captured age never ran a year that was not its own.
	 */
	public static Capture captureOnce(MinecraftServer server, int chosenYears) {
		ServerLevel overworld = server.overworld();
		SavedDataStorage storage = overworld.getDataStorage();
		WorldAgeData existing = storage.get(TYPE);

		if (existing != null) {
			reportDisagreement(existing.age(), chosenYears);
			return new Capture(existing.age(), false);
		}

		WorldAge age = WorldAge.clamping(chosenYears);
		WorldAgeData data = new WorldAgeData(age);
		data.setDirty();
		storage.set(TYPE, data);

		DwarfCraft.LOGGER.info("This world was created with {}; play begins in year {}", age,
				age.preHistoryYears());

		return new Capture(age, true);
	}

	/**
	 * The world's age, and whether this call is the one that decided it.
	 *
	 * <p>{@code founded} is what tells the pre-history apart from every later start of the same
	 * world. Without it the founding pass would have to ask some other store whether it had already
	 * run, and "the world has an age" is the same fact — asked of the record that holds it.
	 */
	public record Capture(WorldAge age, boolean founded) {
		public Capture {
			java.util.Objects.requireNonNull(age, "age");
		}
	}

	/**
	 * Whether this world has been founded — whether anyone has written its age down yet.
	 *
	 * <p>The one question about the world's age that is safe to ask before {@link #captureOnce} has
	 * run, and the only reason it is here rather than in a caller: a world that is waiting for an
	 * operator to found it has to be able to say so without the ask itself being the wiring bug
	 * {@link #age} exists to catch.
	 */
	public static boolean isCaptured(MinecraftServer server) {
		return server.overworld().getDataStorage().get(TYPE) != null;
	}

	/**
	 * How old this world is. Throws if it is asked before {@link #captureOnce} has run, which is a
	 * wiring bug of the kind that must not be papered over with a default: a caller handed zero
	 * would date this year's records to the beginning of history.
	 */
	public static WorldAge age(MinecraftServer server) {
		WorldAgeData data = server.overworld().getDataStorage().get(TYPE);

		if (data == null) {
			throw new IllegalStateException("the world's age was requested before it was captured; "
					+ "WorldAgeStorage.captureOnce must run on server start");
		}

		return data.age();
	}

	/** What year it is now: the pre-history the world was founded with, plus the years played. */
	public static int currentYear(ServerLevel level) {
		return age(level.getServer()).currentYear(level.getGameTime());
	}

	/**
	 * A game rule that no longer says what the world was built with. Loud, and then ignored: the
	 * alternative is a world whose origin moves under records that already reference it.
	 */
	private static void reportDisagreement(WorldAge captured, int chosenYears) {
		if (captured.preHistoryYears() != chosenYears) {
			DwarfCraft.LOGGER.warn("The pre-history game rule says {} years but this world was "
					+ "created with {}; keeping the world's own age, since its history is dated "
					+ "against it", chosenYears, captured);
		}
	}

	/**
	 * The world's age is never created implicitly. Vanilla's {@code computeIfAbsent} would answer a
	 * missing file with year zero, and "this world has no pre-history" and "nobody has captured the
	 * dial yet" are the two answers that look identical and mean opposite things.
	 */
	private static WorldAgeData refuseImplicitCreation() {
		throw new IllegalStateException("the world's age cannot be default-constructed; it is "
				+ "captured once at world creation by WorldAgeStorage.captureOnce");
	}
}
