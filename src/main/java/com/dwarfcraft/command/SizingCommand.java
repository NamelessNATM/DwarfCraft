package com.dwarfcraft.command;

import com.dwarfcraft.registry.ModRegistries;
import com.dwarfcraft.sim.history.FoundingOutcomeStorage;
import com.dwarfcraft.sim.sizing.Feasibility;
import com.dwarfcraft.sim.sizing.Grounding;
import com.dwarfcraft.sim.sizing.Hardware;
import com.dwarfcraft.sim.sizing.SizingCap;
import com.dwarfcraft.sim.sizing.SizingEstimate;
import com.dwarfcraft.sim.sizing.WorldShape;
import com.dwarfcraft.sim.sizing.WorldSizing;
import com.dwarfcraft.sim.skeleton.Skeleton;
import com.dwarfcraft.sim.skeleton.SkeletonStorage;
import com.dwarfcraft.sim.time.WorldAgeStorage;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * {@code /dwarfcraft sizing} — what this world was created as, what that works out to, and what the
 * machine it is running on makes of it.
 *
 * <p><b>The captured sizing, not the game rules.</b> Both are printed, and the difference between
 * them is the point: the dials are read once, at creation, and are only a record of what was asked
 * for afterwards. An operator who sets {@code civ_density} on a standing world and waits for
 * settlements to appear is otherwise waiting on nothing, with no way to find that out. This is the
 * same disagreement report {@code WorldAgeStorage} makes for the year dial, moved somewhere a
 * player can read it instead of a log nobody opens.
 *
 * <p>The detected hardware goes here as well, because this is the command a bug report should be
 * asked to paste: "founding took forever" is unactionable without the heap it took forever in.
 *
 * <p><b>And every line says which kind of number it is</b> ({@link Grounding}). This report is the
 * one that reads a founded world — its extent is measured — while everything under it is projected
 * and one term of it is produced by nothing at all. A paste of this into a bug report or a changelog
 * has to survive being read months later by someone who was not here, which the version without
 * markers did not: a projected civilization count out of this shape of report was written up as a
 * founding result.
 */
final class SizingCommand {
	private SizingCommand() {
	}

