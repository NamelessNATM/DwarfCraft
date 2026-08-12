package com.dwarfcraft.sim.work;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.text.TextSet;
import com.dwarfcraft.sim.title.Binding;
import com.dwarfcraft.sim.title.TitleTuple;
import com.mojang.serialization.DataResult;

import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;

/**
 * The global ledger of §2.1: one record per work, forever, and nothing in it that counts.
 *
 * <p>{@link #nothingInTheLedgerCountsCopies} guards the deletion this ledger exists to make. The
 * record it replaced stored a copy count, which is a second answer to a question the event log
 * already answers — and the two disagree the first time a copy is made in a region that is later
 * dropped. A count is one field and one getter to add back, and it would pass every round-trip test
 * here, so its absence is asserted rather than trusted.
 */
class ContentLedgerTest {
	private static final long SEED = 0x0DDB_A11C_0FFE_E123L;
	private static final RegionId REGION = RegionId.of(SEED, 7, -12);

	private static final Identifier POEM = id("poem");

	private static final TitleTuple TITLE = new TitleTuple(id("book_art"),
			TextSet.keyOf("[NAME]"), Binding.FALLBACK, 42L);

	/** Words for the count that must stay a query over the copy events (§2.1). */
	private static final List<String> COUNTS = List.of("copies", "copy", "rarity", "fame", "lost");

	/**
	 * The §S2.3 contract, against the ids most likely to tempt an implementation into going and
	 * looking for something: works of regions this world has never generated, and uuids that were
	 * never derived at all. Every one answers, none throws, none is null.
	 */
	@Test
	void resolvingAnythingAnswersWithoutFailing() {
		ContentLedger ledger = new ContentLedger(new ContentLedgerData());
		Random random = new Random(SEED);

		List<WorkId> ids = new ArrayList<>();
		ids.add(WorkId.fromUuid(new UUID(0, 0)));

		for (int region = 0; region < 20; region++) {
			RegionId unvisited = RegionId.of(SEED, region, -region);

			for (int ordinal = 0; ordinal < 25; ordinal++) {
				ids.add(WorkId.of(unvisited, ordinal));
				ids.add(WorkId.fromUuid(new UUID(random.nextLong(), random.nextLong())));
			}
		}

		for (WorkId id : ids) {
			Optional<WrittenContent> resolved = ledger.resolve(id);
			assertNotNull(resolved, "resolve returned null for " + id.display());
			assertTrue(resolved.isEmpty(), "resolve invented a record for " + id.display());
			assertFalse(ledger.isRecorded(id));
		}
	}

	@Test
	void aRegisteredWorkResolvesToWhatWasComposed() {
		ContentLedgerData data = new ContentLedgerData();
		ContentLedger ledger = new ContentLedger(data);

		WrittenContent content = content(0);
		ledger.register(content);

		assertEquals(1, ledger.size());
		assertTrue(ledger.isRecorded(content.id()));
		assertEquals(Optional.of(content), ledger.resolve(content.id()));
	}

	/** A retried generation pass installs what it installed before, and installs it once. */
	@Test
	void registeringTheSameRecordTwiceIsANoOp() {
		ContentLedger ledger = new ContentLedger(new ContentLedgerData());

		ledger.register(content(0));
		ledger.register(content(0));

		assertEquals(1, ledger.size());
	}

	/**
	 * There is one author fact per work, permanently (§2.1) — every physical copy in the world
	 * points at the id, so overwriting one would rewrite books that already exist.
	 */
	@Test
	void registeringADifferentWorkUnderARecordedIdIsRefused() {
		ContentLedger ledger = new ContentLedger(new ContentLedgerData());
		ledger.register(content(0));

		WrittenContent impostor = new WrittenContent(WorkId.of(REGION, 0), Optional.of(TITLE),
				Optional.of(FigureId.of(REGION, 99)), POEM, List.of(), SiteId.of(REGION, 0), 1102,
				new Judgement(3));

		assertThrows(IllegalArgumentException.class, () -> ledger.register(impostor));
		assertEquals(Optional.of(content(0)), ledger.resolve(impostor.id()));
	}

