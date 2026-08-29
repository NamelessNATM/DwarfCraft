package com.dwarfcraft.sim.history;

import com.mojang.serialization.Codec;

import net.minecraft.world.level.saveddata.SavedData;

import java.util.Objects;

/**
 * The save binding for one {@link FoundingOutcome}. Package-private and final, for the reason
 * {@code WorldAgeData} is both: a founding happens once and there is no operation that revises what
 * it did, so there is no setter here for one to be added to by accident.
 */
final class FoundingOutcomeData extends SavedData {
	static final Codec<FoundingOutcomeData> CODEC =
			FoundingOutcome.CODEC.xmap(FoundingOutcomeData::new, FoundingOutcomeData::outcome);

	private final FoundingOutcome outcome;

	FoundingOutcomeData(FoundingOutcome outcome) {
		this.outcome = Objects.requireNonNull(outcome, "outcome");
	}

	FoundingOutcome outcome() {
		return outcome;
	}
}
