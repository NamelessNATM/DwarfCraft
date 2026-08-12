package com.dwarfcraft.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.claim.Claim;
import com.dwarfcraft.sim.claim.ClaimLedger;
import com.dwarfcraft.sim.claim.ClaimLedgerData;
import com.dwarfcraft.sim.claim.ClaimSubject;
import com.dwarfcraft.sim.claim.ClaimTypes;
import com.dwarfcraft.sim.claim.HolderId;
import com.dwarfcraft.sim.claim.Place;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SimId;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * D3b — the claim report says which of the two statements answered.
 *
 * <p>Composition is correct-by-test and otherwise unobservable, so the thing worth pinning here is
 * not that it composes but that the report <b>shows</b> it: an answer inherited from common
 * knowledge must not read the same as one the holder made themselves, or the command has printed a
 * belief without printing where it came from.
 */
class ClaimsCommandTest {
	private static final long SEED = 0x0FED_CBA9_8765_4321L;
	private static final RegionId REGION = RegionId.of(SEED, -1, 4);

	private static final Identifier OVERWORLD =
			Identifier.fromNamespaceAndPath("minecraft", "overworld");

	private static final FigureId WANDERER = FigureId.of(REGION, 0);
	private static final FigureId SCHOLAR = FigureId.of(REGION, 1);
	private static final FigureId STRANGER = FigureId.of(REGION, 2);

	private static final ClaimSubject<Place> WHERE = ClaimTypes.LOCATION.about(WANDERER);

	private static final Place THE_CAPITAL = new Place(OVERWORLD, new BlockPos(64, 70, 64));
	private static final Place THE_MOUNTAIN = new Place(OVERWORLD, new BlockPos(-2100, 12, 940));

	/** The whole point of the subcommand: the two answers are the same value and read differently. */
	@Test
	void anInheritedAnswerReadsDifferentlyFromTheHoldersOwn() {
		ClaimLedger ledger = ledger();
		ledger.hear(new Claim<>(WHERE, THE_CAPITAL, 300, HolderId.common()));
		ledger.hear(new Claim<>(WHERE, THE_MOUNTAIN, 340, HolderId.of(SCHOLAR)));

		String scholar = composed(report(ledger, HolderId.of(SCHOLAR)));
		String stranger = composed(report(ledger, HolderId.of(STRANGER)));

		assertTrue(scholar.contains("theirs"), scholar);
		assertTrue(stranger.contains("the prior"), stranger);
		assertFalse(stranger.contains("theirs"), "an inherited answer must not read as the holder's own");
	}

	/** Beside the composed line, both statements it was composed from, unmerged. */
	@Test
	void theHoldersOwnStatementIsPrintedBesideThePrior() {
		ClaimLedger ledger = ledger();
		ledger.hear(new Claim<>(WHERE, THE_CAPITAL, 300, HolderId.common()));
		ledger.hear(new Claim<>(WHERE, THE_MOUNTAIN, 340, HolderId.of(SCHOLAR)));

		List<String> lines = report(ledger, HolderId.of(SCHOLAR));

		assertTrue(line(lines, "theirs:").contains("year 340"), lines.toString());
		assertTrue(line(lines, "prior:").contains("year 300"),
				"the prior is still shown when it lost");
	}

	/** A holder with no statement of their own says so, rather than the line being omitted. */
	@Test
	void aHolderWithNoStatementOfTheirOwnSaysSo() {
		ClaimLedger ledger = ledger();
		ledger.hear(new Claim<>(WHERE, THE_CAPITAL, 300, HolderId.common()));

		assertEquals("nothing filed", line(report(ledger, HolderId.of(STRANGER)), "theirs:"));
	}

	/** A withdrawal composes to nothing, and the report distinguishes that from never having spoken. */
	@Test
	void aWithdrawalReadsAsWithdrawnRatherThanAsSilence() {
		ClaimLedger ledger = ledger();
		ledger.hear(new Claim<>(WHERE, THE_CAPITAL, 300, HolderId.common()));
		ledger.retract(HolderId.of(SCHOLAR), WHERE, 350);

		List<String> lines = report(ledger, HolderId.of(SCHOLAR));

		assertTrue(composed(lines).startsWith("nothing — "), composed(lines));
		assertTrue(line(lines, "theirs:").startsWith("withdrawn"), lines.toString());
	}

