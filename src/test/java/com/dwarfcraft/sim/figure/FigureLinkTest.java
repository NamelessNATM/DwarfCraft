package com.dwarfcraft.sim.figure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.name.Name;

import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Random;

/**
 * The link store itself (B1): what a relationship is, which way round it is stored, and what
 * survives a save.
 *
 * <p>The other half of B1 — that links survive the region write-back and eviction — is
 * {@code RegionLinkCommitTest}, because it needs a committer and a scratch buffer.
 */
class FigureLinkTest {
	private static final RegionId REGION = RegionId.of(0x1234_5678_9ABC_DEF0L, -3, 42);

	private static final Identifier DWARF = Identifier.fromNamespaceAndPath("dwarfcraft", "dwarf");

	private static final Identifier MASON = Identifier.withDefaultNamespace("mason");

	private static final Name NAME = new Name(
			Identifier.fromNamespaceAndPath("dwarfcraft", "dwarvish"),
			Identifier.fromNamespaceAndPath("dwarfcraft", "person"),
			List.of(new Name.Part(Identifier.fromNamespaceAndPath("dwarfcraft", "iron"),
					Identifier.fromNamespaceAndPath("dwarfcraft", "noun"))));

	/**
	 * <b>One record answers from both ends.</b> The store holds descent as the child naming the
	 * parent and nothing else, so a mother's children are found through the same rows her children
	 * hold her through. Two rows would be two facts that could disagree, and nothing would be
	 * enforcing that they did not — which is the argument {@link Relationship} already makes for
	 * friendship and which parentage does not get to opt out of.
	 */
	@Test
	void aParentLinkIsStoredOnceAndReadsFromEitherEnd() {
		RelationLedger links = ledger();
		FigureId mother = figure(0);
		FigureId child = figure(1);

		links.relate(child, LinkKind.MOTHER, mother, 140);

		assertEquals(1, links.size(), "one fact is one row");

		assertEquals(Optional.of(mother), links.only(child, LinkKind.MOTHER));
		assertEquals(List.of(child), links.of(mother, LinkKind.CHILD));

		Relationship link = links.of(mother).getFirst();
		assertEquals(LinkKind.CHILD, link.kindSeenBy(mother));
		assertEquals(LinkKind.MOTHER, link.kindSeenBy(child));
		assertEquals(links.of(child).getFirst(), link, "both ends reach the same row");
	}

	/**
	 * <b>{@link LinkKind#CHILD} is a way of reading a link, not of writing one.</b> Accepting it
	 * would put the inverse of a fact on disk beside the fact, and it could not even say which
	 * parent it inverted — a child link names a parent without saying which one. Refused at the
	 * record, so every door that builds one is refused with it.
	 */
	@Test
	void aChildLinkCannotBeWritten() {
		RelationLedger links = ledger();

		assertThrows(IllegalArgumentException.class,
				() -> links.relate(figure(0), LinkKind.CHILD, figure(1), 140));
		assertThrows(IllegalArgumentException.class,
				() -> new Relationship(figure(0), figure(1), LinkKind.CHILD, 140));
		assertThrows(IllegalStateException.class, LinkKind.CHILD::inverse);

		assertEquals(0, links.size());
	}

	/**
	 * <b>A symmetric link is one row whichever way it is offered.</b> A marriage recorded from the
	 * wife and then from the husband is one marriage; storing both would let the two disagree about
	 * the year it began, which is a year history is rendered from.
	 */
	@Test
	void aSpouseLinkIsTheSameRecordFromEitherSide() {
		RelationLedger links = ledger();
		FigureId one = figure(0);
		FigureId other = figure(1);

		links.relate(one, LinkKind.SPOUSE, other, 200);
		links.relate(other, LinkKind.SPOUSE, one, 260);

		assertEquals(1, links.size());
		assertEquals(200, links.all().getFirst().since(), "the first record is the one that counts");
		assertEquals(Optional.of(other), links.only(one, LinkKind.SPOUSE));
		assertEquals(Optional.of(one), links.only(other, LinkKind.SPOUSE));
	}

