package com.dwarfcraft.sim.sizing;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The sizing menu's readout, as plain lines (§A13).
 *
 * <p><b>Why this is not the menu's own code.</b> An operator founding a world from a console is
 * making the same decision a player makes on the sizing screen, from the same three dials, and has
 * to be shown the same thing: the dimensions, the civilization and site counts, how long founding
 * will take, how much it will store, and how that sits on this machine. Two independently written
 * readouts would agree on the day they were written and drift the first time either was touched —
 * and the one that drifted would be the one nobody was looking at.
 *
 * <p>So the model stays where it was ({@link SizingEstimate}, {@link Feasibility}) and this is the
 * ordering and wording of it. The menu renders the same facts through translation keys because it
 * has a language file to reach; this does not, and could not — a dedicated server never loads the
 * mod's {@code assets/}, so a translatable component here would print its own key at the operator.
 *
 * <p>{@code SizingReadoutTest} pins the two together: every fact the menu's keys promise has a line
 * here, and the numbers in it come from the same estimate.
 */
public final class SizingReadout {
	private SizingReadout() {
	}

	/**
	 * What {@code sizing} works out to on {@code hardware}, one fact per line, in the order the
	 * sizing menu shows them.
	 *
	 * <p>Unindented and unprefixed: the caller decides whether these are console lines, chat lines
	 * or nested under a heading.
	 */
	public static List<String> describe(WorldSizing sizing, Hardware hardware) {
		Objects.requireNonNull(sizing, "sizing");
		Objects.requireNonNull(hardware, "hardware");

		SizingEstimate estimate = sizing.estimate();
		Feasibility.Assessment feasibility = Feasibility.assess(estimate, hardware);

		List<String> lines = new ArrayList<>();
		lines.add("dials: size=" + sizing.size().getSerializedName()
				+ " density=" + sizing.density().getSerializedName()
				+ " pre-history=" + sizing.preHistoryYears() + " years"
				+ " civilizations=" + (sizing.civilizations().isPresent()
						? String.valueOf(sizing.civilizationCount()) : "derived"));
		lines.add("known world: " + estimate.describeDimensions());
		lines.add("civilizations: " + estimate.describeCivilizations());

		// The marker, and the reason this line is safe to print at all. The count the menu used to
		// show came off a deleted ratio and read as a founding measurement beside numbers that
		// really were measurements; this says in the same breath which kind it is.
		lines.add("civilizations are what the founding will be asked for;");
		lines.add("nothing places them yet.");

		lines.add("settlements: " + estimate.sites());
		lines.add("figures: " + estimate.describeFigures());
		lines.add("world creation takes: " + estimate.generationTime().description()
				+ " (" + estimate.scopeYears() + " scope-years)");
		lines.add("world data: " + estimate.describeWorldData());

		// Said out loud rather than left for someone to read a rounded number as a promise.
		lines.add("world data is estimated from a measured population rate;");
		lines.add("a finished world lands a few percent either side.");

		lines.add("on this machine: " + feasibility.band().description()
				+ " (" + feasibility.reason() + ")");
		lines.add("detected: " + hardware.describe());

		// Only when it would change what somebody does. A comfortable world has no larger world
		// worth naming, and saying one anyway reads as a nudge to turn the dials up.
		feasibility.recommendedMaximum().ifPresent(recommended -> lines.add(
				"largest recommended here: " + recommended.size().getSerializedName() + " / "
						+ recommended.density().getSerializedName() + " at "
						+ recommended.preHistoryYears() + " years"));

		if (!feasibility.isComfortable() && feasibility.recommendedMaximum().isEmpty()) {
			lines.add("no world on the ladder is comfortable on this machine at "
					+ sizing.preHistoryYears()
					+ " years; a shorter pre-history is the dial with the most room in it");
		}

		return List.copyOf(lines);
	}

	/** The same readout for a sizing that was clamped, with what was refused said first. */
	public static List<String> describe(WorldSizing.Result result, Hardware hardware) {
		Objects.requireNonNull(result, "result");

		List<String> lines = new ArrayList<>();

		for (SizingCap cap : result.caps()) {
			lines.add("capped — " + cap.describe());
		}

		lines.addAll(describe(result.sizing(), hardware));
		return List.copyOf(lines);
	}
}
