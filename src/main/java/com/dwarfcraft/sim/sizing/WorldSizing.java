package com.dwarfcraft.sim.sizing;

import com.dwarfcraft.sim.time.WorldAge;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * What the player asked the world to be, as three numbers (§S7.1b).
 *
 * <p><b>The whole of the founding's cost is in here.</b> Size sets the boundary, density sets how
 * full it is, and pre-history length sets how long it has been full for. Everything the sizing menu
 * shows — dimensions, civilizations, sites, generation time, save size — is derived from these
 * three by {@link SizingEstimate}, and nothing else feeds it. That is what makes §S8.1's argument
 * true: total figure count is a function of parameters set at creation and cannot grow past them
 * during play.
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
public record WorldSizing(WorldSize size, CivDensity density, int preHistoryYears) {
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
			Codec.INT.fieldOf("preHistoryYears").forGetter(WorldSizing::preHistoryYears))
			.apply(instance, WorldSizing::new));

	public WorldSizing {
		Objects.requireNonNull(size, "size");
		Objects.requireNonNull(density, "density");

		if (preHistoryYears < 0 || preHistoryYears > WorldAge.MAX_PRE_HISTORY_YEARS) {
			throw new IllegalArgumentException("a pre-history of " + preHistoryYears + " years is "
					+ "outside 0.." + WorldAge.MAX_PRE_HISTORY_YEARS + "; clamp with WorldSizing.of");
		}
	}

	/**
	 * The sizing the dials are asking for, with anything out of range clamped and reported.
	 *
	 * <p>The values arrive from game rules, which are hand-editable and which an operator can set to
	 * anything the argument type allows. A world is not worth refusing to open over one, so this
	 * clamps — and hands back what it clamped, so nothing about the clamp is silent.
	 */
	public static Result of(WorldSize size, CivDensity density, int preHistoryYears) {
		List<SizingCap> caps = new ArrayList<>();
		int years = Math.clamp(preHistoryYears, 0, WorldAge.MAX_PRE_HISTORY_YEARS);

		if (years != preHistoryYears) {
			caps.add(new SizingCap("pre-history", preHistoryYears + " years", years + " years",
					"a region pays its whole founding span in one pass, and "
							+ WorldAge.MAX_PRE_HISTORY_YEARS + " years is the ceiling on that pass"));
		}

		return new Result(new WorldSizing(size, density, years), List.copyOf(caps));
	}

	/** The sizing a world gets when nobody touches a dial. */
	public static WorldSizing defaults(int preHistoryYears) {
		return of(WorldSize.DEFAULT, CivDensity.DEFAULT, preHistoryYears).sizing();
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

		Result derived = of(size, CivDensity.DEFAULT, preHistoryYears);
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
				+ preHistoryYears + " years";
	}
}
