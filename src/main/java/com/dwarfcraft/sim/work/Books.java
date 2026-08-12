package com.dwarfcraft.sim.work;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.claim.ClaimLedgerStorage;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerStorage;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.knowledge.KnowledgePoolStorage;
import com.dwarfcraft.sim.lexicon.Lexicon;
import com.dwarfcraft.sim.lexicon.PaletteSet;
import com.dwarfcraft.sim.name.EnglishRenderer;
import com.dwarfcraft.sim.name.LexiconWordTables;
import com.dwarfcraft.sim.narrate.BankedNarrator;
import com.dwarfcraft.sim.recall.Recollection;
import com.dwarfcraft.sim.recall.Subjects;
import com.dwarfcraft.sim.region.RegionStorage;
import com.dwarfcraft.sim.title.Binding;
import com.dwarfcraft.sim.title.TitleRenderer;

import net.minecraft.server.MinecraftServer;

import java.util.Objects;
import java.util.Optional;

/**
 * A {@link BookProjection} over a running server: the ledgers a cover is resolved through, and the
 * renderer that says it in words.
 *
 * <p>Assembled per call rather than held. Two of the three parts are reload listeners whose tables a
 * datapack reload replaces, and the third is a resident ledger — a projection cached across ticks
 * would keep rendering titles out of a lexicon the server has already thrown away. Building one is a
 * handful of field reads, and the same discipline every other ledger wrapper follows (§S6.2).
 *
 * <p><b>Read-only, and structurally so.</b> The figure ledger is handed a region storage that throws
 * on contact: resolving a byline must never load a region (§S2.3), and a projection is the most
 * likely thing to try — a book naming an author whose home region is on disk is the ordinary case,
 * and the answer is the unresolved byline {@link AuthorView} already has rather than a disk read
 * behind an item render.
 *
 * <p><b>English, for now.</b> §S10.2 says both renderers read the same tuple, and which one a reader
 * gets is a per-observer choice the item cannot carry — a stack has one title. So the projection
 * bakes the English cover onto the <em>projection</em>, which is regenerable, and never onto the
 * tuple (§2.1). The day a reading screen of our own exists, the swap is this one line.
 */
public final class Books {
	/**
	 * How many sentences one event gets on a page. More than a rumour's single breath, and short of
	 * an essay: the banks are the depth here, and a narrator asked for more lines than a bank holds
	 * says less rather than repeating itself (§2.3).
	 */
	private static final int SENTENCES_PER_EVENT = 3;

	/**
	 * The only region storage a projection may hold. A book is read where it is, and the region that
	 * wrote it may be evicted, on disk, or in a pass — none of which a render may wait on.
	 */
	private static final RegionStorage REFUSES_TO_LOAD = (site, race) -> {
		throw new IllegalStateException("projecting a book reached region storage; resolving the "
				+ "ids on a carrier must never load a region (§S2.3), and a projection mints nothing");
	};

	private Books() {
	}

	/**
	 * The projection for {@code server}, as the datapacks are loaded right now. Server thread only.
	 *
	 * @throws IllegalStateException before the first datapack load, which is a lifecycle bug rather
	 *     than an empty world
	 */
	public static BookProjection projection(MinecraftServer server) {
		Objects.requireNonNull(server, "server");

		return new BookProjection(
				ContentLedgerStorage.ledger(server),
				FigureLedgerStorage.ledger(server, REFUSES_TO_LOAD),
				titles(),
				// The cover's byline is what everyone has heard about who wrote the work, which for
				// a misattributed one is not who did (§2.6). Resident like the content ledger, so
				// this costs a map probe and never a region load.
				ClaimLedgerStorage.ledger(server),
				pages(server));
	}

	/**
	 * What the pages of a book say, as the datapacks are loaded right now. Server thread only.
	 *
	 * <p>Also the world's {@link WorkLength}: a work is as long as this narrates it, and the loot
	 * and copying paths take it under that interface so that binding a volume does not drag the
	 * claim ledger and the sentence banks along with it.
	 *
	 * <p>Assembled per call for the same reason a projection is — four of its parts are reload
	 * listeners, and one held across a datapack reload would go on narrating out of banks the
	 * server has already thrown away.
	 */
	public static Pages pages(MinecraftServer server) {
		Objects.requireNonNull(server, "server");

		Lexicon lexicon = DwarfCraft.lexiconLoader().lexicon();
		FigureLedger figures = FigureLedgerStorage.ledger(server, REFUSES_TO_LOAD);

		return new Pages(
				ContentLedgerStorage.ledger(server),
				figures,
				titles(),
				ClaimLedgerStorage.ledger(server),
				KnowledgePoolStorage.pools(server),
				new Recollection(
						DwarfCraft.eventShapeLoader().shapes(),
						DwarfCraft.knowledgeLoader().flags(),
						nameable(figures)),
				// A page tells an event at length where a rumour tells it in one breath, which is a
				// property of this consumer and not of the event (§2.3).
				new BankedNarrator(
						new EnglishRenderer(DwarfCraft.grammarLoader().grammar(), lexicon),
						new LexiconWordTables(lexicon, PaletteSet.UNRESTRICTED),
						DwarfCraft.textSetLoader().sets(),
						SENTENCES_PER_EVENT),
				nameable(figures));
	}

	/**
	 * What a participant is called, for a render that may not load anything.
	 *
	 * <p>Figures only. {@link FigureLedger#resolve} answers out of the resident ledger or with a
	 * tombstone stub, so naming one costs a map probe; a site lives in its region and naming it
	 * would mean loading one behind an item render, which §S2.3 forbids. So a site resolves to
	 * nothing here and a title page simply does not print where it was written — an omission a
	 * reader can live with, and the alternative is a stall on disk every time a book is drawn.
	 */
	private static Subjects nameable(FigureLedger figures) {
		return who -> who instanceof FigureId figure
				? figures.resolve(figure).map(view -> new Binding.OfName(view.name()))
				: Optional.empty();
	}

	private static TitleRenderer titles() {
		Lexicon lexicon = DwarfCraft.lexiconLoader().lexicon();

		return new TitleRenderer(
				new EnglishRenderer(DwarfCraft.grammarLoader().grammar(), lexicon),
				// Unrestricted rather than a culture's palette: a title's loose words are the
				// author's culture's, and which culture wrote a book is a question the ledger can
				// answer only through a figure who may be a stub (§2.1).
				new LexiconWordTables(lexicon, PaletteSet.UNRESTRICTED),
				DwarfCraft.textSetLoader().sets());
	}
}