	/**
	 * <b>Widowhood rewrites the row rather than appending beside it (§3.4).</b> The pair ends holding
	 * one record, not two, and the year on it is still the year they married — the death year is on
	 * the figure, and this record's only job is to say the marriage happened and has ended.
	 *
	 * <p>The two assertions that make this the shape rather than a detail: {@code only(SPOUSE)} is
	 * empty afterwards, so <em>married</em> keeps meaning both are alive and no reader has to subtract
	 * anything; and the survivor may marry again without holding two spouse links, which {@code only}
	 * would throw on. A superseding second row would fail both.
	 */
	@Test
	void widowingRetypesTheMarriageInPlaceAndKeepsTheYearItBegan() {
		RelationLedger links = ledger();
		FigureId widow = figure(0);
		FigureId died = figure(1);
		FigureId second = figure(2);

		links.relate(widow, LinkKind.SPOUSE, died, 200);

		assertTrue(links.widow(widow, died));
		assertFalse(links.widow(widow, died), "a marriage already ended was ended a second time");

		assertEquals(1, links.size(), "the pair holds two rows for one marriage");
		assertEquals(Optional.empty(), links.only(widow, LinkKind.SPOUSE));
		assertEquals(Optional.of(died), links.only(widow, LinkKind.DECEASED_SPOUSE));
		assertEquals(200, links.of(widow).getFirst().since(),
			"the conversion spent the year they married to store a death year that is on the figure");

		// The index is in step on both ends, which a remove-and-put has to keep by hand.
		assertEquals(Optional.of(widow), links.only(died, LinkKind.DECEASED_SPOUSE));

		links.relate(widow, LinkKind.SPOUSE, second, 240);
		assertEquals(Optional.of(second), links.only(widow, LinkKind.SPOUSE));
	}

	/** Nothing else is retypable: widowhood is the one kind change in the design. */
	@Test
	void onlyAMarriageCanBeWidowed() {
		RelationLedger links = ledger();
		FigureId child = figure(0);
		FigureId mother = figure(1);

		links.relate(child, LinkKind.MOTHER, mother, 200);

		assertFalse(links.widow(child, mother), "a parentage was found where a marriage was asked for");
		assertEquals(Optional.of(mother), links.only(child, LinkKind.MOTHER));
		assertThrows(IllegalStateException.class, () -> links.of(child).getFirst().widowed());
	}

	/**
	 * <b>A pair can hold more than one kind, and the kinds do not collide.</b> Keying on the pair
	 * alone would make a marriage a no-op between two people who had already been recorded as
	 * friends — the silent kind of loss, since nothing counts links and nobody would be short of
	 * anything they knew to expect.
	 */
	@Test
	void twoKindsBetweenOnePairAreTwoLinks() {
		RelationLedger links = ledger();
		FigureId one = figure(0);
		FigureId other = figure(1);

		links.relate(one, LinkKind.FRIEND, other, 100);
		links.relate(one, LinkKind.SPOUSE, other, 120);
		links.relate(one, LinkKind.DECEASED_SPOUSE, other, 180);

		assertEquals(3, links.size());
		assertEquals(3, links.of(one).size());
		assertEquals(Optional.of(other), links.only(one, LinkKind.SPOUSE));
		assertEquals(Optional.of(other), links.only(one, LinkKind.DECEASED_SPOUSE));
	}

	/**
	 * <b>A link to a stripped figure still resolves, and so does the figure (§S2.3, §S8.3).</b> This
	 * is the whole return on tombstones applied to descent: a mother whose full record has gone is a
	 * mother the world remembers little about, not a mother who was never anybody's. The link store
	 * resolves no ids at all, so stripping cannot reach it — nothing sweeps, nothing repairs, and
	 * the reference is untouched by losing its record.
	 */
	@Test
	void aLinkToAStrippedFigureStillResolves() {
		FigureLedgerData records = new FigureLedgerData();
		TombstoneLedgerData tombstones = new TombstoneLedgerData();
		FigureLedger figures = new FigureLedger(records, tombstones, (site, race) -> {
		});

		RelationLedger links = ledger();
		FigureId mother = figure(0);
		FigureId child = figure(1);

		records.put(Figure.restore(mother, NAME, DWARF, 100, OptionalInt.of(190),
				Optional.of(DeathCauses.OLD_AGE), MASON, Optional.empty(), Optional.empty(),
				DeedCounts.EMPTY, Genome.EMPTY));

		links.relate(child, LinkKind.MOTHER, mother, 140);

		assertEquals(FigureView.Kind.FIGURE, figures.resolve(mother).orElseThrow().kind());

		figures.strip(mother, Optional.empty());

		assertEquals(1, links.size(), "stripping a record does not touch a link that names it");
		assertEquals(Optional.of(mother), links.only(child, LinkKind.MOTHER));
		assertEquals(List.of(child), links.of(mother, LinkKind.CHILD),
				"and she is still findable from her own end");

		FigureView stub = figures.resolve(mother).orElseThrow();
		assertEquals(FigureView.Kind.TOMBSTONE, stub.kind());
		assertTrue(stub.isStripped());

		// And an id the world has no record of at all is an absence rather than an error path: the
		// link answers, the resolve does not, and neither of them throws.
		links.relate(child, LinkKind.FATHER, figure(9), 140);
		assertEquals(Optional.of(figure(9)), links.only(child, LinkKind.FATHER));
		assertTrue(figures.resolve(figure(9)).isEmpty());
	}

