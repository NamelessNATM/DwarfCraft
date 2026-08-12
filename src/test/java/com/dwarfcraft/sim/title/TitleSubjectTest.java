package com.dwarfcraft.sim.title;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.figure.Tombstone;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.name.NameRenderer;
import com.dwarfcraft.sim.text.ShippedTextSets;
import com.dwarfcraft.sim.text.TextSet;
import com.dwarfcraft.sim.text.TextSets;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * §2.2's three subjects, against the real shipped noun tables through the real loader (§S11.1).
 *
 * <p>The distributions are the point of most of these. A site that uses its proper name whenever it
 * has one, or an event that never delegates, both pass every functional test and produce a library
 * that reads wrong — so the odds are asserted rather than left to a comment.
 */
class TitleSubjectTest {
	private static final Identifier ART = id("dwarfcraft:book_art");

	private static final Identifier FORTRESS = id("dwarfcraft:fortress");
	private static final Identifier BATTLE = id("dwarfcraft:battle");
	/** A type nobody ships nouns for — the ordinary case, not a broken pack (§2.2). */
	private static final Identifier UNTABLED = id("dwarfcraft:no_such_type");

	private static final Name KRAGSPIRE = name("crag", "spire");
	private static final Name URIST = name("iron", "oath");

	/** Concept paths, so an assertion names what went in rather than what the lexicon says. */
	private static final NameRenderer NAMES = name -> name.parts().stream()
			.map(part -> part.concept().getPath())
			.collect(Collectors.joining(" "));

	@Test
	void aFigureIsTitledByTheirName() {
		ShippedTextSets.withShipped(sets -> {
			Binding binding = figure(URIST).titleSubject(ART, RandomSource.create(1L));

			assertEquals(new Binding.OfName(URIST), binding);
			assertEquals("iron oath", binding.subject(NAMES, sets));
		});
	}

	/**
	 * The case that pays for the split (§S2.3): a work outlives its author's full record, and the
	 * stub it resolves to still carries a name. There is no failure path here to test.
	 */
	@Test
	void aStrippedFigureStillYieldsTheirName() {
		ShippedTextSets.withShipped(sets -> assertEquals("iron oath",
				figure(URIST).titleSubject(ART, RandomSource.create(1L)).subject(NAMES, sets)));
	}

	@Test
	void anUnnamedSiteIsAlwaysGeneric() {
		ShippedTextSets.withShipped(sets -> {
			RandomSource random = RandomSource.create(4L);
			TextSet table = sets.get(id("dwarfcraft:site_noun/fortress")).orElseThrow();

			for (int i = 0; i < 200; i++) {
				Binding binding = site(FORTRESS, Optional.empty(), sets).titleSubject(ART, random);

				assertTrue(table.lines().contains(binding.subject(NAMES, sets)),
						"an unnamed site produced " + binding);
			}
		});
	}

	/** Most books about Kragspire are titled about "the Fortress" (§2.2). */
	@Test
	void aNamedSiteGoesGenericAboutTwoThirdsOfTheTime() {
		ShippedTextSets.withShipped(sets -> {
			RandomSource random = RandomSource.create(11L);
			int generic = 0;
			int rolls = 3000;

			for (int i = 0; i < rolls; i++) {
				if (site(FORTRESS, Optional.of(KRAGSPIRE), sets)
						.titleSubject(ART, random) instanceof Binding.OfNoun) {
					generic++;
				}
			}

			assertTrue(generic > rolls * 60 / 100 && generic < rolls * 74 / 100,
					"named sites went generic " + generic + " times in " + rolls
							+ "; §2.2 asks for roughly two-thirds");
		});
	}

	/**
	 * Widening, not falling back (§S10.4). The fallback is for having nothing to name after, and a
	 * site with a name and no noun table has something.
	 */
	@Test
	void aNamedSiteWhoseTypeShipsNoNounsKeepsItsName() {
		ShippedTextSets.withShipped(sets -> {
			RandomSource random = RandomSource.create(3L);

			for (int i = 0; i < 50; i++) {
				assertEquals(new Binding.OfName(KRAGSPIRE),
						site(UNTABLED, Optional.of(KRAGSPIRE), sets).titleSubject(ART, random));
			}
		});
	}

	@Test
	void anUnnamedSiteWithNoNounsFallsBackToTheToken() {
		ShippedTextSets.withShipped(sets -> assertSame(Binding.FALLBACK,
				site(UNTABLED, Optional.empty(), sets)
						.titleSubject(ART, RandomSource.create(3L))));
	}

	/** The noun is the type's, and the type's only — never text describing this one battle. */
	@Test
	void anEventWithNoParticipantsUsesItsTypeNoun() {
		ShippedTextSets.withShipped(sets -> {
			RandomSource random = RandomSource.create(7L);
			TextSet table = sets.get(id("dwarfcraft:event_noun/battle")).orElseThrow();

			for (int i = 0; i < 200; i++) {
				Binding binding = event(BATTLE, List.of(), sets).titleSubject(ART, random);

				assertTrue(table.lines().contains(binding.subject(NAMES, sets)),
						"an event produced a subject its type's table does not hold: " + binding);
			}
		});
	}

	/** Certain for the many event types with no noun of their own (§2.2). */
	@Test
	void anEventWithNoNounAlwaysDelegates() {
		ShippedTextSets.withShipped(sets -> {
			RandomSource random = RandomSource.create(8L);

			for (int i = 0; i < 200; i++) {
				assertEquals(new Binding.OfName(URIST),
						event(UNTABLED, List.of(figure(URIST)), sets).titleSubject(ART, random));
			}
		});
	}

