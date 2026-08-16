package com.dwarfcraft.sim.race;

import com.dwarfcraft.sim.gene.Traits;
import com.dwarfcraft.sim.orientation.OrientationOdds;
import com.dwarfcraft.sim.sex.SexOdds;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;

import java.util.Objects;
import java.util.Optional;

/**
 * A people: what a site's headcount is made of (§S3.1), what tongue the names of its members are
 * composed in (§S10.1), and how long its members live.
 *
 * <p><b>A registry entry rather than an enum, for the reason {@link
 * com.dwarfcraft.sim.work.ContentForm} is one.</b> Race is already an {@link Identifier} everywhere
 * it is stored — in a population pool, in a figure record, in the digest personality and ethics are
 * derived from — and nothing in Java branches on which race a thing is. An enum would be a Java-side
 * list of peoples a pack could not extend, standing behind ids that were never going to be closed.
 *
 * <p>The id is the resource path the entry was loaded from ({@code
 * data/<ns>/dwarfcraft/race/dwarf.json} is {@code <ns>:dwarf}) and is not a field, so a generated
 * race pack is indistinguishable from this one downstream (§S11.1).
 *
 * <p>{@link #language} is a name, not a table: the language may be one no pack ships, in which case
 * names in it render through the English fallback (§S10.4). That is why nothing here checks it — a
 * missing tongue is a legal, degrading state, and refusing to load over one would take out
 * population generation for the whole world.
 *
 * <h2>The age range is the range a death year is drawn from</h2>
 *
 * <p>Dwarf Fortress writes {@code MAXAGE:150:170} and takes a figure's death year out of that
 * interval. §A7.1 refused the draw and §A7.2 amended it back in: the interval is the range {@link
 * com.dwarfcraft.sim.stage.NaturalDeath} draws uniformly across, so {@link #minAge} is the earliest
 * age at which age alone kills anybody of this people and {@link #maxAge} the latest. Nothing is
 * rolled and nothing is stored — the year is a pure function of the figure's identity, which
 * already carries the world seed, and is asked afresh every time it is needed.
 *
 * <p>What that year is <em>not</em> is a ceiling. It answers "when would age alone kill this
 * figure", and any other cause landing first wins immediately and unconditionally, with nothing
 * written back and nothing to reconcile (§A7.2). The band is read by the natural-death check in the
 * universal pass and by nothing else, which is a structural guard rather than a convention.
 *
 * <p>{@link #adultAge} is the other half of the same question and is read for a different reason:
 * the marriage gate rejects a pair if either is a child. DF answers "is this a child" by profession,
 * and figures here have no profession that says so, so the translation is an age threshold. It is
 * checked against {@link #maxAge} rather than left free — a people whose adulthood arrives at or
 * after certain death is a people that can never marry, and the symptom is a civilisation that
 * quietly stops reproducing several systems away from the file that caused it.
 *
 * <h2>A wild race is not a people (§A6.5)</h2>
 *
 * <p>{@link #wild} splits this table in two. A people is what a settlement's headcount is made of;
 * a wild race is what a beast's body is made of, and the two are drawn from different places by
 * different code — {@link com.dwarfcraft.sim.region.RegionSites} founds sites out of peoples only,
 * and the quota top-up draws a beast out of the wilds only. A flag rather than a second registry
 * because every consumer downstream resolves a race <em>id</em>: the natural-death band, the name
 * composer, the personality digest. A parallel table would have to be threaded through all of them
 * to say one bit.
 *
 * <p>The age fields are declared by a wild race and read by nothing: a beast is routed out of the
 * natural-death branch entirely (§A7.2) and can never marry, having no settlement to marry into.
 * They are required anyway so that a race file has one shape, and so that a wild entry later
 * promoted to a people arrives with the numbers already stated.
 *
 * <h2>Orientation is a distribution here and a fact nowhere (§C1)</h2>
 *
 * <p>{@link #orientation} is the only table a figure's orientation is ever drawn against, and a
 * figure's own orientation is derived from their identity against it and never stored — which is
 * why this field is a distribution and not a default value. A race that says nothing gets
 * {@link OrientationOdds#DEFAULT}, so every people has one and no caller has an absent case.
 *
 * <p>A wild race declares it and nothing reads it, for the same reason the age fields are required:
 * one file shape, and no promotion to a people that arrives half-stated. Beasts breed down a
 * different path entirely, which tests a spouse link and a sex and never an orientation.
 *
 * <h2>Sex is a distribution here too (§C1b)</h2>
 *
 * <p>{@link #sex} is the only table a figure's sex is ever drawn against, and a figure's own sex is
 * derived from their identity against it and never stored — the same shape as {@link #orientation},
 * and the reason this field is a distribution rather than a value. A race that says nothing gets
 * {@link SexOdds#DEFAULT}, the even split, so every people has one and no caller has an absent
 * case.
 *
 * <p>Unlike orientation this one is read by wild races as well: a beast's reproduction path tests
 * a spouse link and a sex, so a wild entry skewing its distribution is a skew that takes effect.
 *
 * <h2>Traits are declared here and shipped empty (§D1)</h2>
 *
 * <p>{@link #traits} is the gene pool for this people: each row is a trait's range and its mixing
 * model, and that declaration <em>is</em> the distribution a parentless figure is drawn against
 * (§6). It hangs off the race for the same reason the two distributions above do — it is a
 * statement about a people, and adding one costs a pack a row in a file rather than a change to
 * Java.
 *
 * <p>Every shipped race declares none, and that is the design rather than an omission: shape traits
 * need model variants that do not exist and colour traits need greyscale overlay art that does not
 * exist either (§6.1). An empty table is a table with no rows, not a field nothing reads.
 *
 * <p>A wild race may declare traits and they mix like anybody's — a beast's reproduction path is a
 * different path but a child of two beasts is still a child of two parents.
 *
 * <h2>Founding a civilization is a block a people either declares or does not (§S3.1)</h2>
 *
 * <p>{@link #civilization} is the half of the template a civ dereferences: ethics, value
 * declarations, default site type, position roster, the evil flag. It is optional because the table
 * holds beasts as well as peoples, and a dragon has no offices — absence here means "no
 * civilization of this race is ever founded" rather than a default nobody chose, which is the one
 * reading the age fields could not be given without inventing numbers for a hydra.
 *
 * <p>{@link #language} is the translation token that block would otherwise have carried. It is
 * declared once, out here, where the name composer already reads it by name at every generation;
 * the civ mint asks the same field. Two fields for one tongue is the shape that lets a civ's name
 * and its members' names come out of different languages.
 *
 * @param minAge the earliest age at which age alone kills anybody of this people
 * @param maxAge the latest age anybody of this people reaches
 * @param adultAge the age at which a figure stops being a child
 * @param wild whether this is a beast's race rather than a people a settlement can hold
 * @param orientation how this people's interest is distributed, drawn against by
 *        {@link com.dwarfcraft.sim.orientation.Orientations}
 * @param sex how this people's sexes are distributed, drawn against by
 *        {@link com.dwarfcraft.sim.sex.Sexes}
 * @param traits the heritable appearance this people carries, empty in everything shipped
 * @param civilization what a civilization of this people dereferences, absent for a people that
 *        founds none and for every beast
 */
