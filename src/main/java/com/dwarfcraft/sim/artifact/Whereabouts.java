package com.dwarfcraft.sim.artifact;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.dwarfcraft.sim.id.SiteId;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.util.StringRepresentable;

import java.util.Objects;

/**
 * Where a locatable object is: at a site, on a person, or lost (§2.4).
 *
 * <p><b>Three states, and the type is what makes them three.</b> A pair of optionals beside each
 * other — a site and a holder — would admit both set and neither set, which are a book in two
 * places and a book in none-but-not-lost, and the rule keeping them out would live in a comment.
 * Here the illegal states cannot be written down, so nothing has to enforce them and no reader has
 * to handle a case the world cannot produce. Every consumer switches over the three, exhaustively,
 * and adding a fourth breaks the switches rather than silently falling through one of them.
 *
 * <p><b>This is current location, not last known.</b> The slot is overwritten on every transition
 * and keeps no history: what somebody <em>believes</em> about where a thing lies is a claim in the
 * belief ledger, carrying its own holder and its own date, and it is allowed to be wrong and stale
 * for exactly as long as nobody goes and looks (§2.6). Reading this to answer a figure's question
 * would hand them the truth and delete the distance between the world and what is known of it.
 *
 * <p><b>Nothing here records where the object came from.</b> Once it moves, the place that made it
 * is unrecoverable from the object, and that is deliberate: provenance is a query over the event
 * log or it does not exist, never a second field on the slot that every later writer would have to
 * remember not to clear.
 *
 * <p>A site rather than a site and a shelf. Which structure inside a place holds a thing is settled
 * when the place is realised and derived again the next time (§S6.2), so storing it here would put
 * region state in a global ledger and give it a second chance to disagree.
 *
 * <p><b>Being at a site carries one further bit, and being on a person cannot</b> (Artifacts §5.2).
 * A thing at a place is either in that place's keeping or lying wherever it was last dropped, and
 * which of the two decides how a realisation puts the object down. That flag is a component of
 * {@link AtSite} rather than a field beside the slot, for the reason the slot is a sealed type at
 * all: on the record it would admit <em>carried and scattered</em>, a state with no meaning that
 * every reader would then have to decide what to do with. Here a carried object has no flag to be
 * wrong about.
 */
public sealed interface Whereabouts {
	/**
	 * Tagged on disk rather than inferred from which field is present. The tag is what makes the
	 * three states exclusive in the file as well as in the type — a reader inferring the state from
	 * presence would have to decide what a record with both fields meant, and there is no answer.
	 */
	Codec<Whereabouts> CODEC = Kind.CODEC.dispatch("kind", Whereabouts::kind, Kind::codec);

	/**
	 * <b>Frozen: the shape saves up to artifact-ledger v7 wrote, before a site placement said which
	 * of the two it was.</b> Everything it reads at a site comes back {@link Placement#KEPT}, and the
	 * one case where that is the wrong reading is repaired by the reader that has the evidence —
	 * {@code ArtifactLedgerData} knows the displacement log, and in a v7 world the only thing that
	 * ever moved an object to a site was a death, which scatters it (§5.4). A codec sees one entry
	 * and cannot know that, so it reads the flag down: down is the state a file that recorded no
	 * loss actually describes, and raising it here would strew every library across its own floor at
	 * the first realisation.
	 */
	Codec<Whereabouts> V7_CODEC = Kind.CODEC.dispatch("kind", Whereabouts::kind,
			kind -> kind == Kind.AT_SITE ? Kind.V7_AT_SITE : kind.codec());

	Kind kind();

	/**
	 * <b>In a place's keeping</b>: shelved, stored, set on its altar — at the site and in a building
	 * of it. A reference like every other (§S2.1): the site may no longer resolve.
	 */
	static Whereabouts kept(SiteId site) {
		return new AtSite(site, Placement.KEPT);
	}

	/**
	 * <b>At the site and in nobody's keeping</b>: dropped where its holder fell, left behind when the
	 * place was sacked. The site is as precise as the world gets — where inside it the thing lies is
	 * decided when the place is realised (§5.2), and re-decided every time it is.
	 */
	static Whereabouts scattered(SiteId site) {
		return new AtSite(site, Placement.SCATTERED);
	}

	/** On a person, and travelling with them — including to wherever they die (§2.4). */
	static Whereabouts carriedBy(FigureId holder) {
		return new Carried(holder);
	}

	/**
	 * Lost: not at a site, not on anyone. An ordinary state and a permanent one until something
	 * moves it, not a failure and not an absence of information — a work that is nowhere is a work
	 * the world has, that is in no place the world can name.
	 */
	static Whereabouts nowhere() {
		return Nowhere.INSTANCE;
	}

	/**
	 * <b>Whether a realisation has to strew this rather than put it away</b> (Artifacts §5.2). Only a
	 * thing at a site can be: a carried object goes on its owner and a lost one is in no place to be
	 * strewn across, so both answer no because there is no state in which they could answer anything
	 * else — which is the whole reason the flag is a component of {@link AtSite}.
	 */
	default boolean isScattered() {
		return this instanceof AtSite lying && lying.placement() == Placement.SCATTERED;
	}

