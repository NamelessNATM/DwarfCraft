package com.dwarfcraft.sim.sizing;

import com.dwarfcraft.sim.time.WorldAge;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * What the player asked the world to be, as four numbers (§S7.1b, §S3.2.1).
 *
 * <p><b>The whole of the founding's cost is in here.</b> Size sets the boundary, density sets how
 * full it is, and pre-history length sets how long it has been full for. Everything the sizing menu
 * shows — dimensions, civilizations, sites, generation time, save size — is derived from these
 * by {@link SizingEstimate}, and nothing else feeds it. That is what makes §S8.1's argument
 * true: total figure count is a function of parameters set at creation and cannot grow past them
 * during play.
 *
 * <p><b>The fourth is the odd one, and its absence is a value.</b> The other three always say
 * something; {@link #civilizations} is empty until somebody turns it, and empty means "whatever the
 * world size implies" ({@link CivilizationCount#defaultFor}). It is not stored as the derived
 * number because the two are different answers: a world that asked for the default should get the
 * default the build ships, and a world that asked for nine should get nine even after the default
 * moves. Only the second is a decision the player made.
 *
 * <p><b>Pre-history is part of the sizing, not a neighbour of it.</b> It arrives from its own game
 * rule and is captured separately by {@code WorldAgeStorage}, because the calendar's origin has to
 * be the world's own record rather than a field of a sizing struct. It is carried here as well
 * because an estimate that ignored it would be wrong by an order of magnitude at exactly the corner
 * that matters (§S7.1c) — a 500-year crowded world and a 50-year crowded world are very different
 * files, and a menu that showed them the same number would be lying at the only moment the number
 * is worth anything.
 *
 * <p>Persisted inside the {@link com.dwarfcraft.sim.skeleton.Skeleton}, which is where the rest of
 * the world's founding record lives and which already has the version discipline this needs.
 */
public record WorldSizing(WorldSize size, CivDensity density, int preHistoryYears,
		OptionalInt civilizations) {
	/**
	 * The most players the multiplayer collapse will size a world for. Not a limit on how many can
	 * join — nothing here gates connections — but the point past which the world stops growing,
	 * because {@link WorldSize#LARGE} is the largest extent the Skeleton can encode. Above it the
	 * derivation reports a {@link SizingCap} rather than silently returning the same world.
	 */
	public static final int MAX_SIZED_PLAYERS = 200;

	public static final MapCodec<WorldSizing> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
			WorldSize.CODEC.fieldOf("size").forGetter(WorldSizing::size),
			CivDensity.CODEC.fieldOf("density").forGetter(WorldSizing::density),
			Codec.INT.fieldOf("preHistoryYears").forGetter(WorldSizing::preHistoryYears),
			// An untouched dial is an absent field rather than a sentinel: every value in
			// CivilizationCount's range is a world somebody could have asked for, including zero.
			Codec.INT.optionalFieldOf("civilizations").xmap(
					optional -> optional.map(OptionalInt::of).orElseGet(OptionalInt::empty),
					asked -> asked.isPresent() ? Optional.of(asked.getAsInt()) : Optional.<Integer>empty())
					.forGetter(WorldSizing::civilizations))
			.apply(instance, WorldSizing::new));

	public WorldSizing {
		Objects.requireNonNull(size, "size");
		Objects.requireNonNull(density, "density");
		Objects.requireNonNull(civilizations, "civilizations");

		if (preHistoryYears < 0 || preHistoryYears > WorldAge.MAX_PRE_HISTORY_YEARS) {
			throw new IllegalArgumentException("a pre-history of " + preHistoryYears + " years is "
					+ "outside 0.." + WorldAge.MAX_PRE_HISTORY_YEARS + "; clamp with WorldSizing.of");
		}

		if (civilizations.isPresent() && !CivilizationCount.isInRange(civilizations.getAsInt())) {
			throw new IllegalArgumentException("a world of " + civilizations.getAsInt()
					+ " civilizations is outside " + CivilizationCount.NONE + ".."
					+ CivilizationCount.MAX + "; clamp with WorldSizing.of");
		}
	}

	/**
	 * This sizing with the civilization dial untouched, which is the ordinary case: three dials
	 * chosen and the fourth left to the world's size.
	 */
	public WorldSizing(WorldSize size, CivDensity density, int preHistoryYears) {
		this(size, density, preHistoryYears, OptionalInt.empty());
	}

	/**
	 * The sizing the dials are asking for, with anything out of range clamped and reported.
	 *
	 * <p>The values arrive from game rules, which are hand-editable and which an operator can set to
	 * anything the argument type allows. A world is not worth refusing to open over one, so this
	 * clamps — and hands back what it clamped, so nothing about the clamp is silent.
	 */
	public static Result of(WorldSize size, CivDensity density, int preHistoryYears) {
		return of(size, density, preHistoryYears, OptionalInt.empty());
	}

	/** The same, with a civilization count the player asked for instead of the size-derived one. */
	public static Result of(WorldSize size, CivDensity density, int preHistoryYears,
			OptionalInt civilizations) {
		List<SizingCap> caps = new ArrayList<>();
		int years = Math.clamp(preHistoryYears, 0, WorldAge.MAX_PRE_HISTORY_YEARS);

		if (years != preHistoryYears) {
			caps.add(new SizingCap("pre-history", preHistoryYears + " years", years + " years",
					"a region pays its whole founding span in one pass, and "
							+ WorldAge.MAX_PRE_HISTORY_YEARS + " years is the ceiling on that pass"));
		}

		OptionalInt asked = civilizations;

		if (asked.isPresent() && !CivilizationCount.isInRange(asked.getAsInt())) {
			int clamped = Math.clamp(asked.getAsInt(), CivilizationCount.NONE, CivilizationCount.MAX);

			// Two directions and two reasons. The ceiling is the placement pool's; the floor is that
			// there is no world with fewer civilizations than none, and a negative count is not the
			// way to say "leave it to the world size" — that is the absent dial, not a number.
			caps.add(new SizingCap("civilizations",
					asked.getAsInt() + " civilizations", clamped + " civilizations",
					clamped == CivilizationCount.MAX
							? "a race leaves the placement pool once 100 civilizations of it exist "
									+ "(§S3.2.2), and this build ships three peoples that can found one"
							: "no world founds fewer civilizations than none; an untouched dial is "
									+ "the absence of a count rather than a negative one"));
			asked = OptionalInt.of(clamped);
		}

		return new Result(new WorldSizing(size, density, years, asked), List.copyOf(caps));
	}

	/** The sizing a world gets when nobody touches a dial. */
	public static WorldSizing defaults(int preHistoryYears) {
		return of(WorldSize.DEFAULT, CivDensity.DEFAULT, preHistoryYears).sizing();
	}

	/**
	 * How many civilizations this world founds with: what was asked for, or what the size implies.
	 *
	 * <p>The one place the two are reconciled, so that no caller has to remember which of them it is
	 * holding. It is the seed of {@code CivPlacement}'s countdown (T3.1): the founding asks for this
	 * many civilizations and seats every one of them, so the menu's number and the world's are the
	 * same number rather than two that agree by inspection.
	 *
	 * <p><b>And it is honoured at every world size</b> (F1.2). It used to be one civilization per
	 * civilized region, which meant a dial larger than the extent was refused at world creation; a
	 * crowded region is now seated again at a quartered score rather than excluded, so there is no
	 * sizing a player can ask for that the founding then falls short of.
	 */
	public int civilizationCount() {
		return civilizations.orElseGet(() -> CivilizationCount.defaultFor(shape()));
	}

	/**
	 * The multiplayer collapse: one knob, expected players, and the rest derived from it.
	 *
	 * <p><b>Density is held constant and size does the moving.</b> A server for forty people should
	 * be a bigger world than a server for four and just as full — spreading the same civilization
	 * over more ground would give the larger group a world that felt emptier the more of them there
	 * were, which is the opposite of what asking for more players means. So a bigger world is
	 * fuller: more regions at the same sites-per-region is more sites, more civilizations and more
	 * figures, all of it derived from the one number a host actually knows.
	 *
	 * <p>The ladder is the size ladder — there are three worlds to choose between, so the collapse
	 * is a mapping onto three bands rather than a formula pretending to finer resolution than the
	 * thing it drives.
	 */
	public static Result forPlayers(int expectedPlayers, int preHistoryYears) {
		return forPlayers(expectedPlayers, preHistoryYears, OptionalInt.empty());
	}

	/**
	 * The same collapse, carrying a civilization count the host asked for.
	 *
	 * <p>The count is <em>not</em> derived from the player number, and that is deliberate: the
	 * collapse moves size and holds density, so what a host gets is a bigger, equally full world,
	 * and the civilization default follows the size it produced. A host who wants more peoples in
	 * their world says so on the dial; a host who says nothing gets what their world's size implies.
	 */
	public static Result forPlayers(int expectedPlayers, int preHistoryYears,
			OptionalInt civilizations) {
		List<SizingCap> caps = new ArrayList<>();
		int players = Math.max(1, expectedPlayers);

		if (expectedPlayers > MAX_SIZED_PLAYERS) {
			caps.add(new SizingCap("expected players", expectedPlayers + " players",
					MAX_SIZED_PLAYERS + " players",
					"the civilized world stops growing at " + WorldSize.LARGE.getSerializedName()
							+ "; more players share the same map rather than getting more of it"));
			players = MAX_SIZED_PLAYERS;
		}

		WorldSize size = players <= 4 ? WorldSize.SMALL
				: players <= 24 ? WorldSize.MEDIUM
				: WorldSize.LARGE;

		Result derived = of(size, CivDensity.DEFAULT, preHistoryYears, civilizations);
		List<SizingCap> all = new ArrayList<>(caps);
		all.addAll(derived.caps());

		return new Result(derived.sizing(), List.copyOf(all));
	}

	/** What this world costs and what it contains. Derived, never stored. */
	public SizingEstimate estimate() {
		return SizingEstimate.of(this);
	}

	/** The half of this the Skeleton persists. See {@link WorldShape} for why it is only a half. */
	public WorldShape shape() {
		return new WorldShape(size, density);
	}

	/**
	 * A sizing and everything the model refused to give while producing it.
	 *
	 * <p>Two fields rather than a sizing with a caps list on it, because the caps are a fact about
	 * one derivation and not about the world: two dials that clamp to the same sizing produce the
	 * same world, and a stored sizing that remembered how it was reached would make the save
	 * disagree with itself about what it is.
	 */
	public record Result(WorldSizing sizing, List<SizingCap> caps) {
		public Result {
			Objects.requireNonNull(sizing, "sizing");
			caps = List.copyOf(caps);
		}

		public boolean wasCapped() {
			return !caps.isEmpty();
		}
	}

	@Override
	public String toString() {
		return size.getSerializedName() + "/" + density.getSerializedName() + " over "
				+ preHistoryYears + " years, " + civilizationCount() + " civilizations"
				+ (civilizations.isPresent() ? "" : " (derived)");
	}
}
