package com.dwarfcraft.sim.work;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.ethics.Ethics;
import com.dwarfcraft.sim.ethics.EthicTrigger;
import com.dwarfcraft.sim.ethics.ShippedRegistries;
import com.dwarfcraft.sim.id.EventId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.knowledge.KnowledgeFlag;
import com.dwarfcraft.sim.knowledge.ShippedKnowledge;
import com.dwarfcraft.sim.value.ValueType;
import com.dwarfcraft.sim.value.Values;

import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

/**
 * What a work can be about (§2.1): things the world named, and abstractions it did not.
 *
 * <p>{@link #aWorkCanBeAboutAnAbstractValue} is B2's other done-criterion, and it draws its token
 * from the loaded value table rather than writing one out. A test that typed {@code "loyalty"}
 * itself would pass in a world where the tables declare nothing of the sort, which is exactly the
 * case the factories exist to make unreachable.
 */
class ReferenceTargetTest {
	private static final RegionId REGION = new RegionId(UUID.nameUUIDFromBytes("b2".getBytes()));

	/** The four id kinds §2.1 names, plus the two a work can also point at. */
	private static final List<com.dwarfcraft.sim.id.SimId> ENTITIES = List.of(
			FigureId.of(REGION, 1), SiteId.of(REGION, 1), EventId.of(REGION, 1), WorkId.of(REGION, 1));

	/** <b>B2's done-criterion.</b> An essay on duty is about duty, not about a figure standing in for it. */
	@Test
	void aWorkCanBeAboutAnAbstractValue() {
		Values values = ShippedRegistries.values();
		ValueType value = values.type(values.ids().getFirst()).orElseThrow();

		ContentReference agenda =
				new ContentReference(ReferenceTarget.of(value), ReferenceRole.VALUE_AGENDA);

		assertEquals(new ReferenceTarget.OfTopic(value.id()), agenda.target());
		assertTrue(agenda.role().grantsKnowledge(), "the role a work argues a value in must grant, "
				+ "or a work about an abstraction teaches nothing (§2.5)");
		assertEquals(agenda, roundTrip(agenda));
	}

	/** And about an act, whose token comes off the same §7 reload from the disjoint key space. */
	@Test
	void aWorkCanBeAboutAnAct() {
		Ethics ethics = ShippedRegistries.ethics();
		EthicTrigger trigger = ethics.trigger(ethics.triggers().getFirst()).orElseThrow();

		ContentReference lesson =
				new ContentReference(ReferenceTarget.of(trigger), ReferenceRole.MORAL_LESSON);

		assertEquals(new ReferenceTarget.OfTopic(trigger.id()), lesson.target());
		assertEquals(lesson, roundTrip(lesson));
	}

	/** Figures, sites, events and works are all one shape on disk, tagged rather than inferred. */
	@Test
	void everyEntityKindRoundTrips() {
		for (com.dwarfcraft.sim.id.SimId id : ENTITIES) {
			ContentReference ref =
					new ContentReference(ReferenceTarget.of(id), ReferenceRole.CHAPTER);

			assertEquals(ref, roundTrip(ref));
			assertEquals(ReferenceTarget.Kind.ENTITY, ref.target().kind());
		}
	}

	/**
	 * <b>D1's done-criterion.</b> A work can point at a fact directly, which is what lets a book
	 * <em>be</em> the mechanism carrying a specific piece of knowledge (§2.5). An ordinary topic on
	 * this record and no new shape: the flag was always the third thing an {@code OfTopic} could
	 * name, and its arrival changes nothing here.
	 */
	@Test
	void aWorkCanBeAboutAFact() {
		KnowledgeFlag theorem = ShippedKnowledge.load()
				.flag(Identifier.parse("dwarfcraft:mathematics/geometry/geometric_mean_theorem"))
				.orElseThrow();

		ContentReference subject =
				new ContentReference(ReferenceTarget.of(theorem), ReferenceRole.SUBJECT);

		assertEquals(new ReferenceTarget.OfTopic(theorem.id()), subject.target());
		assertEquals(ReferenceTarget.Kind.TOPIC, subject.target().kind());
		assertTrue(subject.role().grantsKnowledge(), "a work about a fact must be able to teach it");
		assertEquals(subject, roundTrip(subject));
	}

	/** A mention of an abstraction is still a mention: the gate reads the role, never the target. */
	@Test
	void theGateDoesNotDependOnWhatIsPointedAt() {
		ReferenceTarget topic = new ReferenceTarget.OfTopic(Identifier.parse("dwarfcraft:truth"));

		assertTrue(new ContentReference(topic, ReferenceRole.SUBJECT).role().grantsKnowledge());
		assertFalse(new ContentReference(topic, ReferenceRole.CHARACTER).role().grantsKnowledge());
	}

	private static ContentReference roundTrip(ContentReference ref) {
		Tag written = ContentReference.CODEC.encodeStart(NbtOps.INSTANCE, ref).getOrThrow();
		return ContentReference.CODEC.parse(NbtOps.INSTANCE, written).getOrThrow();
	}
}
