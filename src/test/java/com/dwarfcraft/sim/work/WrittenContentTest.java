package com.dwarfcraft.sim.work;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.id.EventId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.text.TextSet;
import com.dwarfcraft.sim.title.Binding;
import com.dwarfcraft.sim.title.TitleTuple;

import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.lang.reflect.RecordComponent;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/**
 * §2.1's global record. The functional cases are ordinary; the two scans are not.
 *
 * <p>{@link #theRecordHasNoLocationOfAnyKind} is B1's done-criterion and guards a deletion. DF
 * builds a complete believed-location claim structure for written content — produced at five sites,
 * serialized into every save, and read by nothing — and the whole reason a text is a knowledge
 * object here is that we do not (§2.4). A field costs nothing to add and would never fail a test
 * that only round-trips what it wrote, so the absence is asserted rather than trusted.
 */
class WrittenContentTest {
	private static final RegionId REGION = new RegionId(UUID.nameUUIDFromBytes("b1".getBytes()));
	private static final WorkId WORK = WorkId.of(REGION, 1);
	private static final SiteId SITE = SiteId.of(REGION, 1);
	private static final FigureId AUTHOR = FigureId.of(REGION, 1);
	private static final EventId BATTLE = EventId.of(REGION, 1);

	private static final Identifier CHRONICLE = id("dwarfcraft:chronicle");

	private static final TitleTuple TITLE = new TitleTuple(id("dwarfcraft:book_art"),
			TextSet.keyOf("[NAME]"), Binding.FALLBACK, 42L);

	/** Everything §2.1 says a work is. A tenth is a design decision, and this test is where it lands. */
	private static final Set<String> COMPONENTS = Set.of("id", "title", "author", "form", "refs",
			"composedAt", "composedYear", "judgement");

	/**
	 * Words that would mean this record had grown a place. {@code composedAt} is provenance — where
	 * it was written, once, permanently — and is the one site here; a second would be somewhere a
	 * copy is thought to be, which is the claim structure §2.4 refuses.
	 */
	private static final List<String> PLACES = List.of("location", "position", "where", "held",
			"believ", "site", "region", "coord", "place");

	/** The same in types, which is how a place would arrive without a name that says so. */
	private static final List<String> PLACE_TYPES =
			List.of("SiteId", "RegionId", "Place", "BlockPos", "GlobalPos", "ChunkPos");

	/** The one slot allowed to hold a site: where it was written, once, permanently. */
	private static final String PROVENANCE = "WrittenContent.composedAt";

	/** And the other derived thing that must stay derived: how many copies exist (§2.1). */
	private static final List<String> COUNTS = List.of("copies", "copy", "rarity", "fame");

	@Test
	void aWorkRoundTripsThroughItsCodec() {
		WrittenContent content = content(List.of(
				new ContentReference(new ReferenceTarget.OfEntity(BATTLE), ReferenceRole.CHAPTER),
				new ContentReference(new ReferenceTarget.OfTopic(id("dwarfcraft:loyalty")),
						ReferenceRole.VALUE_AGENDA)));

		Tag written = WrittenContent.CODEC.encodeStart(NbtOps.INSTANCE, content).getOrThrow();

		assertEquals(content, WrittenContent.CODEC.parse(NbtOps.INSTANCE, written).getOrThrow());
	}

	/** An untitled form's work, an anonymous author and no references: all three are ordinary. */
	@Test
	void aWorkWithNoTitleNoAuthorAndNoReferencesRoundTrips() {
		WrittenContent content = new WrittenContent(WORK, Optional.empty(), Optional.empty(),
				id("dwarfcraft:letter"), List.of(), SITE, 1043, new Judgement(0));

		Tag written = WrittenContent.CODEC.encodeStart(NbtOps.INSTANCE, content).getOrThrow();

		assertFalse(content.isTitled());
		assertEquals(content, WrittenContent.CODEC.parse(NbtOps.INSTANCE, written).getOrThrow());
	}