	/**
	 * <b>The done criterion for the supersession.</b> Nothing on the ledger or its store hands out,
	 * takes or stores a copy count: it is a query against the events, and a method here would be a
	 * second answer to it (§2.1).
	 */
	@Test
	void nothingInTheLedgerCountsCopies() {
		for (Class<?> type : List.of(ContentLedger.class, ContentLedgerData.class)) {
			for (Method method : type.getDeclaredMethods()) {
				String name = method.getName().toLowerCase(Locale.ROOT);

				for (String count : COUNTS) {
					assertFalse(name.contains(count), type.getSimpleName() + "." + method.getName()
							+ " answers what the copy events answer; the count is derived (§2.1)");
				}
			}
		}
	}

	@Test
	void aLedgerSurvivesARoundTrip() {
		ContentLedgerData data = new ContentLedgerData();
		ContentLedger ledger = new ContentLedger(data);

		for (int ordinal = 0; ordinal < 32; ordinal++) {
			ledger.register(content(ordinal));
		}

		ContentLedgerData reloaded = roundTrip(data);

		assertEquals(data.size(), reloaded.size());
		assertEquals(data.entries(), reloaded.entries());
	}

	/** An unchanged ledger must not rewrite itself into different bytes every save. */
	@Test
	void encodingIsStable() {
		ContentLedgerData data = new ContentLedgerData();
		ContentLedger ledger = new ContentLedger(data);

		for (int ordinal = 0; ordinal < 16; ordinal++) {
			ledger.register(content(ordinal));
		}

		assertEquals(encode(data), encode(roundTrip(data)));
	}

	/** Every book in the world points at the id; two records under it is not a save to write. */
	@Test
	void twoRecordsUnderOneIdAreRefused() {
		DataResult<List<WrittenContent>> entries = WrittenContent.CODEC.listOf()
				.parse(NbtOps.INSTANCE, NbtOps.INSTANCE.createList(
						List.of(entry(content(0)), entry(content(0))).stream()));

		assertTrue(entries.result().isPresent(),
				"the duplicate check belongs to the ledger, not the entry codec");

		DataResult<ContentLedgerData> ledger =
				ContentLedgerData.CODEC.parse(NbtOps.INSTANCE, duplicated(content(0)));

		assertTrue(ledger.error().isPresent(), "a ledger with one work recorded twice was accepted");
	}

	private static Tag duplicated(WrittenContent content) {
		Tag entry = entry(content);
		Tag entries = NbtOps.INSTANCE.createList(List.of(entry, entry).stream());
		return NbtOps.INSTANCE.mapBuilder()
				.add("dataVersion", NbtOps.INSTANCE.createInt(ContentLedgerData.DATA_VERSION))
				.add("content", entries)
				.build(NbtOps.INSTANCE.empty())
				.getOrThrow();
	}

	private static Tag entry(WrittenContent content) {
		return WrittenContent.CODEC.encodeStart(NbtOps.INSTANCE, content).getOrThrow();
	}

	private static ContentLedgerData roundTrip(ContentLedgerData data) {
		return ContentLedgerData.CODEC.parse(NbtOps.INSTANCE, encode(data)).getOrThrow();
	}

	private static Tag encode(ContentLedgerData data) {
		return ContentLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
	}

	private static WrittenContent content(int ordinal) {
		return new WrittenContent(WorkId.of(REGION, ordinal), Optional.of(TITLE),
				Optional.of(FigureId.of(REGION, ordinal)), POEM,
				List.of(new ContentReference(new ReferenceTarget.OfTopic(id("iron")),
						ReferenceRole.SUBJECT)),
				SiteId.of(REGION, 0), 1102, new Judgement(3));
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
