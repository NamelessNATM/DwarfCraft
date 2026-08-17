package com.dwarfcraft.sim.work;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.artifact.ArtifactLedger;
import com.dwarfcraft.sim.artifact.ArtifactLedgerData;
import com.dwarfcraft.sim.artifact.WorldgenProxyMint;
import com.dwarfcraft.sim.claim.ClaimLedger;
import com.dwarfcraft.sim.claim.ClaimLedgerData;
import com.dwarfcraft.sim.claim.ClaimTypes;
import com.dwarfcraft.sim.claim.HolderId;
import com.dwarfcraft.sim.figure.DeedCounts;
import com.dwarfcraft.sim.figure.Figure;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.figure.TombstoneLedgerData;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.id.ArtifactId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.name.NameRenderer;
import com.dwarfcraft.sim.profession.ProfessionMint;
import com.dwarfcraft.sim.text.TextSets;
import com.dwarfcraft.sim.text.WordTables;
import com.dwarfcraft.sim.title.TitleRenderer;

import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * D4 — contested authorship (§2.6).
 *
 * <p>A work misattributed for two centuries is error rather than deception, so the three done
 * criteria are about where the mistake is allowed to live: <b>the ledger always knows the true
 * author</b>, <b>the rendered byline can show an inherited error</b>, and <b>a work with no
 * locatable proxy cannot carry a contested claim at all</b>. One test each, and the rest are the
 * mechanics they rest on — a knower who knows better, and the ordinary book nobody argues about.
 */
class MisattributionTest {
	private static final long SEED = 0x1234_5678_9ABC_DEF0L;
	private static final RegionId REGION = RegionId.of(SEED, -3, 42);
	private static final SiteId ORIGIN = SiteId.of(REGION, 0);

	private static final Identifier DWARF = id("dwarf");

	/** Who wrote it, and who the world thinks wrote it. */
	private static final Name STONEBEARD = name("stonebeard");
	private static final Name IRONHAND = name("ironhand");

	private static final NameRenderer NAMES = rendered -> rendered.parts().stream()
			.map(part -> part.concept().getPath())
			.reduce((a, b) -> a + " " + b)
			.orElseThrow();

	private static final TitleRenderer TITLES =
			new TitleRenderer(NAMES, WordTables.NONE, TextSets.EMPTY);

	private final ContentLedgerData contentData = new ContentLedgerData();
	private final ContentLedger content = new ContentLedger(contentData);

	private final FigureLedgerData figureData = new FigureLedgerData();
	private final FigureLedger figures = new FigureLedger(figureData, new TombstoneLedgerData(),
			(site, race) -> {
			});

	private final ArtifactLedger artifacts = new ArtifactLedger(new ArtifactLedgerData());

	private final ClaimLedgerData claimData = new ClaimLedgerData();
	private final ClaimLedger beliefs = new ClaimLedger(claimData);

	private final Authorship attribution = new Authorship(content, beliefs);
	private final BookProjection projection =
			new BookProjection(content, figures, TITLES, beliefs, FixedPages.of(4));

	/**
	 * <b>Done criterion.</b> Two centuries of everyone crediting the wrong hand, and the content
	 * record is byte-identical: attribution is a claim laid over the work, never a write to it.
	 *
	 * <p>That is what a divergence from DF costs and buys here — DF has one author field, written by
	 * the composer and read straight off the record, so a world that wanted to be wrong about a
	 * book would have to become wrong about the book.
	 */
	@Test
	void theLedgerStillKnowsWhoWroteIt() {
		Figure wrote = mint(1, STONEBEARD);
		Figure credited = mint(2, IRONHAND);
		WorkId work = proxied(0, wrote.id());

		Tag before = ContentLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, contentData)
				.getOrThrow();

		artifacts.attribute(work, credited.id(), HolderId.common(), 1200, beliefs);

