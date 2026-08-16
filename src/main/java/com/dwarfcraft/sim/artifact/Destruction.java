package com.dwarfcraft.sim.artifact;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.dwarfcraft.sim.id.SiteId;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Objects;
import java.util.Optional;

/**
 * The act that ended an object: whose hand, which place, which year (Artifacts §7.1).
 *
 * <p><b>Attrition can never destroy a named object; events always can.</b> Elsewhere that rule is
 * bought with immunity — an artifact takes no wear and no fire — and here it is bought by the record
 * being independent of the item (§7.2). So there is no immunity anywhere in this mod, and what an
 * object's destruction produces is this: a dated event on a record that goes on existing. The object
 * becomes a thing that <em>was</em>, nameable, discussable and findable in books.
 *
 * <p><b>A dated event, not a boolean.</b> A {@code destroyed} flag beside a {@code destroyedYear}
 * would be two slots any writer can set one at a time, and the same argument {@link Creation} makes
 * applies at the other end of a life: what happened arrives whole or not at all.
 *
 * <p><b>A separate type from {@link Creation}, though the components match.</b> They sit in two slots
 * on one record, and a shared type is one {@code record.creation()} typo away from an object whose
 * making is its unmaking. The compiler is what should be catching that, not a reviewer.
 *
 * <h2>The founding names who, and play does not</h2>
 *
 * <p>Artifacts §7.4: <b>history is authored, the present is witnessed.</b> The founding is a narrator
 * with full information and records who destroyed a thing and where; play is a world seen from inside
 * it and records only that it happened and when. That lives in the factories rather than in a
 * caller's discipline — {@link #inPlay} takes no figure and no site, so a live path cannot attribute
 * one however the code around it grows, and {@link #byFigure} takes both, so the founding cannot
 * forget to.
 *
 * <p>The third form ({@link #atSite}) is a place and a year with nobody named — <em>nobody in
 * particular, here, then</em> — which is what a founding pass produces when its vocabulary is "this
 * place was sacked" and there is no person in it. Without it a sacking would have to either invent an
 * actor or file an event with nothing in it, and <b>a plausible false event is worse than a missing
 * one</b>.
 *
 * <p><b>The live event records no place, because the record already does.</b> Where a thing was when
 * it went is {@link ArtifactRecord#where}, and destroying it is the last thing that ever happens to
 * that slot — nothing moves an object that no longer exists ({@link ArtifactLedger#displace} refuses
 * it). A site copied in here beside it would be a second answer to a question the record answers.
 *
 * <p><b>There is no field for the civilization the act was for</b>, which §7.4 names beside the hand.
 * Nothing in the tree attaches a civilization to a site or to a figure, so the field would have no
 * writer as well as no reader, and the pass that will fill it is the same one — sacking — that is
 * blocked on the civilization layer existing at all. It lands with its producer.
 *
 * <h2>It survives its figure</h2>
 *
 * <p>Artifacts §3.3's default, the same as {@link Creation}'s: <b>survive</b>. The hand is a bare id
 * (§S2.1), allowed to resolve to nothing, and a reader that cannot look them up drops the clause.
 */
public record Destruction(Optional<FigureId> by, Optional<SiteId> at, int year) {
	public static final Codec<Destruction> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			SimIdCodecs.FIGURE.optionalFieldOf("by").forGetter(Destruction::by),
			SimIdCodecs.SITE.optionalFieldOf("at").forGetter(Destruction::at),
			Codec.INT.fieldOf("year").forGetter(Destruction::year))
			.apply(instance, Destruction::new));

	public Destruction {
		Objects.requireNonNull(by, "by");
		Objects.requireNonNull(at, "at");
	}

	/** A founding act with a hand and a place: everything §7.4 says history knows about itself. */
	public static Destruction byFigure(FigureId by, SiteId at, int year) {
		return new Destruction(Optional.of(Objects.requireNonNull(by, "by")),
				Optional.of(Objects.requireNonNull(at, "at")), year);
	}

	/** A founding act at a place, with nobody named — a sack, a fire, a place that fell. */
	public static Destruction atSite(SiteId at, int year) {
		return new Destruction(Optional.empty(), Optional.of(Objects.requireNonNull(at, "at")), year);
	}

	/**
	 * A thing that went during play: that it happened, and when (§7.4). The world was not narrating,
	 * so nothing here says who — and the type is what makes that true rather than a rule.
	 */
	public static Destruction inPlay(int year) {
		return new Destruction(Optional.empty(), Optional.empty(), year);
	}

	/** Whether the world's account of this has a hand in it. */
	public boolean isAttributed() {
		return by.isPresent();
	}

	@Override
	public String toString() {
		return "Destruction[year " + year + by.map(hand -> ", by " + hand.display()).orElse("")
				+ at.map(place -> ", at " + place.display()).orElse("") + "]";
	}
}