	/**
	 * <b>B1's done-criterion.</b> No slot of this record, at any depth, is a place or could hold
	 * one. A text has no position, true or believed; only a locatable proxy does (§2.4).
	 */
	@Test
	void theRecordHasNoLocationOfAnyKind() {
		Deque<Class<?>> queue = new ArrayDeque<>(List.of(WrittenContent.class));
		Set<Class<?>> seen = new HashSet<>(queue);
		Set<String> inspected = new TreeSet<>();

		while (!queue.isEmpty()) {
			Class<?> type = queue.pop();

			// A sealed interface has none; it was pushed for its shapes, which are queued below.
			RecordComponent[] parts = type.getRecordComponents();

			for (RecordComponent part : parts == null ? new RecordComponent[0] : parts) {
				String slot = type.getSimpleName() + "." + part.getName();
				String name = part.getName().toLowerCase(Locale.ROOT);
				inspected.add(slot);

				for (String place : PLACES) {
					assertFalse(name.contains(place), slot + " is a place; a text is a knowledge "
							+ "object and has no location, true or believed (§2.4). Only a "
							+ "locatable proxy does.");
				}

				for (String count : COUNTS) {
					assertFalse(name.contains(count), slot + " stores what the event log already "
							+ "answers; copy count is a query, not a field (§2.1)");
				}

				for (Class<?> reachable : reachable(part)) {
					assertFalse(!slot.equals(PROVENANCE)
							&& (PLACE_TYPES.contains(reachable.getSimpleName())
									|| reachable.getSimpleName().endsWith("Claim")),
							slot + " reaches " + reachable.getSimpleName() + "; the only place on "
									+ "this record is where it was written (§2.4)");

					if (!reachable.getName().startsWith("com.dwarfcraft.")) {
						continue;
					}

					if ((reachable.isRecord() || reachable.isSealed()) && seen.add(reachable)) {
						queue.push(reachable);
					}

					// A sealed interface has no components of its own; its shapes have all of them,
					// and a place would be added to one of those rather than to the interface.
					if (reachable.isSealed()) {
						for (Class<?> shape : reachable.getPermittedSubclasses()) {
							if (seen.add(shape)) {
								queue.push(shape);
							}
						}
					}
				}
			}
		}

		assertTrue(seen.containsAll(List.of(ContentReference.class, ReferenceTarget.class,
				TitleTuple.class)), "the walk never reached the references or the title, so it "
						+ "would pass on slots it never inspected: " + seen);
		assertEquals(COMPONENTS, Arrays.stream(WrittenContent.class.getRecordComponents())
				.map(RecordComponent::getName).collect(java.util.stream.Collectors.toSet()),
				"the record grew or lost a field; §2.1 names these eight and the scans above are "
						+ "written against them: " + inspected);
	}

	/** One reference said twice is one reference — and an unchanged record encodes the same bytes. */
	@Test
	void repeatedReferencesAreOneReference() {
		ContentReference subject =
				new ContentReference(new ReferenceTarget.OfEntity(AUTHOR), ReferenceRole.SUBJECT);

		assertEquals(List.of(subject), content(List.of(subject, subject)).refs());
	}

	/** The same target in two roles is two references: a narrator who is also a character. */
	@Test
	void oneTargetInTwoRolesIsTwoReferences() {
		ReferenceTarget target = new ReferenceTarget.OfEntity(AUTHOR);
		WrittenContent content = content(List.of(
				new ContentReference(target, ReferenceRole.NARRATOR),
				new ContentReference(target, ReferenceRole.CHARACTER)));

		assertEquals(2, content.refs().size());
		assertEquals(1, content.refs(ReferenceRole.NARRATOR).size());
	}

	/**
	 * A record holds no length, of any kind. How long a work runs is how much its author had to say
	 * (§2.3), so a field here would be a second answer that goes wrong the first time a bank is
	 * deepened — the same defect the location claim would have been.
	 */
	@Test
	void aRecordCarriesNoLength() {
		for (RecordComponent part : WrittenContent.class.getRecordComponents()) {
			assertFalse(part.getName().toLowerCase(java.util.Locale.ROOT).contains("page"),
				"a work record grew a page count back: " + part.getName());
		}

		for (RecordComponent part : Judgement.class.getRecordComponents()) {
			assertFalse(part.getName().toLowerCase(java.util.Locale.ROOT).contains("page"),
				"the judgement grew a page count back: " + part.getName());
		}
	}

	private static WrittenContent content(List<ContentReference> refs) {
		return new WrittenContent(WORK, Optional.of(TITLE), Optional.of(AUTHOR), CHRONICLE, refs,
				SITE, 1043, new Judgement(3));
	}

	/**
	 * The types one component can hold: its own, plus whatever a generic parameter names — an
	 * {@code Optional<LocationClaim>} and a {@code List<LocationClaim>} are the two shapes a place
	 * would arrive in without the component's own type saying so.
	 */
	private static List<Class<?>> reachable(RecordComponent part) {
		List<Class<?>> types = new java.util.ArrayList<>();
		types.add(part.getType());

		if (part.getGenericType() instanceof java.lang.reflect.ParameterizedType generic) {
			for (java.lang.reflect.Type argument : generic.getActualTypeArguments()) {
				if (argument instanceof Class<?> type) {
					types.add(type);
				}
			}
		}

		return types;
	}

	private static Identifier id(String id) {
		return Identifier.parse(id);
	}
}