public record Race(Identifier id, Identifier language, int minAge, int maxAge, int adultAge,
		boolean wild, OrientationOdds orientation, SexOdds sex, Traits traits,
		Optional<CivTemplate> civilization) {
	public Race {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(language, "language");
		Objects.requireNonNull(orientation, "orientation");
		Objects.requireNonNull(sex, "sex");
		Objects.requireNonNull(traits, "traits");
		Objects.requireNonNull(civilization, "civilization");

		if (wild && civilization.isPresent()) {
			throw new IllegalArgumentException(id + " is a wild race that declares a civilization "
					+ "template; a beast is what a monster is made of and founds nothing (§A6.5), so "
					+ "the block would be offices and ethics nothing can ever read");
		}

		if (minAge < 0) {
			throw new IllegalArgumentException(id + " declares a negative min_age " + minAge);
		}

		if (maxAge <= minAge) {
			throw new IllegalArgumentException(id + " declares max_age " + maxAge + " at or below "
					+ "min_age " + minAge + "; the two are the ends of the range a death year is "
					+ "drawn across, and a band with no width between them gives every member of "
					+ "the people the same age at death (§A7.2)");
		}

		if (adultAge < 0) {
			throw new IllegalArgumentException(id + " declares a negative adult_age " + adultAge);
		}

		if (adultAge >= maxAge) {
			throw new IllegalArgumentException(id + " declares adult_age " + adultAge + " at or "
					+ "above max_age " + maxAge + "; nobody of this people would reach adulthood "
					+ "alive, so none of them could ever marry and the line would end without "
					+ "anything having reported a failure");
		}
	}

	/** A people: the ordinary case, and what every race file that says nothing about it declares. */
	public Race(Identifier id, Identifier language, int minAge, int maxAge, int adultAge) {
		this(id, language, minAge, maxAge, adultAge, false);
	}

	/**
	 * A people or a beast whose orientation and sexes are the documented defaults (§C1, §C1b).
	 */
	public Race(Identifier id, Identifier language, int minAge, int maxAge, int adultAge,
			boolean wild) {
		this(id, language, minAge, maxAge, adultAge, wild, OrientationOdds.DEFAULT, SexOdds.DEFAULT,
				Traits.EMPTY);
	}

	/** A race on the documented distributions that declares no traits: every shipped one (§D1). */
	public Race(Identifier id, Identifier language, int minAge, int maxAge, int adultAge,
			boolean wild, OrientationOdds orientation, SexOdds sex) {
		this(id, language, minAge, maxAge, adultAge, wild, orientation, sex, Traits.EMPTY);
	}

	/** A race that founds no civilizations: every beast, and any people declaring no block. */
	public Race(Identifier id, Identifier language, int minAge, int maxAge, int adultAge,
			boolean wild, OrientationOdds orientation, SexOdds sex, Traits traits) {
		this(id, language, minAge, maxAge, adultAge, wild, orientation, sex, traits,
				Optional.empty());
	}

	/**
	 * The codec for the file declaring {@code id}. The id is the filename, never the body.
	 *
	 * <p>{@code wild} defaults to false rather than being required, because a pack that does not
	 * mention it is describing a people — the reading a file written before wild races existed
	 * already had, and the one a pack author who has never heard of them intends.
	 */
	public static Codec<Race> codec(Identifier id) {
		return RecordCodecBuilder.create(instance -> instance.group(
				Identifier.CODEC.fieldOf("language").forGetter(Race::language),
				Codec.INT.fieldOf("min_age").forGetter(Race::minAge),
				Codec.INT.fieldOf("max_age").forGetter(Race::maxAge),
				Codec.INT.fieldOf("adult_age").forGetter(Race::adultAge),
				Codec.BOOL.optionalFieldOf("wild", false).forGetter(Race::wild),
				OrientationOdds.CODEC.optionalFieldOf("orientation", OrientationOdds.DEFAULT)
						.forGetter(Race::orientation),
				SexOdds.CODEC.optionalFieldOf("sex", SexOdds.DEFAULT).forGetter(Race::sex),
				Traits.CODEC.optionalFieldOf("traits", Traits.EMPTY).forGetter(Race::traits),
				CivTemplate.CODEC.optionalFieldOf("civilization").forGetter(Race::civilization))
				.apply(instance,
						(language, minAge, maxAge, adultAge, wild, orientation, sex, traits, civ) ->
								new Race(id, language, minAge, maxAge, adultAge, wild, orientation,
										sex, traits, civ)));
	}

	/**
	 * Whether someone of this people aged {@code age} is an adult.
	 *
	 * <p>Inclusive at the threshold, and here rather than at the call sites so that the marriage
	 * gate and anything else asking the same question cannot disagree about the boundary year.
	 */
	public boolean isAdult(int age) {
		return age >= adultAge;
	}

	/** For tooltips, figure sheets and command output (legibility). */
	public String translationKey() {
		return "dwarfcraft.race." + id.getNamespace() + "." + id.getPath();
	}

	@Override
	public String toString() {
		return id + " (" + (wild ? "wild, " : "") + language + ", adult at " + adultAge + ", "
				+ minAge + "-" + maxAge + ", sex " + sex
				+ (traits.isEmpty() ? "" : ", " + traits.size() + " traits")
				+ civilization.map(civ -> ", " + civ).orElse("") + ")";
	}
}
