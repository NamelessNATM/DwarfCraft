package com.dwarfcraft.sim.work;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.claim.ClaimLedger;
import com.dwarfcraft.sim.claim.ClaimLedgerData;
import com.dwarfcraft.sim.claim.HolderId;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.figure.TombstoneLedgerData;
import com.dwarfcraft.sim.harness.TestPacks;
import com.dwarfcraft.sim.id.EventId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SimId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.knowledge.KnowledgeFlag;
import com.dwarfcraft.sim.knowledge.KnowledgeFlags;
import com.dwarfcraft.sim.knowledge.KnowledgePoolData;
import com.dwarfcraft.sim.knowledge.ShippedKnowledge;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.name.NameRenderer;
import com.dwarfcraft.sim.narrate.BankedNarrator;
import com.dwarfcraft.sim.recall.Recollection;
import com.dwarfcraft.sim.recall.ShippedEventShapes;
import com.dwarfcraft.sim.recall.Subjects;
import com.dwarfcraft.sim.recall.Testimony;
import com.dwarfcraft.sim.text.ShippedTextSets;
import com.dwarfcraft.sim.text.TextSet;
import com.dwarfcraft.sim.text.TextSets;
import com.dwarfcraft.sim.text.WordTables;
import com.dwarfcraft.sim.title.Binding;
import com.dwarfcraft.sim.title.TitleRenderer;
import com.dwarfcraft.sim.title.TitleTuple;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.component.WrittenBookContent;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * F4: what a book actually has on its pages (§2.3).
 *
 * <p>Front matter, then the events the work is about as its <em>author</em> held them — and nothing
 * stored anywhere. The banks and the shape here are this file's, so an assertion can be an exact
 * sentence; the machinery they run through is F2's and is tested there.
 */
class PagesTest {
	private static final RegionId REGION = new RegionId(UUID.nameUUIDFromBytes("f4".getBytes()));

	private static final EventId BATTLE = EventId.of(REGION, 1);
	private static final FigureId KING = FigureId.of(REGION, 1);
	private static final FigureId RIVAL = FigureId.of(REGION, 2);
	private static final SiteId FORTRESS = SiteId.of(REGION, 1);

	private static final FigureId SCHOLAR = FigureId.of(REGION, 10);
	private static final FigureId LAYMAN = FigureId.of(REGION, 11);

	private static final WorkId WORK = WorkId.of(REGION, 0);

	/** A second work about the same battle, so two hands can be compared side by side (§2.3). */
	private static final WorkId OTHER_WORK = WorkId.of(REGION, 1);
	private static final Identifier CHRONICLE = Identifier.parse("dwarfcraft:book_instruction");
	private static final Identifier TEST_EVENT = Identifier.parse("dwarfcraft:test_event");
	private static final Identifier TEST_NOUNS = Identifier.parse("dwarfcraft:test_noun/subject");

	private static final KnowledgeFlags FLAGS = ShippedKnowledge.load();
	private static final Identifier WAR_ANNALS =
			Identifier.parse("dwarfcraft:history/lineage/war_annals");
	private static final KnowledgeFlag ANNALS = FLAGS.flag(WAR_ANNALS).orElseThrow();

	private static final int COMPOSED = 240;

	private static final NameRenderer NAMES = name -> name.parts().stream()
			.map(part -> part.concept().getPath())
			.reduce((a, b) -> a + " " + b)
			.orElseThrow();

	private static final Map<SimId, Binding> NAMEABLE = Map.of(
			KING, new Binding.OfNoun(TEST_NOUNS, TextSet.keyOf("the King")),
			RIVAL, new Binding.OfNoun(TEST_NOUNS, TextSet.keyOf("the Rival")),
			FORTRESS, new Binding.OfNoun(TEST_NOUNS, TextSet.keyOf("the Fortress")));

	private static final Subjects SUBJECTS = who -> Optional.ofNullable(NAMEABLE.get(who));

	/** A set whose one line is the bare subject, so the rendered title is the name and nothing else. */
	private static final Identifier TEST_TITLES = Identifier.parse("dwarfcraft:test_title/plain");

	private static final TitleTuple LONG_TITLE = new TitleTuple(TEST_TITLES,
			TextSet.keyOf("[NAME]"),
			new Binding.OfName(new Name(Identifier.parse("dwarfcraft:dwarvish"),
					Identifier.parse("dwarfcraft:work"),
					List.of(part("averyconsiderablylongwinded"), part("chronicle")))),
			7L);

