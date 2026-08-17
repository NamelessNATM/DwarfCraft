package com.dwarfcraft.command;

import com.dwarfcraft.registry.ModRegistries;
import com.dwarfcraft.sim.sizing.Feasibility;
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
import java.util.List;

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
		lines.add("World sizing — " + captured);
		lines.add("  boundary: " + estimate.blocksAcross() + " x " + estimate.blocksAcross()
				+ " blocks, radius " + estimate.radiusRegions() + " regions");

		// The world's own extent first and the estimate beside it. Frontier membership is a
		// per-region draw, so the two never match exactly; a wide gap means the menu and the
		// generator have come apart, and this is where anyone would look for that.
		lines.add("  civilized regions: " + skeleton.extent().size() + " of "
				+ estimate.regionsInRadius() + " (the menu estimated " + estimate.civilizedRegions()
				+ ")");
		// Derived rather than recalled: the Skeleton stores the shape and not the request, because
		// once civilizations are placed the roster is the record of how many there are. Nothing
		// places them yet, so this is what this world's size implies and not what it holds.
		lines.add("  civilizations: " + estimate.civilizations()
				+ " (derived from the size; nothing places them yet)");
		lines.add("  sites: " + estimate.sites());
		lines.add("  figures: " + estimate.describeFigures());
		lines.add("  world data: " + estimate.describeWorldData());
		lines.add("  founding: " + estimate.generationTime().description() + " ("
				+ estimate.scopeYears() + " scope-years)");

		// Said out loud rather than left for someone to infer from the width of the ranges above.
		lines.add("  figures and world data are ranges because the population model is provisional:");
		lines.add("    no History system exists to measure, so the estimate spans the census model");
		lines.add("    and the hottest region-scale run observed. They narrow when there is a real");
		lines.add("    pass to measure.");

		lines.add("  this machine: " + hardware.describe());
		lines.add("  feasibility: " + feasibility.band().description() + " — " + feasibility.reason());

		feasibility.recommendedMaximum().ifPresent(recommended -> {
			if (!feasibility.isComfortable()) {
				lines.add("    largest comfortable world at " + years + " years: "
						+ recommended.shape());
			}
		});

		if (!feasibility.isComfortable() && feasibility.recommendedMaximum().isEmpty()) {
			lines.add("    no world on the ladder is comfortable on this machine at " + years
					+ " years; a shorter pre-history is the dial with the most room in it");
		}

		lines.addAll(rules(server));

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
	private static List<String> rules(MinecraftServer server) {
		WorldSizing.Result now = ModRegistries.sizingFrom(server.getGameRules());
		Skeleton skeleton = SkeletonStorage.get(server);
		int years = WorldAgeStorage.age(server).preHistoryYears();

		List<String> lines = new ArrayList<>();
		lines.add("  game rules now: " + now.sizing());

		if (!now.sizing().shape().equals(skeleton.shape()) || now.sizing().preHistoryYears() != years) {
			lines.add("    these disagree with what this world was created with, and the world wins:");
			lines.add("    the extent is already generated and every record is dated against the");
			lines.add("    captured age. Changing the rules now affects nothing here.");
		}

		for (SizingCap cap : now.caps()) {
			lines.add("    capped — " + cap.describe());
		}

		return lines;
	}
}