	/** At a settlement the world named, in that place's keeping or loose in it. */
	record AtSite(SiteId site, Placement placement) implements Whereabouts {
		public AtSite {
			Objects.requireNonNull(site, "site");
			Objects.requireNonNull(placement, "placement");
		}

		@Override
		public Kind kind() {
			return Kind.AT_SITE;
		}

		@Override
		public String toString() {
			return placement.describe() + " " + site.display();
		}
	}

	/** In the hands of a figure, who may since have died. */
	record Carried(FigureId holder) implements Whereabouts {
		public Carried {
			Objects.requireNonNull(holder, "holder");
		}

		@Override
		public Kind kind() {
			return Kind.CARRIED;
		}

		@Override
		public String toString() {
			return "carried by " + holder.display();
		}
	}

	/**
	 * Nowhere at all. A record with no components, so two of them are equal and the ledger's
	 * idempotent re-register still sees an unchanged entry.
	 */
	record Nowhere() implements Whereabouts {
		/**
		 * Shared because there is nothing to distinguish two of these. Held on the record rather
		 * than on the interface so that {@link Kind}'s initialiser can name it without depending on
		 * whether {@code Whereabouts} has finished initialising.
		 */
		static final Nowhere INSTANCE = new Nowhere();

		@Override
		public Kind kind() {
			return Kind.NOWHERE;
		}

		@Override
		public String toString() {
			return "nowhere";
		}
	}

	/**
	 * <b>The flag: which of the two things last happened to an object lying at a site</b> (Artifacts
	 * §5.2). Two values and no third, because the question it answers has two answers — a realisation
	 * either strews the thing about the site or puts it in a building of it, and there is nothing in
	 * between for a value to mean.
	 *
	 * <p><b>Load-bearing before its consumer exists.</b> Nothing realises a site yet, so nothing reads
	 * this today; what writes it is already the difference between a book on an abbey's shelf and a
	 * book under the scholar who died carrying it into the abbey, and that difference is unrecoverable
	 * once a save has been written without it. Which is why the writers are split now rather than when
	 * the reader lands: there is no pass that could go back and work out which of the two an old entry
	 * was.
	 *
	 * <p>Not a latch and not sticky (§11.2): it is rewritten by every placement, in both directions, by
	 * disjoint sets of callers — the world's keepers raise nothing and its deaths clear nothing.
	 */
	enum Placement implements StringRepresentable {
		/** In the site's keeping. A realisation puts it in its building. */
		KEPT("kept", "kept at"),

		/** Loose at the site, wherever it was last put down. A realisation strews it. */
		SCATTERED("scattered", "scattered about");

		static final Codec<Placement> CODEC = StringRepresentable.fromEnum(Placement::values);

		private final String id;
		private final String description;

		Placement(String id, String description) {
			this.id = id;
			this.description = description;
		}

		String describe() {
			return description;
		}

		@Override
		public String getSerializedName() {
			return id;
		}
	}

	/** The three states, as they are tagged on disk. Never rename one: saves carry the string. */
	enum Kind implements StringRepresentable {
		AT_SITE("at_site", RecordCodecBuilder.<AtSite>mapCodec(instance -> instance.group(
				SimIdCodecs.SITE.fieldOf("site").forGetter(AtSite::site),
				// Mandatory, so that a v8 entry cannot be written without the world having decided
				// which of the two it is. The reading for a file that predates the flag is a frozen
				// codec's answer, not a default that every later writer could also fall into.
				Placement.CODEC.fieldOf("placement").forGetter(AtSite::placement))
				.apply(instance, AtSite::new))),

		CARRIED("carried", RecordCodecBuilder.<Carried>mapCodec(instance -> instance.group(
				SimIdCodecs.FIGURE.fieldOf("holder").forGetter(Carried::holder))
				.apply(instance, Carried::new))),

		/** No fields, because being lost says nothing about where. The tag is the whole state. */
		NOWHERE("nowhere", MapCodec.unit(Nowhere.INSTANCE));

		static final Codec<Kind> CODEC = StringRepresentable.fromEnum(Kind::values);

		/**
		 * Frozen: a site placement as it was written before there was a flag on one, for
		 * {@link Whereabouts#V7_CODEC}. It encodes as well as decodes, because the tests that build an
		 * old file to load have to be able to write the old shape — and what it must never do is emit a
		 * field its version did not have.
		 */
		static final MapCodec<AtSite> V7_AT_SITE = SimIdCodecs.SITE.fieldOf("site")
				.xmap(site -> new AtSite(site, Placement.KEPT), AtSite::site);

		private final String id;
		private final MapCodec<? extends Whereabouts> codec;

		Kind(String id, MapCodec<? extends Whereabouts> codec) {
			this.id = id;
			this.codec = codec;
		}

		MapCodec<? extends Whereabouts> codec() {
			return codec;
		}

		@Override
		public String getSerializedName() {
			return id;
		}
	}
}