	static int run(CommandContext<CommandSourceStack> context) {
		CommandSourceStack source = context.getSource();
		MinecraftServer server = source.getServer();

		Skeleton skeleton = SkeletonStorage.get(server);
		int years = WorldAgeStorage.age(server).preHistoryYears();
		WorldSizing captured = skeleton.shape().over(years);
		SizingEstimate estimate = captured.estimate();

		Hardware hardware = Hardware.detect(server.getWorldPath(LevelResource.ROOT));
		Feasibility.Assessment feasibility = Feasibility.assess(estimate, hardware);

		List<String> lines = new ArrayList<>();
		Set<Grounding> used = EnumSet.noneOf(Grounding.class);

		lines.add("World sizing — " + captured);
		add(lines, used, Grounding.AS_SET, "  boundary: " + estimate.blocksAcross() + " x "
				+ estimate.blocksAcross() + " blocks, radius " + estimate.radiusRegions()
				+ " regions");

		// The world's own extent, and the estimate on its own line under it. Frontier membership is
		// a per-region draw, so the two never match exactly; a wide gap means the menu and the
		// generator have come apart, and this is where anyone would look for that. They are two
		// lines rather than one because they are two kinds of number — this command is the only
		// readout with a real measurement in it, and pairing it with a prediction inside one
		// sentence is what made the founding line in the changelog unreadable after the fact.
		add(lines, used, Grounding.MEASURED, "  civilized regions: " + skeleton.extent().size()
				+ " of " + estimate.regionsInRadius());
		add(lines, used, Grounding.FROM_MODEL, "    the menu estimated "
				+ estimate.civilizedRegions());

		// Derived rather than recalled: the Skeleton stores the shape and not the request, so this is
		// what this world's size implies. What it actually got is the line under it, and the two are
		// separated for the reason the extent and its estimate are — one is a dial and one is a
		// result, and the changelog has already been misread once by a report that ran them together.
		add(lines, used, Grounding.AS_SET, "  civilizations: " + estimate.civilizations());

		// D11, and the whole of F4.2: a world that seated fewer civilizations than it was asked for
		// says so here, with the reason, to whoever is looking at the numbers. A world founded before
		// this record existed has none and this line is absent — which is a different statement from
		// "it fell short by zero", and neither is worth inventing on the other's behalf.
		FoundingOutcomeStorage.of(server).ifPresent(outcome ->
				add(lines, used, Grounding.MEASURED, "    its founding seated "
						+ outcome.describe()));

		add(lines, used, Grounding.FROM_MODEL, "  sites: " + estimate.sites());
		add(lines, used, Grounding.FROM_MEASURED_RATES, "  figures: " + estimate.describeFigures());
		add(lines, used, Grounding.FROM_MEASURED_RATES,
				"  world data: " + estimate.describeWorldData());
		add(lines, used, Grounding.FROM_MODEL, "  founding: "
				+ estimate.generationTime().description() + " (" + estimate.scopeYears()
				+ " scope-years)");

		add(lines, used, Grounding.MEASURED, "  this machine: " + hardware.describe());
		add(lines, used, Grounding.FROM_MODEL, "  feasibility: " + feasibility.band().description()
				+ " — " + feasibility.reason());

		feasibility.recommendedMaximum().ifPresent(recommended -> {
			if (!feasibility.isComfortable()) {
				add(lines, used, Grounding.FROM_MODEL, "    largest comfortable world at " + years
						+ " years: " + recommended.shape());
			}
		});

		if (!feasibility.isComfortable() && feasibility.recommendedMaximum().isEmpty()) {
			add(lines, used, Grounding.FROM_MODEL,
					"    no world on the ladder is comfortable on this machine at " + years
							+ " years; a shorter pre-history is the dial with the most room in it");
		}

		lines.addAll(rules(server, used));

		// Last, and only the markers this report actually used: a legend explaining kinds of number
		// the operator was never shown is noise in a paste-into-a-bug-report command.
		for (Grounding grounding : Grounding.values()) {
			if (used.contains(grounding)) {
				lines.add("  " + grounding.legend());
			}
		}

		DwarfCraftCommand.send(source, lines);
		return Command.SINGLE_SUCCESS;
	}

	/**
	 * What the dials say now, and whether that is still what the world is.
	 *
	 * <p>A world created before the sizing menu existed has a reconstructed shape
	 * ({@link WorldShape#reconstructed}), which will nearly always disagree with the defaults the
	 * rules report. That is not a warning about anything — it is what an old world looks like — so
	 * the line says what it is rather than implying somebody changed something.
	 */
	private static List<String> rules(MinecraftServer server, Set<Grounding> used) {
		WorldSizing.Result now = ModRegistries.sizingFrom(server.getGameRules());
		Skeleton skeleton = SkeletonStorage.get(server);
		int years = WorldAgeStorage.age(server).preHistoryYears();

		List<String> lines = new ArrayList<>();
		add(lines, used, Grounding.AS_SET, "  game rules now: " + now.sizing());

		if (!now.sizing().shape().equals(skeleton.shape()) || now.sizing().preHistoryYears() != years) {
			lines.add("    these disagree with what this world was created with, and the world wins:");
			lines.add("    the extent is already generated and every record is dated against the");
			lines.add("    captured age. Changing the rules now affects nothing here.");
		}

		for (SizingCap cap : now.caps()) {
			add(lines, used, Grounding.AS_SET, "    capped — " + cap.describe());
		}

		return lines;
	}

	/**
	 * One reported line, marked with what it rests on.
	 *
	 * <p>This command is the one sizing surface with a genuine measurement in it — a founded world's
	 * own extent — sitting beside projections and beside one number nothing produces at all. That
	 * mixture is exactly what reached the changelog as a founding measurement, so every line here
	 * names its kind, and a line that has not named one cannot be added.
	 */
	private static void add(List<String> lines, Set<Grounding> used, Grounding grounding,
			String line) {
		used.add(grounding);
		lines.add(grounding.mark(line));
	}
}
