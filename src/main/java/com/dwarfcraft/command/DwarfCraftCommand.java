package com.dwarfcraft.command;

import com.dwarfcraft.sim.history.WorldFounding;
import com.dwarfcraft.sim.time.WorldAge;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * {@code /dwarfcraft} — the window onto simulation state.
 *
 * <p>Legibility is a design rule, not a convenience: every simulated state a player can be affected
 * by has to be inspectable in-game. Almost nothing in the substrate is rendered anywhere yet, so
 * until screens and tooltips exist this command is the whole of that surface.
 *
 * <p><b>Read-only, and structurally so, with two stated exceptions.</b> No subcommand writes to a
 * store, marks anything dirty, mints a figure, pins, evicts or forces a load —
 * {@code ReadOnlyCommandTest} reads this package's source and fails on the commit that introduces
 * one. There is still no {@code mint} subcommand: a figure mint has exactly one door (§S3.2), and a
 * debug path beside it would be a second one.
 *
 * <p>The first exception is {@code content remove} ({@link ContentCommand}), which §2.7 requires an
 * operator to be able to perform and which nothing else in the game can do.
 *
 * <p>The second is {@code debug name} ({@link DebugCommand}), and it is a different kind of
 * exception: it adds no door, it walks through one. The artifact mint takes an {@code ItemStack} and
 * so cannot be reached from the plain test suite at all, which left Artifacts §1 guarded by source
 * scans and exercised by nothing. This is where it is exercised.
 *
 * <p>Both are named in that test one call at a time rather than exempted, both carry their own
 * permission level, and they are the only branches here that announce themselves to the other
 * operators.
 *
 * <p><b>Targets are ids, not entities.</b> No villager carries a {@link
 * com.dwarfcraft.sim.id.FigureId} yet, so an entity-targeted lookup would return nothing for every
 * villager in the world and read as a broken command rather than as an accurate report of an
 * unwired resolver. Entity targeting arrives with the resolver that would make it truthful.
 */
public final class DwarfCraftCommand {
	private DwarfCraftCommand() {
	}

	/** Registered once, at mod init. */
	public static void register() {
		CommandRegistrationCallback.EVENT.register(
				(dispatcher, context, selection) -> register(dispatcher));
	}

	private static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("dwarfcraft")
				// Gamemaster is vanilla permission level 2. Gated at all because these reports name
				// things — sites, lineages, what a region owes — that a player is meant to learn by
				// playing; not gated higher because reading state cannot break a save.
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(Commands.literal("ledger")
						.executes(founded(LedgerCommand::run)))
				.then(Commands.literal("region")
						.then(Commands.argument("x", IntegerArgumentType.integer())
								.then(Commands.argument("z", IntegerArgumentType.integer())
										.executes(founded(RegionCommand::run)))))
				.then(Commands.literal("figure")
						// Greedy rather than a word: the display form of an id carries a colon, which
						// brigadier will not read unquoted, and asking an admin to quote the string
						// they just copied out of a log is a papercut. It is the last argument, so
						// greediness costs nothing.
						.then(Commands.argument("id", StringArgumentType.greedyString())
								.executes(founded(FigureCommand::run))))
				.then(Commands.literal("journal")
						// Greedy for the same reason the figure lookup above is: the display form of
						// an id carries a colon, which brigadier will not read unquoted.
						.then(Commands.argument("id", StringArgumentType.greedyString())
								.executes(founded(JournalCommand::run))))
				.then(Commands.literal("claims")
						// One greedy argument holding "<holder> <subject>", for the same reason the
						// figure id above is greedy and then some: both halves carry a colon, which
						// brigadier will not read unquoted, and only the last argument may be greedy.
						.then(Commands.argument("query", StringArgumentType.greedyString())
								.executes(founded(ClaimsCommand::run))))
				.then(Commands.literal("content")
						// The one branch that writes, and the one that carries a permission of its
						// own: the reports are level 2 because reading cannot break a save, and this
						// removes a record permanently (§2.7).
						.requires(Commands.hasPermission(Commands.LEVEL_ADMINS))
						.then(Commands.literal("remove")
								// Greedy for the same reason the figure lookup is: the display form of
								// an id carries a colon, which brigadier will not read unquoted.
								.then(Commands.argument("id", StringArgumentType.greedyString())
										.executes(founded(ContentCommand::remove)))))
				.then(Commands.literal("debug")
						// Level 3 like the removal and above the reports: naming is a latch with no
						// clear path (§11.2), so an operator who names the wrong stack has named it
						// for as long as the item exists.
						.requires(Commands.hasPermission(Commands.LEVEL_ADMINS))
						.then(Commands.literal("name")
								// Not wrapped in founded(), though it now needs a year: a mint stamps
								// a dated creation event (AR4), and the question it has to ask is
								// whether the world has an age — which a pregenerated world has
								// without being founded. It asks that itself, in its own words, and
								// founded() would refuse a world whose calendar exists.
								.executes(DebugCommand::name))
						// Not wrapped either, and for the same reason: a transformation is a dated
						// event, so what it needs is a calendar rather than a founding.
						.then(Commands.literal("transform")
								.executes(DebugCommand::transform)))
				.then(Commands.literal("civs")
						// The year is optional and defaults to now, because "who rules" is the question
						// asked ninety-nine times out of a hundred and typing the current year to get it
						// would be a papercut. It is an argument at all because standing and ruling are
						// dated (§A8.2): without it the report cannot see a civilization that has fallen,
						// which on a long world is nearly all of them.
						.executes(founded(CivsCommand::run))
						.then(Commands.argument("year", IntegerArgumentType.integer(WorldAge.FIRST_YEAR))
								.executes(founded(CivsCommand::inYear))))
				.then(Commands.literal("calendar")
						.executes(founded(CalendarCommand::run)))
				.then(Commands.literal("sizing")
						.executes(founded(SizingCommand::run))));
	}

	/**
	 * Wraps a report so it answers rather than throws on a world that has not been founded yet
	 * (§A13).
	 *
	 * <p>Every one of these reads the Skeleton or the world's age, and both refuse to be
	 * default-constructed on purpose — an empty Skeleton and a world with no civilization are the
	 * two states that look identical and mean opposite things. On a dedicated server waiting for
	 * {@code /dwarfcraft pregen} that refusal is correct and its wording is not: it describes a
	 * wiring bug to somebody who has simply arrived early.
	 *
	 * <p>One wrapper rather than a check inside each report, so that a report added later cannot
	 * forget it.
	 */
	private static com.mojang.brigadier.Command<CommandSourceStack> founded(
			com.mojang.brigadier.Command<CommandSourceStack> report) {
		return context -> {
			if (!WorldFounding.isFounded(context.getSource().getServer())) {
				send(context.getSource(), List.of(
						"This world has not been founded yet, so there is nothing to report on.",
						"Run '/dwarfcraft pregen' to see what founding it would build."));
				return 0;
			}

			return report.run(context);
		};
	}

	/**
	 * Sends a report as one message rather than a line per call: a dozen separate chat lines are a
	 * dozen chances for something else to interleave into the middle of the record being read.
	 *
	 * <p>Never broadcast to other operators — a read of world state is not an administrative action
	 * anyone else needs to see, and these reports are long.
	 */
	static void send(CommandSourceStack source, List<String> lines) {
		Component message = Component.literal(String.join("\n", lines));
		source.sendSuccess(() -> message, false);
	}
}
