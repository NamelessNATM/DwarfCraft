package com.dwarfcraft.sim.work;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;

import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * §2.7's server toggle: <b>propagation is what it governs, and propagation is the scribe.</b>
 *
 * <p><b>Why the gate is not on writing.</b> §2.7 is two sentences — writing is unbounded,
 * propagation is capped — and a switch that stopped a player composing would be the wrong one:
 * their book would simply not exist, with nothing to say why, and the forgery feature the same
 * toggle governs would be off by having deleted its subject rather than its spread. So a server
 * with propagation off still records what people write, and no scribe carries any of it.
 *
 * <p>The rule itself is a vanilla game rule and is not exercised here; what is exercised is that
 * the simulation reads it in exactly one place and that the place is the copying door.
 */
class PropagationToggleTest {
	private static final long SEED = 0x0E3C_0DE0_0000_0009L;
	private static final RegionId REGION = RegionId.of(SEED, -1, 5);

	private static final SiteId MONASTERY = SiteId.of(REGION, 0);
	private static final FigureId PLAYER = FigureId.of(REGION, 1);
	private static final FigureId SCRIBE = FigureId.of(REGION, 2);

	private static final int YEAR = 830;

	private final ContentLedgerData contentData = new ContentLedgerData();
	private final ContentLedger content = new ContentLedger(contentData);
	private final CopyLedgerData log = new CopyLedgerData();
	private final CopyLedger copies = new CopyLedger(content, log);

	/**
	 * How long a work runs, for a test that is not about narration. Pages come from the author's
	 * knowledge pool (§2.3); what this file cares about is whether a scribe copies at all.
	 */
	private static final WorkLength LENGTHS = work -> 4;

	private final LiveComposition live =
			new LiveComposition(content, SEED, Titles.untitled(), Judge.rolled(), Forms.unlearned());

	/** With the toggle off, a scribe copies nothing and says so rather than quietly copying nothing. */
	@Test
	void propagationOffStopsTheScribe() {
		WrittenContent work = live.compose(PLAYER, 0, MONASTERY, YEAR, RandomSource.create(1)).orElseThrow();
		ScribeCopy scribes = new ScribeCopy(content, copies, LENGTHS, false);

		assertFalse(scribes.propagates());
		assertThrows(IllegalStateException.class,
			() -> scribes.copy(work.id(), MONASTERY, YEAR + 1, SCRIBE),
			"a scribe copied a work on a server with propagation off");

		assertEquals(0, copies.size(), "the refused copy was logged anyway");
		assertEquals(1, copies.copies(work.id()), "the work has more than the copy writing implies");
	}

	/**
	 * And writing still happens. The toggle bounds what travels, not what a player may put on paper —
	 * so the record, the author and the year are all there, and nothing carries them anywhere.
	 */
	@Test
	void propagationOffDoesNotStopWriting() {
		List<WorkId> written = new ArrayList<>();

		for (int work = 0; work < 5; work++) {
			written.add(live.compose(PLAYER, 0, MONASTERY, YEAR, RandomSource.create(work)).orElseThrow().id());
		}

		assertEquals(5, content.size(), "the toggle stopped a player writing; §2.7 caps propagation "
				+ "and not writing, and a gate here is the wrong half of that");

		for (WorkId work : written) {
			assertEquals(Optional.of(PLAYER), content.resolve(work).orElseThrow().author());
			assertEquals(1, copies.copies(work), "something propagated a work with no scribe");
		}
	}

	/** With it on — the default — the scribe works exactly as it did before there was a toggle. */
	@Test
	void propagationOnCopiesAsBefore() {
		WrittenContent work = live.compose(PLAYER, 0, MONASTERY, YEAR, RandomSource.create(2)).orElseThrow();
		ScribeCopy scribes = new ScribeCopy(content, copies, LENGTHS, true);

		assertTrue(scribes.propagates());
		assertEquals(Volumes.bind(work.id(), LENGTHS.pages(work.id())),
				scribes.copy(work.id(), MONASTERY, YEAR + 1, SCRIBE));
		assertEquals(2, copies.copies(work.id()));
	}

	/**
	 * <b>The toggle is read in one place, and that place is the copying door.</b> A second reader —
	 * on the composing path especially — would make the rule mean two different things depending on
	 * which one a caller went through, and the composing one would be the half §2.7 says must stay
	 * unbounded.
	 */
	@Test
	void nothingElseInTheSimulationReadsTheRule() {
		assertTrue(read("src/main/java/com/dwarfcraft/registry/ModRegistries.java")
				.contains("rules.get(PROPAGATION)"), "the rule is no longer read where it is declared");

		for (String composing : List.of("LiveComposition.java", "Library.java", "RegionLibrary.java")) {
			String source = read("src/main/java/com/dwarfcraft/sim/work/" + composing);

			for (String reader : List.of("propagates(", "PROPAGATION", "ModRegistries")) {
				assertFalse(source.contains(reader),
					composing + " names " + reader + "; the gate belongs on the scribe, and a composing "
							+ "path that read the toggle would stop a player writing (§2.7)");
			}
		}
	}

	private static String read(String path) {
		try {
			return Files.readString(Path.of(path));
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + path, failure);
		}
	}
}
