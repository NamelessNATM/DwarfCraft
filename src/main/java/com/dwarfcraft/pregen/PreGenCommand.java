package com.dwarfcraft.pregen;

import com.dwarfcraft.registry.ModRegistries;
import com.dwarfcraft.sim.history.WorldFounding;
import com.dwarfcraft.sim.sizing.CivDensity;
import com.dwarfcraft.sim.sizing.Hardware;
import com.dwarfcraft.sim.sizing.SizingReadout;
import com.dwarfcraft.sim.sizing.WorldSize;
import com.dwarfcraft.sim.sizing.WorldSizing;
import com.dwarfcraft.sim.time.WorldAge;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.LevelResource;

import java.util.ArrayList;
import java.util.List;

/**
 * {@code /dwarfcraft pregen} — found a world before anybody plays it (§A13).
 *
 * <p><b>The dedicated server's world-creation screen.</b> A single-player world is sized on a menu
 * before it exists; a dedicated server has no such moment, so its three sizing dials arrive at first
 * start as whatever the defaults are, and founding on them spends the world's one chance of being
 * anything else. This command is that moment moved to where an operator actually is: it takes all
 * three dials as arguments, prints what they work out to — dimensions, civilizations, settlements,
 * founding time, world data, feasibility on this machine — and founds on confirmation.
 *
 * <p><b>It is deliberately not under {@code DwarfCraftCommand}'s package.</b> Everything there is
 * read-only as a build failure rather than as a promise, and this writes the most consequential
 * thing in the mod. It merges onto the same {@code /dwarfcraft} root, because an operator should not
 * have to know which source file a subcommand lives in, and carries its own permission gate: the
 * reports are gamemaster-level because reading state cannot break a save, and this is owner-level
 * because founding is irreversible and happens exactly once.
 *
 * <p><b>Two steps, and the second repeats the first.</b> A bare invocation prices a world; adding
 * {@code confirm} founds it. The confirmation is the same three values typed again rather than a
 * bare yes, so the line that founded a world says in the console history what it founded.
 */
public final class PreGenCommand {
	private static final SimpleCommandExceptionType ALREADY_FOUNDED = new SimpleCommandExceptionType(
			Component.literal("This world has already been founded. Its history is dated against "
					+ "the age it was created with, so it cannot be founded again — "
					+ "/dwarfcraft sizing reports what it was created as."));

	private static final SimpleCommandExceptionType ALREADY_RUNNING = new SimpleCommandExceptionType(
			Component.literal("A founding is already running on this server. Watch the console for "
					+ "its progress; it opens the world for play when it finishes."));

	private static final DynamicCommandExceptionType UNKNOWN_SIZE = new DynamicCommandExceptionType(
			value -> Component.literal("Unknown world size '" + value + "'"));

	private static final DynamicCommandExceptionType UNKNOWN_DENSITY = new DynamicCommandExceptionType(
			value -> Component.literal("Unknown civilization density '" + value + "'"));

	private static final SuggestionProvider<CommandSourceStack> SIZES = (context, builder) ->
			SharedSuggestionProvider.suggest(names(WorldSize.values()), builder);

	private static final SuggestionProvider<CommandSourceStack> DENSITIES = (context, builder) ->
			SharedSuggestionProvider.suggest(names(CivDensity.values()), builder);

	private PreGenCommand() {
	}

	/** Registered once, at mod init. */
	public static void register() {
		CommandRegistrationCallback.EVENT.register(
				(dispatcher, context, selection) -> register(dispatcher));
	}

