package com.dwarfcraft.command;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.history.WorldHistory;
import com.dwarfcraft.sim.history.WorldHistoryStorage;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.name.NativeRenderer;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.population.PopulationPoolStorage;
import com.dwarfcraft.sim.region.CatchUpSpan;
import com.dwarfcraft.sim.region.LevelRegionProbe;
import com.dwarfcraft.sim.region.LoadedRegion;
import com.dwarfcraft.sim.region.RegionDriver;
import com.dwarfcraft.sim.region.RegionPipeline;
import com.dwarfcraft.sim.region.RegionCharacter;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.region.RegionStateData;
import com.dwarfcraft.sim.region.RegionStateStorage;
import com.dwarfcraft.sim.region.RegionSurveyor;
import com.dwarfcraft.sim.region.SiteDraft;
import com.dwarfcraft.sim.seed.RegionSeedData;
import com.dwarfcraft.sim.seed.RegionSeedStorage;
import com.dwarfcraft.sim.skeleton.SkeletonStorage;
import com.dwarfcraft.sim.territory.Frontier;
import com.dwarfcraft.sim.territory.Territory;
import com.dwarfcraft.sim.territory.TerritoryStorage;
import com.dwarfcraft.sim.time.WorldAgeStorage;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/**
 * {@code /dwarfcraft region <x> <z>} — what is known about one region of the grid.
 *
 * <p>Coordinates are region coordinates, not block or chunk ones, and the block extent is printed
 * beside them so that the two are never confused silently. The command answers for every region,
 * including ones that have never been generated: a region is a place in a grid before it is a
 * record, and "nothing has happened here yet" is a real answer rather than an error.
 *
 * <p><b>Asking does not generate.</b> Nothing here loads, requests, or advances a region — a debug
 * command that made regions exist by being run would be reporting on itself, and region approach is
 * the only trigger (§S4.2).
 */
final class RegionCommand {
	private RegionCommand() {
	}

	static int run(CommandContext<CommandSourceStack> context) {
		CommandSourceStack source = context.getSource();
		MinecraftServer server = source.getServer();
		ServerLevel level = source.getLevel();

		RegionPos pos = new RegionPos(
				IntegerArgumentType.getInteger(context, "x"),
				IntegerArgumentType.getInteger(context, "z"));

		List<String> lines = new ArrayList<>();
		lines.add("Region " + pos.x() + "," + pos.z() + " — " + level.dimension().identifier());
		lines.add("  blocks: x " + pos.minBlockX() + ".." + pos.maxBlockX()
				+ ", z " + pos.minBlockZ() + ".." + pos.maxBlockZ()
				+ " (" + RegionPos.SIZE_BLOCKS + " wide)");
		lines.add("  chunks: x " + pos.minChunkX() + ".." + pos.maxChunkX()
				+ ", z " + pos.minChunkZ() + ".." + pos.maxChunkZ());
		lines.add("  id: " + pos.id(level.getSeed()).display());
		lines.add("  civilized: " + civilized(server, pos));
		lines.addAll(terrain(level, pos));
		lines.add("  held by: " + holders(server, pos));
		lines.add("  within reach of: " + influencers(server, pos));
		lines.add("  seed: " + seed(level, pos));

		int presentYear = WorldAgeStorage.currentYear(level);
		RegionStateData states = RegionStateStorage.get(level);
		int baseline = states.baselineFor(pos);

		// Written back and "never simulated" are different facts even when the year is the same:
		// one region owes nothing from year zero, the other owes its whole history from it (§S6.4).
		lines.add("  last simulated: " + (states.contains(pos)
				? "year " + baseline
				: "never — baseline is year " + baseline));
		lines.add("  owes: " + owed(new CatchUpSpan(baseline, presentYear)));

		lines.addAll(residency(server, pos));

		DwarfCraftCommand.send(source, lines);
		return Command.SINGLE_SUCCESS;
	}

	/**
	 * What the ground here is worth to a civilization looking for somewhere to be founded (§59.1).
	 *
	 * <p><b>Re-surveyed on the spot rather than read back, because nothing stores it.</b> The survey
	 * is a pure function of the generator and the shipped biome tags, it is consumed once at founding
	 * and no record points at it afterwards, so §S6.1's referenceability rule does not make it
	 * persistent state — the same argument that keeps a year-1 site government recomputed. One region
	 * is {@link RegionSurveyor#TILES_PER_REGION} samples, which is a command's worth of work rather
	 * than a world's.
	 *
	 * <p>Printed because region selection is a thing the player is affected by and cannot otherwise
	 * see: it decides where every civilization in the world was founded, and without this the only
	 * evidence of it is where they ended up.
	 *
	 * <p><b>Two of these four numbers are the mod's opinion and the line says so.</b> Habitable area
	 * and relief are read off Minecraft; savagery and alignment are biome tags DwarfCraft ships,
	 * because DF's fields for them have no counterpart in Minecraft's generator. A readout that
	 * presented all four in the same voice would make a judgment look like a measurement.
	 */
	private static List<String> terrain(ServerLevel level, RegionPos pos) {
		RegionCharacter character = RegionSurveyor.surveyOne(pos, LevelRegionProbe.over(level));

		List<String> lines = new ArrayList<>();

		lines.add("  habitable: " + character.size() + " of " + RegionSurveyor.TILES_PER_REGION
				+ " survey tiles, " + character.savageTiles() + " of them savage");

		// The arm that is not in force is still worth printing: the whole of the mountain rule is
		// that a range is scored by its rim and not its bulk, and a reader who sees only the number
		// in force cannot tell that the other arm exists, let alone that it was close.
		lines.add(character.mountains()
				? "  relief: mountains — scored by its rim: " + character.boundaryTiles()
						+ " tiles, " + character.savageBoundaryTiles() + " of them savage"
				: "  relief: not mountains — scored by its area; its rim would be "
						+ character.boundaryTiles() + " tiles");

		lines.add("  alignment: " + character.alignment().name().toLowerCase(java.util.Locale.ROOT)
				+ (character.alignment().aligned()
						? " — a matching founder takes DF's override here while nobody has settled it"
						: ""));

		lines.add("  worth to a founding: " + character.attractiveness()
				+ " before crowding (savagery and alignment are DwarfCraft's biome tags, not "
				+ "Minecraft's terrain)");

		return lines;
	}

