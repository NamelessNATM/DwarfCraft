package com.dwarfcraft.command;

import com.dwarfcraft.sim.claim.Claim;
import com.dwarfcraft.sim.claim.ClaimLedger;
import com.dwarfcraft.sim.claim.ClaimLedgerStorage;
import com.dwarfcraft.sim.claim.ClaimSubject;
import com.dwarfcraft.sim.claim.ClaimType;
import com.dwarfcraft.sim.claim.ClaimTypes;
import com.dwarfcraft.sim.claim.HolderId;
import com.dwarfcraft.sim.claim.Retraction;
import com.dwarfcraft.sim.claim.Statement;
import com.dwarfcraft.sim.id.SimId;
import com.dwarfcraft.sim.time.WorldAgeStorage;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * {@code /dwarfcraft claims <holder> <subject>} — what one holder would answer about one thing, and
 * what they actually filed.
 *
 * <p>Composition is the most intricate thing in the belief layer and, until this existed, the least
 * visible: {@link ClaimLedger#view} builds an answer per call out of two records and writes neither
 * back, so there is nothing on disk and nothing in a log that shows it happening. Every line here
 * exists to make one step of that legible — <b>what was composed, whose statement won, and what each
 * of the two actually said</b> — which is why the holder's own statement and the prior are printed
 * side by side under the answer rather than folded into it.
 *
 * <p>The composed line reports its source from the record itself rather than by re-deriving it:
 * {@code view()} returns the winning {@link Statement}, holder and all, so an answer that came from
 * common knowledge is one whose holder is {@link HolderId#common()}. Recomputing "who should have
 * won" here would be a second implementation of composition, and a debug view that agrees with the
 * ledger by construction is worth less than one that would visibly disagree.
 *
 * <p><b>Read-only, like everything else in this package.</b> Composition is famously the one read
 * that looks like it ought to cache, and it does not — running this command any number of times
 * leaves the ledger byte-identical (§S12.3).
 */
final class ClaimsCommand {
	private ClaimsCommand() {
	}

	/**
	 * One greedy argument holding both halves rather than two arguments.
	 *
	 * <p>Both a holder and a subject are printed with a colon in them, and brigadier will not read a
	 * colon unquoted — so two arguments would mean asking an admin to quote the two strings they just
	 * copied out of a log, and only the last argument may be greedy. Splitting on whitespace here
	 * costs the arity check brigadier would have done, which is why the failure below spells out the
	 * shape rather than pointing at a cursor position.
	 */
	static int run(CommandContext<CommandSourceStack> context) {
		CommandSourceStack source = context.getSource();
		String[] words = StringArgumentType.getString(context, "query").trim().split("\\s+");

		if (words.length != 2) {
			source.sendFailure(Component.literal("expected '<holder> <subject>': a holder like "
					+ "'figure:<uuid>' or 'common', then a subject like 'FIG:<uuid>'"));
			return 0;
		}

		Optional<HolderId> holder = ClaimTargets.parseHolder(words[0]);
		Optional<SimId> about = ClaimTargets.parseSubject(words[1]);

		// A typo is not an absence, the same distinction /dwarfcraft figure draws: text that does not
		// name a holder is a different fact from a holder who has never been told anything, and this
		// report has a real answer for the second.
		if (holder.isEmpty()) {
			source.sendFailure(Component.literal("'" + words[0] + "' is not a holder; expected "
					+ "'<kind>:<uuid>' with a kind of " + ClaimTargets.holderKinds()
					+ ", or bare 'common'"));
			return 0;
		}

		if (about.isEmpty()) {
			source.sendFailure(Component.literal("'" + words[1] + "' is not a subject; expected "
					+ "'<PREFIX>:<uuid>' with a prefix of " + ClaimTargets.subjectPrefixes()
					+ " — ids are hashed, so the kind cannot be read out of the uuid"));
			return 0;
		}

		MinecraftServer server = source.getServer();
		int year = WorldAgeStorage.age(server).currentYear(source.getLevel().getGameTime());

		DwarfCraftCommand.send(source,
				report(ClaimLedgerStorage.ledger(server), holder.get(), about.get(), year));
		return Command.SINGLE_SUCCESS;
	}

	/**
	 * The report itself, over a ledger rather than over a server: composing a belief needs neither,
	 * and taking the ledger is what lets the distinction this whole command exists to draw be
	 * asserted in a unit test instead of read off a screenshot.
	 */
	static List<String> report(ClaimLedger ledger, HolderId holder, SimId about, int year) {
		boolean isCommon = holder.equals(HolderId.common());

		List<String> lines = new ArrayList<>();
		lines.add("Claims — " + holder + " about " + about.display());
		lines.add("  it is year " + year + "; every date below is the year of the state of the world "
				+ "being asserted, not the year the holder heard of it (§S12.4)");

		if (isCommon) {
			lines.add("  this holder is common knowledge itself, so there is no prior above it to "
					+ "compose over — what it holds is what it answers, and it is no more likely to "
					+ "be true for that (§S12.2)");
		}

		lines.addAll(subjectWide(ledger, holder, about, isCommon));

		Map<Identifier, Claim<?>> composed = new HashMap<>();

		for (Claim<?> answer : ledger.view(holder, about)) {
			composed.put(answer.aspectId(), answer);
		}

		List<String> silent = new ArrayList<>();

		for (ClaimType<?> aspect : ClaimTypes.all().values()) {
			ClaimSubject<?> subject = aspect.about(about);
			Optional<Statement> own = ledger.held(holder, subject);
			Optional<Statement> prior = ledger.held(HolderId.common(), subject);

			if (own.isEmpty() && prior.isEmpty() && !composed.containsKey(aspect.id())) {
				silent.add(aspect.id().toString());
				continue;
			}

			lines.addAll(aspect(aspect, composed.get(aspect.id()), own, prior, holder, isCommon));
		}

		if (!silent.isEmpty()) {
			lines.add("  nobody has spoken to: " + String.join(", ", silent));
		}

		return lines;
	}

	/**
	 * The two withdrawals that cover every aspect at once, printed above the per-aspect lines they
	 * explain. A holder who has given up on a subject entirely filed one statement, not one per
	 * aspect (§S12.3), so without this line several aspects would compose to nothing for a reason
	 * that appears nowhere in the report.
	 */
	private static List<String> subjectWide(ClaimLedger ledger, HolderId holder, SimId about,
			boolean isCommon) {
		List<String> lines = new ArrayList<>();
		Optional<Retraction> own = everything(ledger, holder, about);
		Optional<Retraction> prior = isCommon ? Optional.empty()
				: everything(ledger, HolderId.common(), about);

		if (own.isEmpty() && prior.isEmpty()) {
			return lines;
		}

		lines.add("  withdrawn wholesale:");
		own.ifPresent(retraction -> lines.add("    theirs: as of year " + retraction.asOf()
				+ " — they have stopped answering about this subject in every aspect"));
		prior.ifPresent(retraction -> lines.add("    the prior's: as of year " + retraction.asOf()
				+ " — common knowledge has stopped answering about this subject"));
		return lines;
	}

	private static Optional<Retraction> everything(ClaimLedger ledger, HolderId holder, SimId about) {
		return ledger.retractionsBy(holder).stream()
				.filter(retraction -> retraction.about().equals(about) && retraction.coversEverything())
				.findFirst();
	}

	/** One aspect: the composed answer, then the two statements it was composed from. */
	private static List<String> aspect(ClaimType<?> aspect, Claim<?> answer,
			Optional<Statement> own, Optional<Statement> prior, HolderId holder, boolean isCommon) {
		List<String> lines = new ArrayList<>();
		lines.add("  " + aspect.id());
		lines.add("    composed: " + composed(answer, holder, isCommon));
		lines.add("    theirs:   " + statement(own));

		if (!isCommon) {
			lines.add("    prior:    " + statement(prior));
		}

		return lines;
	}

	/**
	 * The answer, and where it came from. The provenance is read off the winning statement's holder
	 * rather than worked out again from the two dates — see the class note.
	 */
	private static String composed(Claim<?> answer, HolderId holder, boolean isCommon) {
		if (answer == null) {
			// Composition draws only on these two holders, so an answer can only be missing because
			// the freshest thing either of them said was a withdrawal.
			return "nothing — the freshest statement covering this aspect is a withdrawal, which is "
					+ "not the same state as never having had an answer";
		}

		String value = value(answer.asserted()) + " (as of year " + answer.asOf() + ")";

		if (isCommon) {
			return value + " — common knowledge's own";
		}

		return answer.holder().equals(holder)
				? value + " — theirs, overriding the prior"
				: value + " — the prior, because they have nothing newer of their own";
	}

	private static String statement(Optional<Statement> held) {
		if (held.isEmpty()) {
			return "nothing filed";
		}

		return switch (held.get()) {
			case Claim<?> claim -> value(claim.asserted()) + ", as of year " + claim.asOf();
			case Retraction retraction -> "withdrawn, as of year " + retraction.asOf();
		};
	}

	/** An asserted id prints as the reference it is; everything else as the value type prints itself. */
	private static String value(Object asserted) {
		return asserted instanceof SimId id ? id.display() : String.valueOf(asserted);
	}
}
