package com.dwarfcraft.command;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.artifact.ArtifactLedger;
import com.dwarfcraft.sim.artifact.ArtifactLedgerStorage;
import com.dwarfcraft.sim.artifact.ArtifactMint;
import com.dwarfcraft.sim.artifact.ArtifactNames;
import com.dwarfcraft.sim.artifact.ArtifactRecord;
import com.dwarfcraft.sim.artifact.Whereabouts;
import com.dwarfcraft.sim.id.ArtifactId;
import com.dwarfcraft.sim.time.WorldAgeStorage;
import com.dwarfcraft.sim.title.TitleTuple;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * {@code /dwarfcraft debug name} — names the stack in an operator's hand, and reads the record back
 * out of the ledger.
 *
 * <p><b>Why this exists at all, given that the package beside it is read-only.</b>
 * {@link ArtifactMint} takes an {@link ItemStack}, and a stack cannot be built before a world
 * loads — so the mint's behaviour cannot be exercised from the plain test suite, and the guards
 * around it are all structural: {@code OneMintingDoorTest} reads source text and says that nothing
 * else writes the flag. That is worth having and it is not the same thing as knowing the door
 * opens. A door that is carefully guarded and never once walked through is the shape of the
 * literature layer's unreachable half, and this is what stops the artifact mint from becoming it.
 *
 * <p><b>It is not a second minting door.</b> It calls {@link ArtifactMint#name} and nothing else:
 * it does not build a record, does not reach the ledger's install, and never names the flag
 * component — which is why {@code OneMintingDoorTest}'s list of files that may name
 * {@code ModRegistries.ARTIFACT} is untouched by this file. The relationship it has to the mint is
 * the one {@link ContentCommand} has to the content ledger's removal: the one caller of a door
 * somebody else owns. {@code ReadOnlyCommandTest} pins that, one call at a time.
 *
 * <p><b>Gated at admin, like the removal and above the reports.</b> Naming is a latch (§11.2): the
 * item it is used on is an artifact for the rest of its existence, and there is no clear path — not
 * a private one. An operator who names the wrong stack has permanently named it.
 */
final class DebugCommand {
	/**
	 * The naming occasion this door reports (§1.1). An operator's decision is not one of §9's
	 * founding triggers, and saying so is what keeps the register lookup honest: it ships no file of
	 * its own and falls back to the general one, which is the path a datapack's new trigger takes
	 * too.
	 */
	private static final Identifier OCCASION = DwarfCraft.id("operator");

	private DebugCommand() {
	}

	/**
	 * Names what the caller is holding, and reports the record the ledger gives back when asked for
	 * the id afterwards.
	 *
	 * <p><b>The refusals are the point as much as the success is.</b> §1 says an artifact is one
	 * object and §11.2 says status is set once, and both are enforced by the mint throwing rather
	 * than by anything here — so a second run on the same stack and a run on a stack of eight arrive
	 * as the mint's own words, and this reports them instead of turning them into a stack trace in
	 * the server log.
	 */
	static int name(CommandContext<CommandSourceStack> context) {
		CommandSourceStack source = context.getSource();
		MinecraftServer server = source.getServer();

		ServerPlayer player;

		try {
			player = source.getPlayerOrException();
		} catch (CommandSyntaxException notAPlayer) {
			// The console has no hands. Said plainly rather than propagated, because the brigadier
			// message for it describes the caller rather than what this command needed.
			source.sendFailure(Component.literal("This names the item in your hand, so it has to be "
					+ "run by a player."));
			return 0;
		}

		if (!WorldAgeStorage.isCaptured(server)) {
			// A mint stamps a dated creation event (AR4), and this world has no calendar to date one
			// against: nothing has written down how old it is, so there is no year that is not
			// invented. Said here rather than defaulted to zero, which would date the naming to the
			// beginning of history.
			source.sendFailure(Component.literal("This world has no age yet, so there is no year to "
					+ "stamp on a creation event. Found it first."));
			return 0;
		}

		ItemStack held = player.getMainHandItem();
		ArtifactId id = allocate();

		ArtifactRecord record;

		try {
			record = ArtifactMint.name(held, id, Optional.of(name()), Whereabouts.nowhere(),
					WorldAgeStorage.currentYear(source.getLevel()),
					ArtifactLedgerStorage.ledger(server));
		} catch (IllegalArgumentException | IllegalStateException refused) {
			// Both refusals §1 and §11.2 ask for, reported as refusals. The mint throws before it
			// writes anything, so the stack in the hand is untouched and the ledger has not grown.
			source.sendFailure(Component.literal("Refused: " + refused.getMessage()));
			return 0;
		}

		// Asked of a ledger built after the mint rather than of the one it was handed, so that what
		// is reported is what a later reader will find rather than what this call happened to return.
		ArtifactLedger ledger = ArtifactLedgerStorage.ledger(server);
		Optional<ArtifactRecord> resolved = ledger.resolve(id);

		List<String> lines = new ArrayList<>();
		lines.add("Named " + held.getItem() + " as " + id.display() + ".");
		lines.add("  record: " + record);
		lines.add("  resolves to: " + resolved.map(Object::toString).orElse(
				"nothing — the record did not reach the ledger, which is the state §1 forbids"));
		lines.add("  ledger holds " + ledger.size()
				+ (ledger.size() == 1 ? " locatable object" : " locatable objects"));

		// Broadcast to the other operators, unlike every report in this package and like the content
		// removal: this changed the world, and a latch that cannot be cleared is exactly the kind of
		// act a co-admin should not have to reconstruct from a log file.
		source.sendSuccess(() -> Component.literal(String.join("\n", lines)), true);

		return Command.SINGLE_SUCCESS;
	}

	/**
	 * Transforms the stack in an operator's hand into whatever is in the other one, carrying the name
	 * across and filing the event (Artifacts §8.2).
	 *
	 * <p><b>Here for the reason {@code name} is, one rule further on.</b> Both stacks have to exist,
	 * so the door is unreachable from the plain suite and everything the suite can say about it is
	 * structural. This is where the record being rewritten, the row being filed and the name arriving
	 * on the other item are watched happening.
	 *
	 * <p><b>It stands in for the smithing table rather than replacing it.</b> The live transformation
	 * the world has is an upgrade taken off a smithing table, and this reaches the same door with the
	 * two stacks named by hand — which is what makes it usable on a dev world with no netherite in it,
	 * and what makes a broken hook and a broken door tell apart: if this works and the table does not,
	 * the mixin stopped applying.
	 */
	static int transform(CommandContext<CommandSourceStack> context) {
		CommandSourceStack source = context.getSource();
		MinecraftServer server = source.getServer();

		ServerPlayer player;

		try {
			player = source.getPlayerOrException();
		} catch (CommandSyntaxException notAPlayer) {
			source.sendFailure(Component.literal("This transforms what is in your hands, so it has to "
					+ "be run by a player."));
			return 0;
		}

		if (!WorldAgeStorage.isCaptured(server)) {
			source.sendFailure(Component.literal("This world has no age yet, so there is no year to "
					+ "stamp on a transformation. Found it first."));
			return 0;
		}

		ItemStack before = player.getMainHandItem();
		ItemStack after = player.getOffhandItem();

		Optional<ArtifactRecord> record;

		try {
			record = ArtifactMint.transform(before, after, WorldAgeStorage.currentYear(source.getLevel()),
					ArtifactLedgerStorage.ledger(server));
		} catch (IllegalArgumentException | IllegalStateException refused) {
			// Every refusal §8.2 asks for, reported as a refusal. The door throws before it writes,
			// so a refused transformation leaves both stacks and the ledger exactly as they were.
			source.sendFailure(Component.literal("Refused: " + refused.getMessage()));
			return 0;
		}

		if (record.isEmpty()) {
			source.sendFailure(Component.literal("The item in your main hand is not named, so there is "
					+ "nothing to carry across. An ordinary item transformed stays ordinary (§8.3)."));
			return 0;
		}

		ArtifactId id = record.orElseThrow().id();
		ArtifactLedger ledger = ArtifactLedgerStorage.ledger(server);

		List<String> lines = new ArrayList<>();
		lines.add("Transformed " + id.display() + " into " + after.getItem() + ".");
		lines.add("  record: " + ledger.resolve(id).map(Object::toString).orElse("nothing"));
		lines.add("  forms: " + ledger.formsOf(id));

		// Broadcast like the naming, and for the same reason: this rewrote a record that other
		// operators may have been reading, and a co-admin should not reconstruct it from a log file.
		source.sendSuccess(() -> Component.literal(String.join("\n", lines)), true);

		return Command.SINGLE_SUCCESS;
	}

	/**
	 * What the named object is called, drawn from the object register like every other mint (§1.1).
	 *
	 * <p><b>Named after nothing.</b> Every founding mint names its object after what the naming act
	 * was about — the figure who fought, the pantheon that formed — and an operator holding a
	 * pickaxe is not an act the world recorded, so this passes §2.2's fallback subject and the name
	 * comes out of the register alone. That is a designed outcome rather than a degraded one: the
	 * absent thing here is a subject, never a name.
	 *
	 * <p>An unseeded stream, unlike a generation pass: nothing re-runs this call, so there is no
	 * re-derivation for a seed to make agree.
	 */
	private static TitleTuple name() {
		return new ArtifactNames(DwarfCraft.textSetLoader().sets())
				.name(OCCASION, ArtifactNames.NOTHING_NAMED, RandomSource.create());
	}

	/**
	 * An id for an object the world's history never produced.
	 *
	 * <p>Every other artifact id is derived from its owning region and a region-local ordinal
	 * ({@link com.dwarfcraft.sim.id.SimIds}), which is what lets two workers generating the same
	 * region agree without coordinating. There is no such ordinal space here: an operator naming a
	 * pickaxe is not a region pass, and borrowing some region's counter would hand out ids that the
	 * next run of that region would derive again and install a different record under.
	 *
	 * <p>So it is a random uuid, and <b>it cannot collide with a derived one by construction</b>:
	 * derivation stamps RFC 9562 version 8, {@link UUID#randomUUID} stamps version 4, and the version
	 * nibble is the one thing the two schemes are guaranteed to disagree about. A record entered here
	 * is a record no generation pass will ever reach for.
	 */
	private static ArtifactId allocate() {
		return ArtifactId.fromUuid(UUID.randomUUID());
	}
}