	/** Thirty-seven characters, which vanilla's thirty-two-wide field cannot hold. */
	private static final String LONG_TITLE_TEXT = "Averyconsiderablylongwinded Chronicle";

	/**
	 * <b>Page one is the title page.</b> Every signal §2.6 asks a player to weigh is on it, in words
	 * rather than as a number out of a system they cannot see.
	 */
	@Test
	void pageOneCarriesTheFrontMatter() {
		withWorld(world -> {
			world.compose();

			String front = world.pages().of(WORK).getFirst().getString();

			assertTrue(front.contains("In the year " + COMPOSED), front);
			assertTrue(front.contains("Poorly made"), "quality is not on the title page: " + front);
			assertTrue(front.contains("pages"), "length is not on the title page: " + front);
		});
	}

	/**
	 * <b>A title too long for the item is not a title the reader loses.</b> Vanilla's field is
	 * thirty-two characters and the cover is cut to fit it; page one is this system's own page and is
	 * not, so the whole title is one page turn away.
	 *
	 * <p>The alternative is a {@code custom_name} component, which has no cap — and which would bake
	 * a second rendered English string into the save, the thing {@link TitleTuple} exists to prevent.
	 */
	@Test
	void aTitleTooLongForTheItemIsWholeOnPageOne() {
		withWorld(world -> {
			world.compose(WORK, SCHOLAR, Optional.of(LONG_TITLE));

			String cover = new BookProjection(world.content, world.figures, world.titles(),
					world.beliefs, world.pages())
					.cover(WorkCarrier.of(WORK, 1)).title().raw();
			String front = world.pages().of(WORK).getFirst().getString();

			assertEquals(WrittenBookContent.TITLE_MAX_LENGTH, cover.length());
			assertTrue(cover.endsWith("…"), () -> "cut without saying so: " + cover);
			assertTrue(front.startsWith(LONG_TITLE_TEXT),
				"page one carries the cut title rather than the whole one: " + front);
		});
	}

	/**
	 * <b>The done criterion.</b> Two authors, one event, one belief about it — and the one who never
	 * read the war annals cannot name the other side, so their book does not.
	 */
	@Test
	void twoAuthorsWriteDifferentBooksOfOneEvent() {
		withWorld(world -> {
			world.everyoneHeard();
			world.pools.grant(SCHOLAR, ANNALS.grant());

			world.compose(WORK, SCHOLAR);
			world.compose(OTHER_WORK, LAYMAN);

			String read = world.body(WORK);
			String unread = world.body(OTHER_WORK);

			assertNotEquals(read, unread);
			assertTrue(read.contains("the Rival"), read);
			assertFalse(unread.contains("the Rival"),
				"an author who never read the annals named the other side: " + unread);
		});
	}

	/**
	 * An author who has heard nothing about what their work is about writes a title page and no
	 * more — not a blank page, and not the record's own version of it (§2.3).
	 */
	@Test
	void anAuthorWhoHeardNothingWritesOnlyATitlePage() {
		withWorld(world -> {
			world.compose();

			assertEquals(1, world.pages().of(WORK).size(),
				"a page appeared for an event the author holds nothing about");
			assertEquals(1, world.pages().pages(WORK));
		});
	}

	/**
	 * <b>Length follows the narration, and nothing else answers the question.</b> The same work is
	 * longer once its author has something to say about what it is about.
	 */
	@Test
	void aWorkIsAsLongAsItsAuthorHadToSay() {
		withWorld(world -> {
			world.compose();

			int silent = world.pages().pages(WORK);

			world.everyoneHeard();
			world.pools.grant(SCHOLAR, ANNALS.grant());

			assertTrue(world.pages().pages(WORK) > silent,
				"an author who was told about the battle wrote a book no longer than the one they "
						+ "wrote knowing nothing");
		});
	}

	/** A work the ledger has lost is a book with nothing in it, and still an item you can open. */
	@Test
	void aWorkNobodyRemembersHasNoPagesAndStillHasALength() {
		withWorld(world -> {
			assertEquals(List.of(), world.pages().of(WORK));
			assertEquals(1, world.pages().pages(WORK));
		});
	}