	private static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		// Merges onto the /dwarfcraft node the read-only reports register: brigadier folds two
		// literals of the same name into one, keeping the first's permission gate on the root and
		// hanging this subtree — with its own, stricter gate — beside them.
		dispatcher.register(Commands.literal("dwarfcraft")
				.then(Commands.literal("pregen")
						// Owner level, not gamemaster: this is the one command in the mod that
						// decides something about the world permanently.
						.requires(Commands.hasPermission(Commands.LEVEL_OWNERS))
						.executes(PreGenCommand::price)
						.then(Commands.argument("size", StringArgumentType.word()).suggests(SIZES)
								.then(Commands.argument("density", StringArgumentType.word()).suggests(DENSITIES)
										.then(Commands.argument("years", IntegerArgumentType.integer(
														0, WorldAge.MAX_PRE_HISTORY_YEARS))
												.executes(PreGenCommand::priceChosen)
												.then(Commands.literal("confirm")
														.executes(PreGenCommand::found)))))));
	}

	/** What the dials as they stand would build. */
	private static int price(CommandContext<CommandSourceStack> context) {
		MinecraftServer server = context.getSource().getServer();
		return report(context, ModRegistries.sizingFrom(server.getGameRules()).sizing());
	}

	/** What the three arguments would build. */
	private static int priceChosen(CommandContext<CommandSourceStack> context)
			throws CommandSyntaxException {
		return report(context, chosen(context));
	}

	/**
	 * The readout, plus what this world's founding state makes of it.
	 *
	 * <p>The state comes last rather than first: an operator running this on a world that turns out
	 * to be founded already still wanted the numbers, and a world's own sizing report lives one
	 * subcommand away.
	 */
	private static int report(CommandContext<CommandSourceStack> context, WorldSizing sizing) {
		CommandSourceStack source = context.getSource();
		MinecraftServer server = source.getServer();

		List<String> lines = new ArrayList<>();
		lines.add("Pre-generation — what this world would be founded as:");

		for (String line : SizingReadout.describe(sizing, hardwareOf(server))) {
			lines.add("  " + line);
		}

		if (WorldFounding.isFounded(server)) {
			lines.add("This world is already founded, so none of the above can be applied to it.");
			lines.add("  /dwarfcraft sizing reports what it was actually created as.");
		} else if (PreGenGate.running(server) != null) {
			lines.add("A founding is already running on this server; watch the console.");
		} else {
			lines.add("To found it, run the same values again with 'confirm':");
			lines.add("  /dwarfcraft pregen " + sizing.size().getSerializedName() + " "
					+ sizing.density().getSerializedName() + " " + sizing.preHistoryYears()
					+ " confirm");
		}

		send(source, lines);
		return Command.SINGLE_SUCCESS;
	}

	/**
	 * Founds the world on the confirmed dials.
	 *
	 * <p>The game rules are written first and the founding started second, so that the record of
	 * what was asked for agrees with the world that results — {@code /dwarfcraft sizing} reads both
	 * and reports the difference, and an operator who founded from the console should not be shown a
	 * disagreement they did not cause.
	 *
	 * <p>Returns immediately. The founding runs a slice per tick from here on ({@link PreGeneration}
	 * says why it must), reporting to the console until it finishes and opens the world.
	 */
	private static int found(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		CommandSourceStack source = context.getSource();
		MinecraftServer server = source.getServer();

		if (WorldFounding.isFounded(server)) {
			throw ALREADY_FOUNDED.create();
		}

		if (PreGenGate.running(server) != null) {
			throw ALREADY_RUNNING.create();
		}

		WorldSizing sizing = chosen(context);
		GameRules rules = server.getGameRules();
		rules.set(ModRegistries.WORLD_SIZE, sizing.size().ruleValue(), server);
		rules.set(ModRegistries.CIV_DENSITY, sizing.density().ruleValue(), server);
		rules.set(ModRegistries.PRE_HISTORY_YEARS, sizing.preHistoryYears(), server);
		rules.set(ModRegistries.CIVILIZATIONS, ModRegistries.civilizationsRuleValue(sizing), server);

		PreGeneration founding = PreGeneration.start(server, sizing);
		PreGenGate.begin(server, founding);

		send(source, List.of(
				"Founding " + sizing + " — " + founding.totalScopeYears() + " scope-years to run.",
				"Progress is reported to the console. Players can join when it finishes."));

		return Command.SINGLE_SUCCESS;
	}

	/**
	 * The sizing the three arguments name, clamped the way a game rule would be.
	 *
	 * <p>The clamp cannot fire from here — the argument types already refuse anything outside the
	 * ladder and the year range — but the sizing is built through the same door a hand-edited
	 * {@code level.dat} comes through, so there is one definition of what a valid sizing is.
	 *
	 * <p><b>The civilization dial is carried over from the rules rather than taken from an
	 * argument.</b> This subcommand names three dials and that is the grammar it has; the fourth
	 * would have to be positional after the years, which is a command shape change for a dial an
	 * operator can already set. What it must not do is reset it: {@code found} writes every dial it
	 * holds into the rules, so building this sizing with an empty count would quietly undo a
	 * {@code /gamerule dwarfcraft:civilizations} that was set before the founding was priced.
	 */
	private static WorldSizing chosen(CommandContext<CommandSourceStack> context)
			throws CommandSyntaxException {
		String size = StringArgumentType.getString(context, "size");
		String density = StringArgumentType.getString(context, "density");
		GameRules rules = context.getSource().getServer().getGameRules();

		return WorldSizing.of(
				parse(WorldSize.values(), size, UNKNOWN_SIZE),
				parse(CivDensity.values(), density, UNKNOWN_DENSITY),
				IntegerArgumentType.getInteger(context, "years"),
				ModRegistries.sizingFrom(rules).sizing().civilizations()).sizing();
	}

	/**
	 * The disk half of the feasibility check is measured against the world directory, because that
	 * is the volume this world will actually land on — a server's world folder and the machine's
	 * home are frequently different disks.
	 */
	private static Hardware hardwareOf(MinecraftServer server) {
		return Hardware.detect(server.getWorldPath(LevelResource.ROOT));
	}

	private static <T extends net.minecraft.util.StringRepresentable> T parse(T[] values, String name,
			DynamicCommandExceptionType unknown) throws CommandSyntaxException {
		for (T value : values) {
			if (value.getSerializedName().equalsIgnoreCase(name)) {
				return value;
			}
		}

		throw unknown.create(name);
	}

	private static List<String> names(net.minecraft.util.StringRepresentable[] values) {
		List<String> names = new ArrayList<>(values.length);

		for (net.minecraft.util.StringRepresentable value : values) {
			names.add(value.getSerializedName());
		}

		return names;
	}

	/** One message rather than a line per call, for the same reason the reports send one. */
	private static void send(CommandSourceStack source, List<String> lines) {
		Component message = Component.literal(String.join("\n", lines));
		source.sendSuccess(() -> message, false);
	}
}
