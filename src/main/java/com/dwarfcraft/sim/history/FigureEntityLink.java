package com.dwarfcraft.sim.history;

import com.dwarfcraft.sim.id.EntityId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Objects;

/**
 * What one figure is to one entity, and how strongly (§59.7).
 *
 * <p>The other half of a pair: {@link com.dwarfcraft.sim.site.EntitySiteLink} ties an entity to a
 * place, this ties a person to an entity. A founder of a settlement carries three of these — its
 * civilization, the government of the site it stands on, and one of its people's gods — which is
 * what the founder cohort's per-figure block amounts to once the DF struct's dead fields are
 * dropped.
 *
 * <h2>This is the roster</h2>
 *
 * <p><b>{@link WorldHistory#rosterOf} reads it, and that is the point of the record existing.</b>
 * Before it, a civilization's roster was whoever had ruled it or held one of its offices — which is
 * the right answer for a world in which the only named figure of a civilization <em>was</em> its
 * ruler, and the wrong one the moment nine more people are minted alongside him. Nine founders with
 * no office and no reign would have been invisible to the roster, to {@link Dissolution}, and to
 * the universal ageing pass that walks {@link WorldHistory#everyRosterFigure}: a civilization whose
 * ruler died would have dissolved with nine living citizens standing in it.
 *
 * <h2>Not the incumbency said twice</h2>
 *
 * <p>{@link Incumbency} is DF's position link and answers <em>which office does this figure hold</em>;
 * this answers <em>what is this figure to this entity</em>. They coincide for nobody: the founding
 * ruler carries both, because holding an office and belonging to the polity are two facts, and the
 * nine who carry only this one are the reason they cannot be folded together. An incumbency also
 * carries a {@link Span} and this does not — a membership at year 1 has no end anybody has written,
 * and a field every founding leaves open is a field nothing reads (§59.9's rule about link start
 * years, applied to the same absence one record over).
 *
 * @param strength how strongly the figure is bound, 0 to {@link #MAXIMUM}. A membership minted at
 *        founding is {@link #MAXIMUM}; a worship link is {@code uniform(0..99) + 1}, drawn <b>per
 *        figure rather than per civilization</b>, which is what makes faith inside one settlement
 *        heterogeneous from year 0 (§59.7)
 */
public record FigureEntityLink(FigureId figure, EntityId entity, EntityLinkKind kind, int strength) {
	/** The top of DF's range, and what a founding membership is written at. */
	public static final int MAXIMUM = 100;

	/**
	 * The top of a worship link, and the bottom is one (§59.7).
	 *
	 * <p>DF draws {@code uniform(0..99) + 1}, so a believer is never indifferent to their god and
	 * never quite at the maximum a membership is written at. <b>Drawn per figure rather than per
	 * civilization</b>, which is the whole of why a settlement's faith is heterogeneous from year 0
	 * rather than one number the founding decided once.
	 *
	 * <p>Here rather than on either of its two callers — the founder cohort and the vacancy pass —
	 * because the second one arrives centuries later and a stranger promoted in year 200 must be
	 * indistinguishable from a founder in what they believe and how strongly.
	 */
	public static final int WORSHIP_STRENGTHS = 100;

	public static final Codec<FigureEntityLink> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			SimIdCodecs.FIGURE.fieldOf("figure").forGetter(FigureEntityLink::figure),
			SimIdCodecs.ENTITY.fieldOf("entity").forGetter(FigureEntityLink::entity),
			EntityLinkKind.CODEC.fieldOf("kind").forGetter(FigureEntityLink::kind),
			Codec.intRange(1, MAXIMUM).fieldOf("strength").forGetter(FigureEntityLink::strength))
			.apply(instance, FigureEntityLink::new));

	public FigureEntityLink {
		Objects.requireNonNull(figure, "figure");
		Objects.requireNonNull(entity, "entity");
		Objects.requireNonNull(kind, "kind");

		if (strength < 1 || strength > MAXIMUM) {
			throw new IllegalArgumentException("a " + kind + " link at strength " + strength
					+ "; a link runs 1 to " + MAXIMUM);
		}
	}

	/** {@code figure} belongs to {@code entity}, at the strength a founding writes (§59.7). */
	public static FigureEntityLink member(FigureId figure, EntityId entity) {
		return new FigureEntityLink(figure, entity, EntityLinkKind.MEMBER, MAXIMUM);
	}

	/** {@code figure} worships {@code god}, at the strength its own draw gave it. */
	public static FigureEntityLink worship(FigureId figure, EntityId god, int strength) {
		return new FigureEntityLink(figure, god, EntityLinkKind.DEITY, strength);
	}

	/** What identifies the tie rather than its strength: one figure, one entity, one kind. */
	public boolean isTie(FigureId ofFigure, EntityId toEntity, EntityLinkKind ofKind) {
		return figure.equals(ofFigure) && entity.equals(toEntity) && kind == ofKind;
	}

	@Override
	public String toString() {
		return "FigureEntityLink[" + figure.display() + " " + kind.getSerializedName() + " "
				+ entity.display() + " @" + strength + "]";
	}
}