	/**
	 * <b>Damage is a property of the object, not a coordinate pair.</b> A first volume that has lost
	 * its opening has lost its title page with it, and loses the same pages every time it is opened
	 * — from the work and the volume, with nothing written down.
	 */
	@Test
	void aVolumeThatLostItsOpeningLosesItsFrontMatterAndDoesSoStably() {
		withWorld(world -> {
			world.everyoneHeard();
			world.pools.grant(SCHOLAR, ANNALS.grant());
			world.compose();

			List<Component> whole = world.pages().of(WorkCarrier.Excerpt.of(WORK, 1));
			List<Component> torn = world.pages()
					.of(new WorkCarrier.Excerpt(WORK, 1, Damage.OPENING));

			assertTrue(torn.size() < whole.size(), "a damaged book lost nothing");
			assertFalse(torn.getFirst().getString().contains("In the year " + COMPOSED),
				"a book missing its front still opened on its title page");
			assertEquals(torn, world.pages().of(new WorkCarrier.Excerpt(WORK, 1, Damage.OPENING)),
				"the same torn book lost different pages on a second opening");
		});
	}

	/** The ledgers a page is made out of, and the knobs these tests turn. */
	private static final class World {
		private final ContentLedgerData contentData = new ContentLedgerData();
		private final ContentLedger content = new ContentLedger(contentData);
		private final ClaimLedger beliefs = new ClaimLedger(new ClaimLedgerData());
		private final KnowledgePoolData pools = new KnowledgePoolData();
		private final FigureLedger figures = new FigureLedger(new FigureLedgerData(),
				new TombstoneLedgerData(), (site, race) -> {
				});

		private final TextSets sets;

		private World(TextSets sets) {
			this.sets = sets;
		}

		private TitleRenderer titles() {
			return new TitleRenderer(NAMES, WordTables.NONE, sets);
		}

		private Pages pages() {
			return new Pages(content, figures, titles(),
					beliefs, pools,
					new Recollection(ShippedEventShapes.load(List.of(TestPacks.SHIPPED, root())),
							FLAGS, SUBJECTS),
					new BankedNarrator(NAMES, WordTables.NONE, sets, 4), SUBJECTS);
		}

		/** What everyone has heard, which is what an author with no version of their own writes. */
		private void everyoneHeard() {
			beliefs.hear(Testimony.of(TEST_EVENT)
					.naming("SUBJECT", KING)
					.naming("FOE", RIVAL)
					.naming("SITE", FORTRESS)
					.heldBy(BATTLE, HolderId.common(), 200));
		}

		private void compose() {
			compose(WORK, SCHOLAR);
		}

		private void compose(WorkId work, FigureId author) {
			compose(work, author, Optional.empty());
		}

		private void compose(WorkId work, FigureId author, Optional<TitleTuple> title) {
			content.register(new WrittenContent(work, title,
					Optional.of(author), CHRONICLE,
					List.of(new ContentReference(new ReferenceTarget.OfEntity(BATTLE),
							ReferenceRole.SUBJECT)),
					FORTRESS, COMPOSED, new Judgement(3)));
		}

		private String body(WorkId work) {
			return pages().of(work).stream().skip(1).map(Component::getString)
					.reduce((a, b) -> a + "\n" + b).orElse("");
		}

		private Path root() {
			return packs;
		}

		private Path packs;
	}

	@TempDir
	Path packs;

	/**
	 * A world with an event type and a bank this test ships, alongside the real ones. Written to
	 * disk rather than built in memory because that is how a pack supplies them (§1.8), and a test
	 * that bypassed the loader would not be testing the door they come through.
	 */
	private void withWorld(Consumer<World> body) {
		Path data = packs.resolve("data/dwarfcraft/dwarfcraft");

		write(data, "event_shape/test_event.json", List.of("""
				{
					"roles": [
						{ "token": "SUBJECT" },
						{ "token": "FOE", "requires": "%s" },
						{ "token": "SITE" }
					]
				}""".formatted(WAR_ANNALS)));

		write(data, "text/test_noun/subject.txt", List.of("the King", "the Rival", "the Fortress"));

		write(data, "text/test_title/plain.txt", List.of("[NAME]"));

		write(data, "text/event_prose/test_event.txt", List.of(
				"[NAME] met [FOE] at [SITE] in [YEAR]",
				"[NAME] was at [SITE] in [YEAR]",
				"[NAME] fought in [YEAR]",
				"there was fighting in [YEAR], [YEARS_AGO] years gone"));

		ShippedTextSets.with(List.of(TestPacks.SHIPPED, packs), sets -> {
			World world = new World(sets);
			world.packs = packs;
			body.accept(world);
		});
	}

	private static Name.Part part(String concept) {
		return new Name.Part(Identifier.parse("dwarfcraft:" + concept),
				Identifier.parse("dwarfcraft:noun"));
	}

	private static void write(Path data, String file, List<String> lines) {
		try {
			Path target = data.resolve(file);
			Files.createDirectories(target.getParent());
			Files.write(target, lines);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
