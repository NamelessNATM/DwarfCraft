package com.dwarfcraft.sim.artifact;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.id.ArtifactId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.save.SaveFormat;
import com.dwarfcraft.sim.title.TitleTuple;
import com.dwarfcraft.sim.work.WorkCarrier;

import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

/**
 * The record generalized off the work carrier (Artifacts §1): <b>a crown can hold one, and every
 * book that already did still does.</b>
 *
 * <p>Until now the only thing the world could name was a text, so the record held a
 * {@link WorkCarrier} and every reader assumed one. Naming is a consequence of an event and most
 * events name objects that are not books (§1.1), so the object is now tagged with what it is. That
 * is a change to the shape of every entry in a shipped save, which is what the frozen v4 reader and
 * the load test below exist for — a world that has been played does not get to lose its library.
 */
class NamedTest {
	private static final long SEED = 0x1234_5678_9ABC_DEF0L;
	private static final RegionId REGION = RegionId.of(SEED, -3, 42);
	private static final Identifier CROWN = Identifier.fromNamespaceAndPath("minecraft", "golden_helmet");

	/**
	 * A named thing keeps what it is and nothing else about the object. No count, no damage, no
	 * enchantments: physically an artifact is exactly the item it was before (§1), so a second copy
	 * of the item's own state here would be a second answer to what the item is like.
	 */
	@Test
	void aNamedThingIsAnIdentifierAndNothingElse() {
		Named thing = Named.thing(CROWN);

		assertEquals(Optional.empty(), thing.work(),
			"a thing answers with a work; only a text has one, and a reader that got one here would "
					+ "look the crown up in the content ledger");
		assertEquals(Optional.empty(), thing.carried());

		assertEquals(thing, roundTrip(thing));
	}

	/** And a text still answers with its work, which is what every existing reader asks it. */
	@Test
	void aNamedTextStillAnswersWithItsWork() {
		WorkId work = WorkId.of(REGION, 0);
		Named text = Named.text(WorkCarrier.of(work, WorkCarrier.Excerpt.FIRST_VOLUME));

		assertEquals(Optional.of(work), text.work());
		assertTrue(text.carried().orElseThrow().carries(work));

		assertEquals(text, roundTrip(text));
	}

	/**
	 * <b>The case is tagged on disk</b>, so a reader never infers it from which field is present. The
	 * tags are the strings saves carry and renaming one silently orphans every record written under
	 * the old name.
	 */
	@Test
	void bothCasesAreTaggedAndTheTagsAreTheseStrings() {
		assertEquals("text", tagOf(Named.text(WorkCarrier.of(WorkId.of(REGION, 0),
				WorkCarrier.Excerpt.FIRST_VOLUME))));
		assertEquals("thing", tagOf(Named.thing(CROWN)));

		assertEquals(2, Named.Kind.values().length,
			"a third case exists and is not enumerated here; every shape a named object can take has "
					+ "to arrive at this test rather than beside it");
	}

	/**
	 * <b>A v4 save loads every entry as the text it was.</b> Not a guess: a v4 world had one mint and
	 * that mint proxied works, so every record such a file holds <em>is</em> a text — the only change
	 * is that the case is written down now instead of assumed by the reader.
	 *
	 * <p>The claims and the census ride across untouched, which is what makes this an entry whose
	 * object grew a tag rather than a table rewritten underneath a played world.
	 */
	@Test
	void aVersionFourSaveLoadsEveryEntryAsAText() {
		WorkId work = WorkId.of(REGION, 0);
		ArtifactRecord proxy = ArtifactRecord.unclaimed(ArtifactId.of(REGION, 0),
				WorkCarrier.of(work, WorkCarrier.Excerpt.FIRST_VOLUME),
				Optional.<TitleTuple>empty(),
				Creation.atSite(com.dwarfcraft.sim.id.SiteId.of(REGION, 0), 1043),
				Whereabouts.nowhere())
				.censused(new Census(com.dwarfcraft.sim.id.SiteId.of(REGION, 0), 1043));

		Tag entry = ArtifactRecord.V4_CODEC.encodeStart(NbtOps.INSTANCE, proxy).getOrThrow();

		// v4 wrote the carrier straight onto the entry, so the frozen reader must not emit a tag.
		assertFalse(NbtOps.INSTANCE.getMap(entry).getOrThrow().get("item").toString().contains("kind"),
			"the frozen v4 codec wrote the tag v4 never had, so this test is round-tripping the "
					+ "current shape and would pass with no migration at all");

		Tag file = NbtOps.INSTANCE.mapBuilder()
				.add(SaveFormat.VERSION_KEY, NbtOps.INSTANCE.createInt(4))
				.add("artifacts", NbtOps.INSTANCE.createList(List.of(entry).stream()))
				.build(NbtOps.INSTANCE.empty())
				.getOrThrow();

		ArtifactLedgerData loaded = ArtifactLedgerData.CODEC.parse(NbtOps.INSTANCE, file).getOrThrow();
		ArtifactRecord read = loaded.entries().getFirst();

		assertEquals(Named.text(WorkCarrier.of(work, WorkCarrier.Excerpt.FIRST_VOLUME)), read.item());
		assertEquals(proxy.title(), read.title());
		assertEquals(proxy.where(), read.where());
		assertEquals(proxy.claims(), read.claims());
		assertEquals(proxy.census(), read.census(),
			"a v4 entry came back as something other than what it was");

		// And the one thing it cannot come back with. A v4 file recorded nothing about how its
		// objects came to be, so the fixture's creation event is dropped by the frozen reader rather
		// than reconstructed from the slot (AR4).
		assertEquals(Optional.empty(), read.creation());
		assertEquals(Optional.of(work), read.proxies(),
			"a book that was findable before the upgrade is no longer findable by its work");
	}

	private static Named roundTrip(Named named) {
		return Named.CODEC.parse(NbtOps.INSTANCE,
				Named.CODEC.encodeStart(NbtOps.INSTANCE, named).getOrThrow()).getOrThrow();
	}

	private static String tagOf(Named named) {
		Tag encoded = Named.CODEC.encodeStart(NbtOps.INSTANCE, named).getOrThrow();
		return NbtOps.INSTANCE.getStringValue(
				NbtOps.INSTANCE.getMap(encoded).getOrThrow().get("kind")).getOrThrow();
	}
}