	/** A subject-wide withdrawal is one statement, and it is reported as the reason once. */
	@Test
	void aSubjectWideWithdrawalIsReportedAboveTheAspectsItBlanks() {
		ClaimLedger ledger = ledger();
		ledger.hear(new Claim<>(WHERE, THE_CAPITAL, 300, HolderId.common()));
		ledger.retractEverything(HolderId.of(SCHOLAR), WANDERER, 350);

		List<String> lines = report(ledger, HolderId.of(SCHOLAR));

		assertEquals(1, lines.stream().filter(text -> text.contains("withdrawn wholesale")).count(),
				lines.toString());
		assertTrue(composed(lines).startsWith("nothing — "), composed(lines));
	}

	/** An id nothing has recorded is answered, not refused (§S2.3). */
	@Test
	void aSubjectNobodyHasSpokenToIsAnAnswer() {
		List<String> lines = report(ledger(), HolderId.of(STRANGER));

		assertTrue(lines.stream().anyMatch(text -> text.contains("nobody has spoken to")),
				lines.toString());
	}

	/** <b>Done criterion.</b> Reading is not writing, however intricate the read. */
	@Test
	void theReportWritesNothing() {
		ClaimLedgerData data = new ClaimLedgerData();
		ClaimLedger ledger = new ClaimLedger(data);
		ledger.hear(new Claim<>(WHERE, THE_CAPITAL, 300, HolderId.common()));
		ledger.hear(new Claim<>(WHERE, THE_MOUNTAIN, 340, HolderId.of(SCHOLAR)));

		Tag before = encode(data);

		for (int i = 0; i < 50; i++) {
			ClaimsCommand.report(ledger, HolderId.of(SCHOLAR), WANDERER, 400);
			ClaimsCommand.report(ledger, HolderId.of(STRANGER), WANDERER, 400);
			ClaimsCommand.report(ledger, HolderId.common(), WANDERER, 400);
		}

		assertEquals(before, encode(data), "the report composed answers into the ledger");
	}

	/** Both halves round-trip the display forms the mod itself prints. */
	@Test
	void theTypedFormsAreTheOnesTheModPrints() {
		HolderId holder = HolderId.of(SCHOLAR);

		assertEquals(Optional.of(holder), ClaimTargets.parseHolder(holder.toString()));
		assertEquals(Optional.of(HolderId.common()), ClaimTargets.parseHolder("common"));
		assertEquals(Optional.of(HolderId.common()),
				ClaimTargets.parseHolder(HolderId.common().toString()));
		assertEquals(Optional.of((SimId) WANDERER), ClaimTargets.parseSubject(WANDERER.display()));
	}

	/** There is exactly one common holder, so a second uuid under that kind is not one. */
	@Test
	void aSecondCommonHolderIsRefused() {
		assertEquals(Optional.empty(), ClaimTargets.parseHolder("common:" + UUID.randomUUID()));
	}

	/** A bare uuid names nothing: the kind cannot be recovered from a hash. */
	@Test
	void aSubjectWithoutItsKindIsRefused() {
		assertEquals(Optional.empty(), ClaimTargets.parseSubject(WANDERER.uuid().toString()));
		assertEquals(Optional.empty(), ClaimTargets.parseSubject("XYZ:" + WANDERER.uuid()));
	}

	private static ClaimLedger ledger() {
		return new ClaimLedger(new ClaimLedgerData());
	}

	private static List<String> report(ClaimLedger ledger, HolderId holder) {
		return ClaimsCommand.report(ledger, holder, WANDERER, 400);
	}

	/** The value on the one line the whole subcommand exists to print. */
	private static String composed(List<String> lines) {
		return line(lines, "composed:");
	}

	private static String line(List<String> lines, String label) {
		for (String text : lines) {
			int at = text.indexOf(label);

			if (at >= 0) {
				return text.substring(at + label.length()).trim();
			}
		}

		throw new AssertionError("no '" + label + "' line in " + lines);
	}

	private static Tag encode(ClaimLedgerData data) {
		return ClaimLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
	}
}