	/**
	 * The Skeleton is what decides this and it is read-only to every other tier (§S4.1). Reported as
	 * unknown rather than guessed if it has not been generated, because "uncivilized" and "there is
	 * no Skeleton yet" are the two answers that look identical and mean opposite things.
	 */
	private static String civilized(MinecraftServer server, RegionPos pos) {
		try {
			return SkeletonStorage.get(server).isCivilized(pos) ? "yes" : "no";
		} catch (IllegalStateException notGenerated) {
			return "unknown — the Skeleton is not generated yet";
		}
	}

	/**
	 * Which civilizations hold this region — the ones whose own settlements stand in it (§S3.4).
	 *
	 * <p><b>Two lines rather than one, because there are two claims and they are not the same
	 * claim.</b> Ground held is where a civilization is; reach is how far it is felt, and the second
	 * is 169 regions wide where the first is one. A readout that printed a single "claimed by" would
	 * have to pick, and either pick is a lie about the other index (§S3.4.3).
	 */
	private static String holders(MinecraftServer server, RegionPos pos) {
		Territory territory = TerritoryStorage.territory(server);

		return name(server, territory.claimants(pos), civ -> "");
	}

	/**
	 * Which civilizations reach this region (§S3.4), by name, so that a claim is inspectable in-game
	 * rather than only in the save.
	 *
	 * <p><b>More than one is an ordinary answer and the line does not pick between them.</b> Claims
	 * overlap freely and nothing resolves the overlap — printing a single owner would be inventing a
	 * contest step the simulation does not have.
	 *
	 * <p>A civilization is marked when this region is on the edge of <em>its</em> reach (§S3.4, T3.4).
	 * That is per claim rather than for the region, because a neighbour claimed by somebody else is
	 * still ground you do not hold: one region can be interior to one claim and frontier to another.
	 * Derived on the spot — there is no frontier store to read (see {@link Frontier}).
	 */
	private static String influencers(MinecraftServer server, RegionPos pos) {
		Territory territory = TerritoryStorage.territory(server);

		return name(server, territory.influencers(pos), civ -> Frontier.bounds(territory, civ, pos)
				? " [frontier — borders on unclaimed ground]"
				: "");
	}

	/** Civilizations by name in their own tongue, with whatever the line wants to say about each. */
	private static String name(MinecraftServer server, List<CivId> civs,
			Function<CivId, String> note) {
		if (civs.isEmpty()) {
			return "nobody";
		}

		WorldHistory history = WorldHistoryStorage.history(server);
		List<String> names = new ArrayList<>(civs.size());

		for (CivId civ : civs) {
			names.add(history.civilization(civ)
					.map(civilization -> render(civilization.name()) + " (" + civ.display() + ")")
					.orElseGet(civ::display) + note.apply(civ));
		}

		return String.join(", ", names);
	}

	/** A civilization's name in its own tongue, the way {@code /dwarfcraft figure} prints one. */
	private static String render(Name name) {
		return new NativeRenderer(DwarfCraft.grammarLoader().grammar(),
				DwarfCraft.languageLoader().languages(),
				DwarfCraft.lexiconLoader().lexicon()).render(name);
	}

	private static String seed(ServerLevel level, RegionPos pos) {
		RegionSeedData seeds = RegionSeedStorage.get(level);
		long value = seeds.seedFor(level.getSeed(), pos.x(), pos.z());
		return value + (seeds.isPinned(pos.x(), pos.z()) ? " (pinned, §S5.2)" : " (derived, §S5.1)");
	}

	private static String owed(CatchUpSpan span) {
		return span.isEmpty()
				? "nothing"
				: span.years() + " years (" + span.fromYear() + " → " + span.toYear() + ")";
	}

	/**
	 * What the region holds right now, if it is resident. A region that is not is not a problem to
	 * report — it is the common case, and re-entering re-derives it (§S6.3).
	 */
	private static List<String> residency(MinecraftServer server, RegionPos pos) {
		RegionDriver driver = RegionPipeline.driver(server);

		if (driver == null) {
			return List.of("  resident: unknown — the pipeline is not started");
		}

		Optional<LoadedRegion> loaded = driver.resident(pos);

		if (loaded.isEmpty()) {
			return List.of("  resident: no (" + driver.residentCount() + " other regions are)");
		}

		LoadedRegion region = loaded.get();
		List<String> lines = new ArrayList<>();
		lines.add("  resident: yes, " + (region.state().isDirty()
				? "dirty — a drop would have to write it back (§S6.3)"
				: "clean — a drop would re-derive it (§S6.3)"));
		lines.add("  sites: " + region.content().sites().size()
				+ ", figures committed by the last pass: " + region.content().figures().size());

		PopulationPoolData pools = PopulationPoolStorage.get(server);

		for (SiteDraft site : region.content().sites()) {
			lines.add("    " + site.id().display() + " — " + site.race() + " headcount "
					+ pools.population(site.id()) + "/" + pools.base(site.id())
					+ ", withdrawn " + pools.withdrawn(site.id()));
		}

		return lines;
	}
}