	@Test
	void anEventWithANounDelegatesAboutHalfTheTime() {
		ShippedTextSets.withShipped(sets -> {
			RandomSource random = RandomSource.create(12L);
			int delegated = 0;
			int rolls = 3000;

			for (int i = 0; i < rolls; i++) {
				if (event(BATTLE, List.of(figure(URIST)), sets)
						.titleSubject(ART, random) instanceof Binding.OfName) {
					delegated++;
				}
			}

			assertTrue(delegated > rolls * 44 / 100 && delegated < rolls * 56 / 100,
					"events delegated " + delegated + " times in " + rolls + "; §2.2 asks for even "
							+ "odds when the type has a noun of its own");
		});
	}

	/** Uniform over participants, and it really does reach a site as well as a person. */
	@Test
	void delegationPicksUniformlyAcrossEveryKindOfParticipant() {
		ShippedTextSets.withShipped(sets -> {
			RandomSource random = RandomSource.create(13L);
			List<TitleSubject> participants =
					List.of(figure(URIST), site(FORTRESS, Optional.empty(), sets));
			int people = 0;
			int rolls = 2000;

			for (int i = 0; i < rolls; i++) {
				if (event(UNTABLED, participants, sets)
						.titleSubject(ART, random) instanceof Binding.OfName) {
					people++;
				}
			}

			assertTrue(people > rolls * 44 / 100 && people < rolls * 56 / 100,
					"delegation is not uniform over participants: " + people + " of " + rolls);
		});
	}

	/** Nothing to name it after and nothing it was: a random noun, via the looping fallback. */
	@Test
	void anEventWithNeitherNounNorParticipantsFallsBack() {
		ShippedTextSets.withShipped(sets -> assertSame(Binding.FALLBACK,
				event(UNTABLED, List.of(), sets).titleSubject(ART, RandomSource.create(5L))));
	}

	/** Subjects draw from the passed source and nothing else, so a seeded pass reproduces. */
	@Test
	void theSameSeedProducesTheSameSubject() {
		ShippedTextSets.withShipped(sets -> {
			TitleSubject subject = event(BATTLE,
					List.of(figure(URIST), site(FORTRESS, Optional.of(KRAGSPIRE), sets)), sets);

			assertEquals(bindings(subject, RandomSource.create(99L)),
					bindings(subject, RandomSource.create(99L)));
			assertNotEquals(bindings(subject, RandomSource.create(99L)),
					bindings(subject, RandomSource.create(100L)));
		});
	}

	/** A noun binding is a set and a key, so rewriting the line retitles what points at it. */
	@Test
	void aNounIsStoredAsItsLineRatherThanItsText() {
		ShippedTextSets.withShipped(sets -> {
			Binding binding = site(FORTRESS, Optional.empty(), sets)
					.titleSubject(ART, RandomSource.create(2L));

			Binding.OfNoun noun = assertNoun(binding);
			TextSet table = sets.get(noun.set()).orElseThrow();

			assertEquals(id("dwarfcraft:site_noun/fortress"), noun.set());
			assertEquals(table.byKey(noun.key()).orElseThrow(), binding.subject(NAMES, sets));
		});
	}

	/** A pack that rewrites a line out from under a stored binding widens rather than throwing. */
	@Test
	void aNounBindingIntoALineThatIsGoneWidensToTheFallback() {
		ShippedTextSets.withShipped(sets -> {
			Identifier table = id("dwarfcraft:site_noun/fortress");

			assertEquals(Binding.FALLBACK.subject(NAMES, sets),
					new Binding.OfNoun(table, TextSet.keyOf("the Reworded Halls")).subject(NAMES, sets));
			assertEquals(Binding.FALLBACK.subject(NAMES, sets),
					new Binding.OfNoun(id("dwarfcraft:site_noun/deleted"), 0).subject(NAMES, sets));
		});
	}

	private static List<Binding> bindings(TitleSubject subject, RandomSource random) {
		return java.util.stream.IntStream.range(0, 40)
				.mapToObj(i -> subject.titleSubject(ART, random))
				.toList();
	}

	private static Binding.OfNoun assertNoun(Binding binding) {
		assertTrue(binding instanceof Binding.OfNoun, "expected a noun table pick, got " + binding);
		return (Binding.OfNoun) binding;
	}

	/**
	 * A stub rather than a full {@code Figure}, because minting one debits the population pool
	 * (§S3.4) and titling has no business doing that — and because a stub is what half the real
	 * callers will be holding anyway.
	 */
	private static FigureSubject figure(Name name) {
		return new FigureSubject(new Tombstone(
				FigureId.of(new RegionId(UUID.nameUUIDFromBytes("title-test".getBytes())), 1),
				name, 100, OptionalInt.empty(), Optional.empty()));
	}

	private static SiteSubject site(Identifier type, Optional<Name> name, TextSets sets) {
		return SiteSubject.of(type, name, sets);
	}

	private static EventSubject event(Identifier type, List<TitleSubject> participants,
			TextSets sets) {
		return EventSubject.of(type, participants, sets);
	}

	private static Name name(String... concepts) {
		return new Name(id("dwarfcraft:dwarvish"), id("dwarfcraft:person"),
				java.util.Arrays.stream(concepts)
						.map(concept -> new Name.Part(id("dwarfcraft:" + concept),
								id("dwarfcraft:noun")))
						.toList());
	}

	private static Identifier id(String id) {
		return Identifier.parse(id);
	}
}
