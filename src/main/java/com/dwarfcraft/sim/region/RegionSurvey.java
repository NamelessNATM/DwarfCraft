package com.dwarfcraft.sim.region;

import java.util.Map;
import java.util.Objects;

/**
 * What the world looks like to region selection: a {@link RegionCharacter} per region (§59.1).
 *
 * <p><b>Total, never optional.</b> A region nobody measured is {@link RegionCharacter#UNSURVEYED}
 * rather than absent, because region selection scores every civilized region and a candidate that
 * could not be scored would have to be dropped — which is an exclusion, and exclusions are what
 * F1.2 established this mechanism does not have. A region is unattractive or it is crowded; it is
 * never ineligible.
 *
 * <p><b>{@link RegionSurveyor} is what fills one, and the founding no longer hands in an empty
 * one.</b> {@link #UNSURVEYED} remains a value rather than becoming a default: a caller with no world
 * in reach passes it by name, which is what keeps "this world was never looked at" a sentence someone
 * wrote instead of a field nobody filled. That distinction is the reason the survey is a required
 * parameter of {@code CivFounding.place} rather than something it could fall back on.
 *
 * <p>Immutable and copied on construction, like everything the founding reads: a survey is a
 * measurement of a world and nothing downstream of it may edit what it measured.
 */
public final class RegionSurvey {
	/** The world nobody has measured: every region {@link RegionCharacter#UNSURVEYED}. */
	public static final RegionSurvey UNSURVEYED = new RegionSurvey(Map.of());

	private final Map<RegionPos, RegionCharacter> characters;

	private RegionSurvey(Map<RegionPos, RegionCharacter> characters) {
		this.characters = Map.copyOf(characters);
	}

	/** A survey that says what it measured and nothing about the regions it did not reach. */
	public static RegionSurvey of(Map<RegionPos, RegionCharacter> characters) {
		Objects.requireNonNull(characters, "characters");

		characters.forEach((region, character) -> {
			Objects.requireNonNull(region, "region");
			Objects.requireNonNull(character, "character of " + region);
		});

		return characters.isEmpty() ? UNSURVEYED : new RegionSurvey(characters);
	}

	/** What {@code region} is like, or {@link RegionCharacter#UNSURVEYED} where nothing looked. */
	public RegionCharacter characterOf(RegionPos region) {
		return characters.getOrDefault(Objects.requireNonNull(region, "region"),
				RegionCharacter.UNSURVEYED);
	}

	/** How many regions this survey actually measured. Zero is a world nobody walked. */
	public int measured() {
		return characters.size();
	}

	@Override
	public String toString() {
		return "RegionSurvey[" + characters.size() + " measured]";
	}
}