	/** <b>A second mother is a defect, and is said loudly rather than picked between.</b> */
	@Test
	void twoMothersAreRefusedRatherThanResolved() {
		RelationLedger links = ledger();
		FigureId child = figure(0);

		links.relate(child, LinkKind.MOTHER, figure(1), 140);
		links.relate(child, LinkKind.MOTHER, figure(2), 140);

		assertEquals(2, links.of(child, LinkKind.MOTHER).size(), "the rows are both there");
		assertThrows(IllegalStateException.class, () -> links.only(child, LinkKind.MOTHER));
	}

	/** <b>Nobody is anything to themselves.</b> */
	@Test
	void aFigureCannotLinkToThemselves() {
		assertThrows(IllegalArgumentException.class,
				() -> new Relationship(figure(0), figure(0), LinkKind.SPOUSE, 100));
	}

	/**
	 * <b>The store survives a save unchanged, and encodes to identical bytes twice.</b> The second
	 * encode is the part that matters: the index is rebuilt on load rather than written, and a
	 * store whose file order came from its map order would rewrite every relationship file on every
	 * autosave for no change.
	 */
	@Test
	void thousandsOfLinksSurviveASaveAndReloadUnchanged() {
		RelationLedgerData data = new RelationLedgerData();
		RelationLedger links = new RelationLedger(data);
		LinkKind[] kinds = {LinkKind.MOTHER, LinkKind.FATHER, LinkKind.SPOUSE,
				LinkKind.DECEASED_SPOUSE, LinkKind.FRIEND, LinkKind.RIVAL};
		Random random = new Random(7);

		for (int i = 0; i < 5000; i++) {
			int subject = random.nextInt(2000);
			int object = random.nextInt(2000);

			if (subject == object) {
				continue;
			}

			links.relate(figure(subject), kinds[random.nextInt(kinds.length)], figure(object),
					900 + random.nextInt(300));
		}

		Tag encoded = RelationLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
		RelationLedgerData reloaded =
				RelationLedgerData.CODEC.parse(NbtOps.INSTANCE, encoded).getOrThrow();

		assertEquals(data.size(), reloaded.size());
		assertEquals(data.entries(), reloaded.entries());
		assertEquals(encoded, RelationLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, reloaded).getOrThrow());

		// The derived index came back too, from the records rather than from the file.
		RelationLedger after = new RelationLedger(reloaded);

		for (Relationship link : data.entries()) {
			assertTrue(after.of(link.from()).contains(link));
			assertTrue(after.of(link.to()).contains(link), "and from the end that did not store it");
		}

		assertEquals(data.linkedFigureCount(), reloaded.linkedFigureCount());
	}

	/** <b>A file holding one bond twice is refused rather than half-loaded.</b> */
	@Test
	void aFileWithADuplicateBondIsRefused() {
		Relationship link = new Relationship(figure(0), figure(1), LinkKind.SPOUSE, 100);
		RelationLedgerData data = new RelationLedgerData();
		data.put(link);

		Tag encoded = RelationLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
		Tag doubled = duplicateTheOnlyEntry(encoded);

		assertTrue(RelationLedgerData.CODEC.parse(NbtOps.INSTANCE, doubled).error().isPresent());
	}

	/** <b>A file this build cannot read stops the load rather than opening empty (§S6.5).</b> */
	@Test
	void anUnknownVersionIsRefused() {
		net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
		tag.putInt(com.dwarfcraft.sim.save.SaveFormat.VERSION_KEY, RelationLedgerData.DATA_VERSION + 1);

		assertTrue(RelationLedgerData.CODEC.parse(NbtOps.INSTANCE, tag).error().isPresent());
		assertFalse(RelationLedgerData.FORMAT.readableVersions().isEmpty());
	}

	private static Tag duplicateTheOnlyEntry(Tag encoded) {
		net.minecraft.nbt.CompoundTag root = (net.minecraft.nbt.CompoundTag) encoded;
		net.minecraft.nbt.ListTag entries = root.getList("relations").orElseThrow();
		net.minecraft.nbt.ListTag doubled = new net.minecraft.nbt.ListTag();
		doubled.add(entries.get(0));
		doubled.add(entries.get(0));
		root.put("relations", doubled);
		return root;
	}

	private static RelationLedger ledger() {
		return new RelationLedger(new RelationLedgerData());
	}

	private static FigureId figure(int ordinal) {
		return FigureId.of(REGION, ordinal);
	}
}
