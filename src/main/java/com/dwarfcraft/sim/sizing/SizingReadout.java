package com.dwarfcraft.sim.sizing;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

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
 *
 * <p><b>Every line carries a {@link Grounding}</b>, because the terms are unlike each other: a
 * measured machine, a projection from measured rates, a projection from a model, and one number no
 * system produces at all. They are added through {@link #add} rather than to the list directly, so a
 * new term has to name what it rests on before it can be printed at all — see {@code Grounding} for
 * why that is a compile-time rule here and not a caveat sentence.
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
		Set<Grounding> used = EnumSet.noneOf(Grounding.class);

		add(lines, used, Grounding.AS_SET, "dials: size=" + sizing.size().getSerializedName()
				+ " density=" + sizing.density().getSerializedName()
				+ " pre-history=" + sizing.preHistoryYears() + " years"
				+ " civilizations=" + (sizing.civilizations().isPresent()
						? String.valueOf(sizing.civilizationCount()) : "derived"));

		// Modelled rather than measured: the blocks are exact arithmetic on the size dial, but the
		// civilized region count beside them is the thinning curve summed, and a line is marked by
		// the weakest thing on it.
		add(lines, used, Grounding.FROM_MODEL, "known world: " + estimate.describeDimensions());

		// The one term nothing honours. It reads as a count beside counts that are projections of
		// something, which is exactly how the deleted ratio's number reached the changelog as a
		// founding measurement.
		add(lines, used, Grounding.UNBUILT, "civilizations: " + estimate.describeCivilizations());

		add(lines, used, Grounding.FROM_MODEL, "settlements: " + estimate.sites());
		add(lines, used, Grounding.FROM_MEASURED_RATES, "figures: " + estimate.describeFigures());

		// A band from a founding nobody has timed, not a measurement rounded into a band.
		add(lines, used, Grounding.FROM_MODEL, "world creation takes: "
				+ estimate.generationTime().description()
				+ " (" + estimate.scopeYears() + " scope-years)");

		add(lines, used, Grounding.FROM_MEASURED_RATES,
				"world data: " + estimate.describeWorldData());

		// The band is a judgement about heap, and the per-figure heap cost is the one constant in
		// SizingConstants still marked provisional — so the whole assessment inherits that.
		add(lines, used, Grounding.FROM_MODEL, "on this machine: " + feasibility.band().description()
				+ " (" + feasibility.reason() + ")");

		add(lines, used, Grounding.MEASURED, "detected: " + hardware.describe());

		// Only when it would change what somebody does. A comfortable world has no larger world
		// worth naming, and saying one anyway reads as a nudge to turn the dials up.
		feasibility.recommendedMaximum().ifPresent(recommended -> add(lines, used,
				Grounding.FROM_MODEL,
				"largest recommended here: " + recommended.size().getSerializedName() + " / "
						+ recommended.density().getSerializedName() + " at "
						+ recommended.preHistoryYears() + " years"));

		if (!feasibility.isComfortable() && feasibility.recommendedMaximum().isEmpty()) {
			add(lines, used, Grounding.FROM_MODEL,
					"no world on the ladder is comfortable on this machine at "
							+ sizing.preHistoryYears()
							+ " years; a shorter pre-history is the dial with the most room in it");
		}

		lines.addAll(legend(used));
		return List.copyOf(lines);
	}

	/**
	 * One readout line, marked with what it rests on.
	 *
	 * <p>The only way lines get into the readout. A term that has not been classified cannot be
	 * printed, which is the whole of the fix: the previous readout had two caveat sentences covering
	 * two terms, and nothing at all stopping a third term from arriving unmarked beside them.
	 */
	private static void add(List<String> lines, Set<Grounding> used, Grounding grounding,
			String line) {
		used.add(grounding);
		lines.add(grounding.mark(line));
	}

	/**
	 * What the markers above mean — only the ones this readout used, in the order they are declared
	 * rather than the order they happened to appear.
	 */
	private static List<String> legend(Set<Grounding> used) {
		List<String> lines = new ArrayList<>();
		lines.add("markers:");

		for (Grounding grounding : Grounding.values()) {
			if (used.contains(grounding)) {
				lines.add("  " + grounding.legend());
			}
		}

		return lines;
	}

	/** The same readout for a sizing that was clamped, with what was refused said first. */
	public static List<String> describe(WorldSizing.Result result, Hardware hardware) {
		Objects.requireNonNull(result, "result");

		List<String> lines = new ArrayList<>();

		// A cap is a fact about the request rather than about the world: it says what of the dials
		// was refused, which is the same kind of thing the dials line itself is.
		for (SizingCap cap : result.caps()) {
			lines.add(Grounding.AS_SET.mark("capped — " + cap.describe()));
		}

		lines.addAll(describe(result.sizing(), hardware));
		return List.copyOf(lines);
	}
}
