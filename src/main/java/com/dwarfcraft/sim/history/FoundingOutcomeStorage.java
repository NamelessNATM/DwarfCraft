package com.dwarfcraft.sim.history;

import com.dwarfcraft.DwarfCraft;

import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.SavedDataStorage;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Binds {@link FoundingOutcome} to the save: what the founding was asked for, what it seated, and
 * why the rest were never founded (D11).
 *
 * <p>Hung off the overworld beside the world's age, which is the record it is the other half of —
 * one says how long this world has been going, the other says what it started with.
 *
 * <p><b>Absent is a legal answer and is not an error.</b> A world founded by a build older than this
 * record has none, and neither does one that has not been founded at all (a dedicated server waiting
 * on its operator, §A13). Both are "nothing to report about a founding", which is why the read hands
 * back an {@link Optional} rather than throwing the way the age does — an age nobody captured would
 * date every record in the world to year zero, and a founding nobody recorded costs a report line.
 */
public final class FoundingOutcomeStorage {
	// LEVEL is the closest vanilla category; FoundingOutcome.DATA_VERSION does the real migration
	// work, and vanilla fixers never touch a compound they do not know.
	private static final SavedDataType<FoundingOutcomeData> TYPE = new SavedDataType<>(
			DwarfCraft.id("founding_outcome"),
			FoundingOutcomeStorage::refuseImplicitCreation,
			FoundingOutcomeData.CODEC,
			DataFixTypes.LEVEL);

	private FoundingOutcomeStorage() {
	}

	/** For the load-time integrity check (§S6.5). */
	public static List<SavedDataType<?>> types() {
		return List.of(TYPE);
	}

	/**
	 * Writes down what the founding did. Server thread only, from the commit of the accepted attempt.
	 *
	 * <p>Idempotent by overwrite, for the reason the rest of {@link CivFounding#commit} is: a
	 * founding that was interrupted and restarted places the same world from the same seed and writes
	 * the same record over the top of itself.
	 */
	public static void record(MinecraftServer server, FoundingOutcome outcome) {
		Objects.requireNonNull(server, "server");
		Objects.requireNonNull(outcome, "outcome");

		SavedDataStorage storage = server.overworld().getDataStorage();
		FoundingOutcomeData data = new FoundingOutcomeData(outcome);

		data.setDirty();
		storage.set(TYPE, data);
	}

	/** What this world's founding did, or nothing if no founding of this world ever recorded it. */
	public static Optional<FoundingOutcome> of(MinecraftServer server) {
		Objects.requireNonNull(server, "server");

		FoundingOutcomeData data = server.overworld().getDataStorage().get(TYPE);

		return data == null ? Optional.empty() : Optional.of(data.outcome());
	}

	/**
	 * The founding record is never created implicitly. Vanilla's {@code computeIfAbsent} would need a
	 * default, and there is no honest one: a world that seated nothing and a world nobody has asked
	 * about are the two answers that would look identical and mean opposite things.
	 */
	private static FoundingOutcomeData refuseImplicitCreation() {
		throw new IllegalStateException("the founding record cannot be default-constructed; it is "
				+ "written once by the founding that produced it (D11)");
	}
}
