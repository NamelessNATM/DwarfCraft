package com.dwarfcraft.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.claim.Claim;
import com.dwarfcraft.sim.claim.ClaimSubject;
import com.dwarfcraft.sim.claim.ClaimTypes;
import com.dwarfcraft.sim.claim.HolderId;
import com.dwarfcraft.sim.claim.Place;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.journal.Acquisition;
import com.dwarfcraft.sim.journal.JournalData;
import com.dwarfcraft.sim.journal.JournalNote;
import com.dwarfcraft.sim.knowledge.KnowledgeFlag;
import com.dwarfcraft.sim.knowledge.KnowledgeFlags;
import com.dwarfcraft.sim.knowledge.ShippedKnowledge;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;

/**
 * E1's report: the journal as a player reads it.
 *
 * <p>What is worth pinning is not that the lines render but that they render <b>without a
 * verdict</b>. The store cannot correct itself ({@code JournalNeverClosesTest}), and this is the
 * other end of the same rule: a report that greyed one of two contradicting accounts, marked one
 * current, or quietly printed only the freshest would have made the judgement §2.6 leaves to the
 * player, with the store none the wiser.
 */
class JournalCommandTest {
	private static final KnowledgeFlags FLAGS = ShippedKnowledge.load();

	private static final RegionId REGION = RegionId.of(0x0FED_CBA9_8765_4321L, -1, 4);

	private static final FigureId READER = FigureId.of(REGION, 0);
	private static final FigureId CHRONICLER = FigureId.of(REGION, 1);
	private static final FigureId VILLAGER = FigureId.of(REGION, 2);
	private static final FigureId THE_TOWER = FigureId.of(REGION, 3);

	private static final Identifier OVERWORLD =
			Identifier.fromNamespaceAndPath("minecraft", "overworld");

	private static final ClaimSubject<Place> WHERE = ClaimTypes.LOCATION.about(THE_TOWER);

	private static final Place PAST_THE_RANGE = new Place(OVERWORLD, new BlockPos(2400, 70, 90));
	private static final Place THE_RIVER_MOUTH = new Place(OVERWORLD, new BlockPos(-800, 63, 1200));

	/** Two accounts of one thing, both printed, neither marked. */
	@Test
	void contradictingAccountsAreBothPrintedAndNeitherIsMarked() {
		JournalData journal = new JournalData();
		journal.record(new Acquisition.Asserted(READER,
				new Claim<>(WHERE, PAST_THE_RANGE, 1043, HolderId.of(CHRONICLER))));
		journal.record(new Acquisition.Asserted(READER,
				new Claim<>(WHERE, THE_RIVER_MOUTH, 1200, HolderId.of(VILLAGER))));

		List<String> report = report(journal);
		String text = String.join("\n", report).toLowerCase(Locale.ROOT);

		assertEquals(2, report.stream().filter(line -> line.contains("location of")).count(),
				"one of the two accounts was not printed");
		assertTrue(text.contains("1043") && text.contains("1200"), "each entry carries its own date");

		for (String verdict : List.of("outdated", "superseded", "current", "correct", "wrong",
				"stale", "resolved", "✓", "✗")) {
			assertFalse(text.contains(verdict), "the report marked an account '" + verdict + "'; "
					+ "weighing sources is the player's (§2.6)");
		}
	}

	/** Both halves are shown. A journal that printed only what it recorded is half a journal. */
	@Test
	void entriesAndNotesAreBothReported() {
		JournalData journal = new JournalData();
		journal.record(new Acquisition.Taught(READER, WorkId.of(REGION, 7), 1043,
				List.of(flag("dwarfcraft:medicine/surgery/bone_setting").grant())));
		journal.write(new JournalNote(READER, 1204, "ask the mason about the eastern range"));

		String text = String.join("\n", report(journal));

		assertTrue(text.contains("medicine/surgery/bone_setting"), "what was taught was not named");
		assertTrue(text.contains("ask the mason about the eastern range"), "the note was not shown");
		assertTrue(text.contains("year 1043") && text.contains("year 1204"));
	}

	/** Being told nothing is an answer, and it is not the same as a lookup that failed. */
	@Test
	void anEmptyJournalReportsAsEmptyRatherThanAsMissing() {
		String text = String.join("\n", report(new JournalData()));

		assertTrue(text.contains("nothing"), text);
		assertFalse(text.toLowerCase(Locale.ROOT).contains("not found"), text);
	}

	private static List<String> report(JournalData journal) {
		return JournalCommand.report(journal, FLAGS, READER, 1210);
	}

	private static KnowledgeFlag flag(String id) {
		return FLAGS.flag(Identifier.parse(id)).orElseThrow();
	}
}
