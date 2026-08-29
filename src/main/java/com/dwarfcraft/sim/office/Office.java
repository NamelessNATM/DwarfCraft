package com.dwarfcraft.sim.office;

import com.dwarfcraft.sim.race.CivTemplate;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;

import java.util.Objects;

/**
 * One office, as the thing a roster's id points at (§60, §7.4, §8.2).
 *
 * <h2>The table is shared, and it had to be</h2>
 *
 * <p>succession.md §12 carried the shape as open: per-race, per-civ-template, or shared. It is
 * shared, and the shipped data decides it rather than taste — {@code dwarfcraft:diplomat} is named
 * by two rosters. A per-template table would let the mountain diplomat and the forest diplomat hold
 * different precedence under one id, and precedence is read at fill time from the id alone, so the
 * two would have to be reconciled by whoever asked. This is T2.4b's lesson in its third form: the
 * relation is many rosters to one office, and the office is therefore its own table.
 *
 * <p><b>A registry entry rather than a Java table.</b> {@link CivTemplate#positions()} is where an
 * office comes into existence — a roster names it — and this is what the name resolves to. A pack
 * adding a roster entry has to be able to add the office it named, and a fixed list in code is a
 * place it cannot reach.
 *
 * <h2>Precedence is a number and stays a number</h2>
 *
 * <p><b>Lower is more senior; the monarch is 1.</b> Two readers, and both read the integer: the
 * pass sorts its seats <em>descending</em> so the least senior is filled first (§4.1, and it is
 * counterintuitive enough to be worth the sentence), and the candidate rejection refuses anyone
 * already holding an office of precedence at or above the target, so figures only move up (§7.4).
 *
 * <p>Not a rank enum, and not to be normalised into one. A sort and a comparison are what the two
 * readers do; an enum would give the same answers today, under the shipped rosters, and would take
 * away the one thing a pack needs — the ability to slot a new office <em>between</em> two shipped
 * ones without touching either.
 *
 * <h2>The threshold is what makes a seat real</h2>
 *
 * <p>{@link #populationThreshold()} is DF's population requirement, which is the one requirement we
 * have an input for (§8.2): Pass B sets a seat active when the settlement has crossed it, and
 * <b>never clears it</b> (§8.1). A settlement shrinking un-seats nobody, so this is a floor a
 * polity passes once and not a condition it maintains.
 *
 * <p>Zero is the ordinary declaration and means "from the founding". A civilization is never
 * headless (§S3.1), so the office its roster seats a ruler in has to declare zero — a law-making
 * office with a threshold no year-1 settlement meets is a world founded with no ruler at all.
 *
 * <p><b>There is no appointer field and there is not going to be one until there are promises.</b>
 * §7.1: tier 1 draws candidates from the appointer's own promises of office, we have none, and the
 * cascade's entry gate is an {@code else} — so an office naming an appointer is a seat filled by
 * nobody, silently, every year. The absence is guarded by a scan rather than left to reading
 * ({@code NoOfficeDeclaresAnAppointerTest}), and it re-arms on an agreement system.
 *
 * <p><b>And no superseding office, for the same kind of reason.</b> The supersession flag and Pass
 * B's skip are §8.3's, but the setter is held on a template declaring the ladder, and a ladder is a
 * data decision this entry is not the place to improvise.
 *
 * @param id the resource path the entry was loaded from, so a generated pack is indistinguishable
 *        from this one downstream (§S11.1)
 * @param precedence lower is more senior, the throne is 1, and both readers read the number
 * @param populationThreshold the settlement headcount at which this seat becomes active, sticky
 *        once crossed (§8.1). Zero means the founding
 */
public record Office(Identifier id, int precedence, int populationThreshold) {
	/** The throne's precedence, and the most senior a shipped office may be. DF's monarch is 1. */
	public static final int MOST_SENIOR = 1;

	public Office {
		Objects.requireNonNull(id, "id");

		if (precedence < MOST_SENIOR) {
			throw new IllegalArgumentException("office " + id + " declares precedence " + precedence
					+ "; lower is more senior and " + MOST_SENIOR + " is the throne, so anything "
					+ "below it is an office more senior than the ruler of the civilization that "
					+ "declared it");
		}

		if (populationThreshold < 0) {
			throw new IllegalArgumentException("office " + id + " declares a population threshold of "
					+ populationThreshold + "; a threshold is the headcount a settlement crosses to "
					+ "make the seat active (§8.2), and a negative one is a seat that was already "
					+ "active before anybody lived there — which is what 0 says");
		}
	}

	/**
	 * The codec for the file declaring {@code id}. The id is the filename, never the body — the
	 * shape every other registry in this tree has.
	 *
	 * <p><b>Both fields are required, and neither gets a default.</b> A defaulted precedence is
	 * every un-edited office tying at the same rank, which sorts stably and looks like it works; a
	 * defaulted threshold is a seat that is active because nobody said otherwise. Both readings are
	 * plausible worlds, which is exactly why the file has to say.
	 */
	public static Codec<Office> codec(Identifier id) {
		return RecordCodecBuilder.create(instance -> instance.group(
				Codec.INT.fieldOf("precedence").forGetter(Office::precedence),
				Codec.INT.fieldOf("population_threshold").forGetter(Office::populationThreshold))
				.apply(instance, (precedence, threshold) -> new Office(id, precedence, threshold)));
	}

	/**
	 * Whether this office outranks {@code other}: the comparison §7.4's rejection is written in, in
	 * one place, so that the direction is stated once.
	 */
	public boolean outranks(Office other) {
		return precedence < Objects.requireNonNull(other, "other").precedence;
	}

	/** Whether a settlement of {@code population} has met this office's requirement (§8.2). */
	public boolean isMetBy(int population) {
		return population >= populationThreshold;
	}

	/** For tooltips, screens and command output (legibility). */
	public String translationKey() {
		return "dwarfcraft.office." + id.getNamespace() + "." + id.getPath();
	}

	@Override
	public String toString() {
		return id + " (precedence " + precedence
				+ (populationThreshold == 0 ? ")" : ", from " + populationThreshold + " people)");
	}
}
