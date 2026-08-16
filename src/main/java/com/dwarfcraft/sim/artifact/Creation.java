package com.dwarfcraft.sim.artifact;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.dwarfcraft.sim.id.SiteId;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Objects;
import java.util.Optional;

/**
 * The act that named an object: whose hand, which place, which year (Artifacts §3.1).
 *
 * <p><b>A dated event, not three fields.</b> §3.1 asks the record for "who made it, where, and when"
 * as an event, and the difference is not decoration: a maker, a site and a year sitting loose on the
 * record are three slots any later writer can set one at a time, and the first one to set two of
 * them describes a creation that did not happen. Here they arrive together or not at all.
 *
 * <p><b>Which object is not a field.</b> This hangs off {@link ArtifactRecord}, so the object is the
 * record that carries it. {@link Displacement} names an artifact because it is a row in a log that
 * holds every object's moves at once; a creation event happens once to one thing and is kept on it,
 * which is also what makes "exactly one per record" a property of the type rather than of a fold
 * over a log.
 *
 * <h2>The founding names who, and play does not</h2>
 *
 * <p>Artifacts §7.4: the founding is a narrator with full information and play is a world seen from
 * inside it. So {@link #by} and {@link #at} are filled by every generation mint and empty on the
 * live one, and the asymmetry lives in the factories below rather than in a caller's discipline —
 * {@link #inPlay} takes no figure and no site, so the live door cannot name one, and
 * {@link #byFigure} takes both, so the founding cannot forget to.
 *
 * <p><b>Empty here is never a stand-in for the founding's answer.</b> An anonymous founding act
 * ({@link #atSite}) is a place and a year with nobody named — which is what an annual pass produces
 * when it has a site and no person, the same shape and for the same reason as
 * {@link com.dwarfcraft.sim.work.CopyEvent}. What it is not is a maker the founding knew and did not
 * write down.
 *
 * <p><b>The live event records no place, because the record already does.</b> §7.4's "where" for a
 * thing named during play is {@link ArtifactRecord#where}, written by the same mint in the same
 * operation. A site copied in here beside it would be a second answer to where the object is, and a
 * frozen one — the slot moves and this never does.
 *
 * <h2>It survives its figure</h2>
 *
 * <p>Artifacts §3.3: each record type declares its relationship to culling, and this one is the
 * default — <b>survive</b>. The maker is a bare id like every other reference in this package
 * (§S2.1), resolved on demand and allowed to resolve to nothing: an object outlives the hand that
 * made it, and a creation event dropped when its figure was culled would delete the provenance
 * tombstones exist to keep. Readers tolerate the failed lookup and drop the clause. There is no
 * repair pass and nothing to opt out of.
 */
public record Creation(Optional<FigureId> by, Optional<SiteId> at, int year) {
	public static final Codec<Creation> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			SimIdCodecs.FIGURE.optionalFieldOf("by").forGetter(Creation::by),
			SimIdCodecs.SITE.optionalFieldOf("at").forGetter(Creation::at),
			Codec.INT.fieldOf("year").forGetter(Creation::year))
			.apply(instance, Creation::new));

	public Creation {
		Objects.requireNonNull(by, "by");
		Objects.requireNonNull(at, "at");
	}

	/** A founding act with a hand and a place: everything §7.4 says history knows about itself. */
	public static Creation byFigure(FigureId by, SiteId at, int year) {
		return new Creation(Optional.of(Objects.requireNonNull(by, "by")),
				Optional.of(Objects.requireNonNull(at, "at")), year);
	}

	/**
	 * A founding act at a place, with nobody named — what a pass produces when its vocabulary is
	 * "this place did one" and there is no person in it.
	 */
	public static Creation atSite(SiteId at, int year) {
		return new Creation(Optional.empty(), Optional.of(Objects.requireNonNull(at, "at")), year);
	}

	/**
	 * A thing named during play: that it happened, and when (§7.4). The world was not narrating, so
	 * nothing here says who — and the type is what makes that true rather than a rule.
	 */
	public static Creation inPlay(int year) {
		return new Creation(Optional.empty(), Optional.empty(), year);
	}

	/** Whether the world's account of this naming has a hand in it. */
	public boolean isAttributed() {
		return by.isPresent();
	}

	@Override
	public String toString() {
		return "Creation[year " + year + by.map(hand -> ", by " + hand.display()).orElse("")
				+ at.map(place -> ", at " + place.display()).orElse("") + "]";
	}
}