		assertEquals(before,
				ContentLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, contentData).getOrThrow(),
				"filing a claim about who wrote it rewrote the work");
		assertEquals(Optional.of(wrote.id()), content.resolve(work).orElseThrow().author());
		assertEquals(Optional.of(wrote.id()), attribution.recorded(work),
				"the ledger stopped knowing the truth the moment the world stopped believing it");
	}

	/**
	 * <b>Done criterion.</b> The cover credits the wrong hand, and every copy of the book carries
	 * that mistake, because the cover is derived from what everyone has heard rather than from the
	 * record underneath it.
	 */
	@Test
	void theRenderedBylineShowsTheInheritedError() {
		Figure wrote = mint(1, STONEBEARD);
		Figure credited = mint(2, IRONHAND);
		WorkId work = proxied(0, wrote.id());

		assertEquals("stonebeard", byline(work), "the byline was already wrong before anyone spoke");

		artifacts.attribute(work, credited.id(), HolderId.common(), 1200, beliefs);

		assertEquals("ironhand", byline(work));
		assertEquals(Optional.of(credited.id()), attribution.believed(HolderId.common(), work));
		assertTrue(attribution.isMistaken(HolderId.common(), work));

		// And the byline is a render, not a record: it says this every time it is asked and stores
		// nothing, so the mistake propagates through re-derivation rather than through a rewrite.
		assertEquals(1, beliefs.size());
		assertEquals("ironhand", byline(work));
		assertEquals(1, beliefs.size());
	}

	/**
	 * <b>Done criterion.</b> A work the live clock wrote has no proxy, so there is nothing for the
	 * world to argue about: the claim is refused rather than filed and ignored, and the ledger is
	 * left holding nothing.
	 *
	 * <p>The obvious implementation files it anyway and lets the byline read it, which would attach
	 * the per-holder belief layer to every book any player ever wrote — the bound §2.6 draws, gone,
	 * with nothing reporting it.
	 */
	@Test
	void anUnproxiedWorkCannotCarryAContestedClaim() {
		Figure wrote = mint(1, STONEBEARD);
		Figure credited = mint(2, IRONHAND);
		WorkId live = register(0, wrote.id());

		assertTrue(content.isRecorded(live), "the work was never recorded, so the refusal below is "
				+ "about a missing book rather than an unproxied one");
		assertEquals(List.of(), artifacts.objectsOf(live));

		assertThrows(IllegalArgumentException.class,
				() -> artifacts.attribute(live, credited.id(), HolderId.common(), 1200, beliefs));

		assertEquals(0, beliefs.size(), "the claim was refused and filed anyway");
		assertEquals("stonebeard", byline(live));
		assertEquals(List.of(), attribution.contested(live));
	}

	/**
	 * A scholar who knows better answers with the real hand — their own claim over the prior, which
	 * is ordinary composition and needs nothing of its own (§S12.3). Nobody is corrected: the world
	 * still says what it says, and the book still says it on its cover.
	 */
	@Test
	void aWellInformedScholarCorrectsYou() {
		Figure wrote = mint(1, STONEBEARD);
		Figure credited = mint(2, IRONHAND);
		Figure scholar = mint(3, name("goldenaxe"));
		WorkId work = proxied(0, wrote.id());

		artifacts.attribute(work, credited.id(), HolderId.common(), 1200, beliefs);
		artifacts.attribute(work, wrote.id(), HolderId.of(scholar.id()), 1244, beliefs);

		assertEquals(Optional.of(wrote.id()), attribution.believed(HolderId.of(scholar.id()), work));
		assertFalse(attribution.isMistaken(HolderId.of(scholar.id()), work));

		assertEquals(Optional.of(credited.id()), attribution.believed(HolderId.common(), work));
		assertEquals("ironhand", byline(work), "one scholar knowing better re-covered every copy");

		// Two hands named, no indication of which is right — what a legibility screen shows.
		assertEquals(2, attribution.contested(work).size());
		assertTrue(attribution.contested(work).stream()
				.allMatch(claim -> claim.aspectId().equals(ClaimTypes.AUTHORSHIP.id())));
	}

	/**
	 * The overwhelming majority of books: correctly credited, with not one claim stored for them.
	 * Truth is the default (§2.6), and it costs no bytes to be right.
	 */
	@Test
	void aWorkNobodyHasArguedAboutIsCreditedFromTheRecord() {
		Figure wrote = mint(1, STONEBEARD);
		WorkId work = proxied(0, wrote.id());
		WorkId anonymous = proxied(1, Optional.empty());

		assertEquals(Optional.of(wrote.id()), attribution.believed(HolderId.common(), work));
		assertEquals("stonebeard", byline(work));
		assertEquals(Optional.empty(), attribution.believed(HolderId.common(), anonymous));
		assertEquals("an unknown hand", byline(anonymous));
		assertEquals(0, beliefs.size());
	}

	/**
	 * A holder who withdraws what they had to say falls back to the record rather than to silence.
	 * Deliberately unlike a location: nobody always knows where a thing is, but the world always
	 * knows who wrote a work, so "an unknown hand" here would be a second error invented on top of
	 * the first.
	 */
	@Test
	void withdrawingAnAttributionFallsBackToTheRecord() {
		Figure wrote = mint(1, STONEBEARD);
		Figure credited = mint(2, IRONHAND);
		WorkId work = proxied(0, wrote.id());

		artifacts.attribute(work, credited.id(), HolderId.common(), 1200, beliefs);
		assertTrue(beliefs.retract(HolderId.common(), Authorship.of(work), 1260));

		assertEquals(Optional.empty(), beliefs.belief(HolderId.common(), Authorship.of(work)),
				"the withdrawal did not compose to silence at the claim layer");
		assertEquals(Optional.of(wrote.id()), attribution.believed(HolderId.common(), work));
		assertEquals("stonebeard", byline(work));
	}

	/** The byline for a work, as the cover of the book that carries it. */
	private String byline(WorkId work) {
		return projection.cover(WorkCarrier.of(work, 1)).author();
	}

	/** A work recorded and proxied, the way a generation pass leaves one behind. */
	private WorkId proxied(int ordinal, FigureId author) {
		return proxied(ordinal, Optional.of(author));
	}

	private WorkId proxied(int ordinal, Optional<FigureId> author) {
		WorkId work = register(ordinal, author);
		// A place with a library, so the proxy starts on a shelf: where a work begins is §2.4's
		// question and not this file's, which is about whose name is on it.
		artifacts.register(WorldgenProxyMint.forWorldgen(content.resolve(work).orElseThrow(),
				ArtifactId.of(REGION, ordinal), (site, year) -> 2));
		return work;
	}

	private WorkId register(int ordinal, FigureId author) {
		return register(ordinal, Optional.of(author));
	}

	private WorkId register(int ordinal, Optional<FigureId> author) {
		WrittenContent work = new WrittenContent(WorkId.of(REGION, ordinal), Optional.empty(),
				author, id("manuscript"), List.of(), ORIGIN, 1102, new Judgement(5));

		content.register(work);
		return work.id();
	}

	private Figure mint(int ordinal, Name called) {
		return new ProfessionMint(figures).professionTaken(ORIGIN,
				new FigureDraft(FigureId.of(REGION, ordinal), called, DWARF, 1102,
						OptionalInt.empty(), Optional.empty(),
						Identifier.withDefaultNamespace("librarian"), Optional.of(ORIGIN),
						Optional.empty(), DeedCounts.EMPTY, Genome.EMPTY));
	}

	private static Name name(String concept) {
		return new Name(id("dwarvish"), id("person"), List.of(new Name.Part(id(concept), id("noun"))));
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
