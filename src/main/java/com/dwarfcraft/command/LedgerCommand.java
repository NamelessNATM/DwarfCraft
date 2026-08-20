package com.dwarfcraft.command;

import com.dwarfcraft.sim.artifact.ArtifactLedgerStorage;
import com.dwarfcraft.sim.claim.ClaimLedgerStorage;
import com.dwarfcraft.sim.figure.FigureLedgerStorage;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.population.PopulationPoolStorage;
import com.dwarfcraft.sim.region.RegionDriver;
import com.dwarfcraft.sim.region.RegionPipeline;
import com.dwarfcraft.sim.region.RegionStateStorage;
import com.dwarfcraft.sim.seed.RegionSeedStorage;
import com.dwarfcraft.sim.skeleton.Skeleton;
import com.dwarfcraft.sim.skeleton.SkeletonStorage;
import com.dwarfcraft.sim.work.ContentLedgerStorage;
import com.dwarfcraft.sim.work.CopyLedgerStorage;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.List;

/**
 * {@code /dwarfcraft ledger} — how much of each thing the world has recorded.
 *
 * <p>Grouped by where the records actually live (§S6.2), because that is the fact most often got
 * wrong from outside: the four global ledgers are always resident and answer wherever the caller is
 * standing, while region state and seed pins are per level and belong to the dimension the command
 * was run in. Printing them in one undifferentiated block would imply a uniformity that is not
 * there.
 */
final class LedgerCommand {
	private LedgerCommand() {
	}

	static int run(CommandContext<CommandSourceStack> context) {
		CommandSourceStack source = context.getSource();
		MinecraftServer server = source.getServer();
		ServerLevel level = source.getLevel();

		List<String> lines = new ArrayList<>();

		lines.add("Global ledgers (always resident, §S6.2)");
		lines.add("  figures: " + FigureLedgerStorage.figures(server).size());
		lines.add("  tombstones: " + FigureLedgerStorage.tombstones(server).size());
		lines.add("  written works: " + ContentLedgerStorage.content(server).size());
		lines.add("  copy events: " + CopyLedgerStorage.copies(server).size() + " over "
				+ CopyLedgerStorage.copies(server).workCount() + " works (§2.1 — the count is this "
				+ "log, not a field)");
		lines.add("  locatable objects: " + ArtifactLedgerStorage.artifacts(server).size()
				+ ", displaced " + ArtifactLedgerStorage.artifacts(server).displacementCount()
				+ " times (§2.4 — where a thing came from is this log, not a field)");
		lines.add("  claims: " + ClaimLedgerStorage.claims(server).size());

		PopulationPoolData pools = PopulationPoolStorage.get(server);
		lines.add("Statistical layer (§S3.1)");
		lines.add("  sites: " + pools.siteCount() + ", headcount: " + headcount(pools)
				+ " of " + founded(pools) + " founded");

		lines.add("Skeleton (§S4.1)");
		lines.add("  " + skeleton(server));

		lines.add("Per level — " + level.dimension().identifier());
		lines.add("  regions with a simulated baseline: " + RegionStateStorage.get(level).size());
		lines.add("  seed pins (§S5.2): " + RegionSeedStorage.get(level).pinCount());

		lines.add("Pipeline (overworld, §S4.5)");
		lines.add("  " + pipeline(server));

		DwarfCraftCommand.send(source, lines);
		return Command.SINGLE_SUCCESS;
	}

	/**
	 * The Skeleton is generated on server start and asking for it before that throws, so the miss is
	 * reported rather than propagated: a command that crashes on a world mid-startup tells whoever
	 * ran it less than one that says which tier is not there yet.
	 */
	private static String skeleton(MinecraftServer server) {
		try {
			Skeleton skeleton = SkeletonStorage.get(server);
			return "world seed " + skeleton.worldSeed() + ", " + skeleton.extent().size()
					+ " civilized regions within radius " + skeleton.extent().radiusRegions();
		} catch (IllegalStateException notGenerated) {
			return "not generated yet";
		}
	}

	private static String pipeline(MinecraftServer server) {
		RegionDriver driver = RegionPipeline.driver(server);

		if (driver == null) {
			return "not started";
		}

		RegionDriver.Counts counts = driver.counts();
		return "resident " + driver.residentCount() + ", in flight " + driver.inFlightCount()
				+ ", ready " + driver.readyCount() + "; lifetime submitted " + counts.submitted()
				+ ", installed " + counts.installed() + ", failed " + counts.failed();
	}

	private static int headcount(PopulationPoolData pools) {
		int total = 0;

		for (PopulationPoolData.SitePool pool : pools.pools()) {
			total += pool.current();
		}

		return total;
	}

	/** What the world's settlements were founded to hold — the write-once half of the pair (§59.5). */
	private static int founded(PopulationPoolData pools) {
		int total = 0;

		for (PopulationPoolData.SitePool pool : pools.pools()) {
			total += pool.base();
		}

		return total;
	}
}
