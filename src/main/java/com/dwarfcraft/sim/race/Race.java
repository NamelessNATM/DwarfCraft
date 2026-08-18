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
 * <h2>The lifespan is the range a death year is drawn from, and it is optional (§A7.3)</h2>
 *
 * <p>Dwarf Fortress writes {@code MAXAGE:150:170} and takes a figure's death year out of that
 * interval. §A7.1 refused the draw and §A7.2 amended it back in: the interval is the range {@link
 * com.dwarfcraft.sim.stage.NaturalDeath} draws uniformly across, so {@link Lifespan#min} is the
 * earliest age at which age alone kills anybody of this people and {@link Lifespan#max} the latest.
 * Nothing is rolled and nothing is stored — the year is a pure function of the figure's identity,
 * which already carries the world seed, and is asked afresh every time it is needed.
 *
 * <p><b>A people that declares no lifespan does not die of age at all (§A7.3).</b> DF writes no
 * {@code MAXAGE} for goblins and that absence is a statement: they die of violence or not at all.
 * The absent band is the mechanism, the same shape {@link
 * com.dwarfcraft.sim.value.ValueDeclaration}'s optional range is — one field where absent means
 * something, never a sentinel band nobody reaches and never an {@code immortal} boolean beside a
 * band, because two fields can disagree and the pair where the flag is set and the band is present
 * has no meaning anybody chose. Absent means the natural-death draw is <em>not made</em>: the
 * universal pass skips the figure before deriving anything, exactly as it skips a beast.
 *
 * <p>What the drawn year is <em>not</em> is a ceiling. It answers "when would age alone kill this
 * figure", and any other cause landing first wins immediately and unconditionally, with nothing
 * written back and nothing to reconcile (§A7.2). The band is read by the natural-death check in the
 * universal pass and by nothing else, which is a structural guard rather than a convention.
 *
 * <h2>Two ages, and only one of them is a threshold anything crosses (T4.1b)</h2>
 *
 * <p>A people declares <b>{@link #adultAge}, its social adulthood</b>, and <b>{@link #maturityAge},
 * its biological maturity</b>. They are different facts and the second is always the later one; the
 * human parallel is eighteen and twenty-five.
 *
 * <p><b>Social adulthood is the legal threshold, and every right an adult has opens there.</b>
 * Offices, marriage, children, counting as an adult figure at all — the marriage gate rejects a pair
 * if either is a child, and this is the age that answers it. DF answers "is this a child" by
 * profession, and figures here have no profession that says so, so the translation is an age
 * threshold. It is checked against a declared band rather than left free — a people whose adulthood
 * arrives at or after certain death is a people that can never marry, and the symptom is a
 * civilisation that quietly stops reproducing several systems away from the file that caused it. A
 * people with no band has nothing to check it against and needs none: every age is reachable.
 *
 * <p><b>Biological maturity is when the brain finishes developing, and nothing reads it.</b> It is
 * declared data with a named trigger, in the pattern of {@link CivTemplate#evil}: its plausible
 * consumers are personality settledness and value drift, both unbuilt, and until one of them exists
 * this field must not be given a reader. A consumer added to justify the field would be a system
 * invented backwards from a number, which is how a simulation acquires mechanics nobody designed.
 *
 * <p><b>The pair is ordered, and the order is checked.</b> A file declaring maturity below adulthood
 * is refused rather than loaded, because the one mistake this shape invites is writing the two the
 * wrong way round — {@code 36} and {@code 50} swapped is a legal-looking file and an unreadable
 * people. Equal is allowed and means the two are not distinguished, which is what every wild race
 * shipped here declares.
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
 * Both age fields are required anyway so that a race file has one shape, and so that a wild entry
 * later promoted to a people arrives with the numbers already stated; the shipped beasts declare
 * their maturity equal to their adulthood, because no biology is modelled for a beast to finish. The lifespan is optional for a
 * beast for the reason it is optional for anybody — a race that declares none is one age never
 * kills — and the beasts shipped here declare theirs, which the skip then makes unreadable twice
 * over.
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
 * <h2>Founding a civilization is a statement the template makes, not this record (T2.4b)</h2>
 *
 * <p>This record carried an optional {@link CivTemplate} until T2.4b, and the relation was wrong in
 * both directions: a template is founded by a list of peoples, and one people can appear under more
 * than one template. {@link CivTemplate#races} holds it from the correct end, and a race says
 * nothing at all about whether it founds anything — the answer is "whichever templates name it",
 * which is a question for {@link com.dwarfcraft.sim.history.PlacementPool} and for nobody else.
 *
 * <p>{@link #language} stayed here through that move and is the reason it could: the tongue a civ's
 * name is composed in is the tongue of the people that founded it, resolved by name at every
 * generation. A copy on the template would be a second record of one fact that could disagree with
 * this one — and now that one template can be founded by several peoples, it would have to.
 *
 * @param lifespan the band a death by age is drawn across, absent for a people age never kills
 * @param adultAge social adulthood: the age at which a figure stops being a child, and the age
 *        every right an adult has opens at
 * @param maturityAge biological maturity: data with no consumer, which personality settledness and
 *        value drift will read (T4.1b). Deliberately unread — do not add a consumer to justify the
 *        field.
 * @param wild whether this is a beast's race rather than a people a settlement can hold
 * @param orientation how this people's interest is distributed, drawn against by
 *        {@link com.dwarfcraft.sim.orientation.Orientations}
 * @param sex how this people's sexes are distributed, drawn against by
 *        {@link com.dwarfcraft.sim.sex.Sexes}
 * @param traits the heritable appearance this people carries, empty in everything shipped
 */
public record Race(Identifier id, Identifier language, Optional<Lifespan> lifespan, int adultAge,
		int maturityAge, boolean wild, OrientationOdds orientation, SexOdds sex, Traits traits) {
	public Race {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(language, "language");
		Objects.requireNonNull(lifespan, "lifespan");
		Objects.requireNonNull(orientation, "orientation");
		Objects.requireNonNull(sex, "sex");
		Objects.requireNonNull(traits, "traits");

		if (adultAge < 0) {
			throw new IllegalArgumentException(id + " declares a negative adult_age " + adultAge);
		}

		if (lifespan.isPresent() && adultAge >= lifespan.get().max()) {
			throw new IllegalArgumentException(id + " declares adult_age " + adultAge + " at or "
					+ "above the top of its lifespan " + lifespan.get() + "; nobody of this people "
					+ "would reach adulthood alive, so none of them could ever marry and the line "
					+ "would end without anything having reported a failure");
		}

		if (maturityAge < adultAge) {
			// The one mistake the pair invites: 36 and 50 written the wrong way round is a
			// legal-looking file. Refused rather than loaded, because nothing reads maturity yet and
			// a swapped pair would therefore sit in the pack undetected until the day something does.
			throw new IllegalArgumentException(id + " declares maturity_age " + maturityAge
					+ " below its adult_age " + adultAge + "; biological maturity is the later of the "
					+ "two ages (T4.1b), so this is the pair written the wrong way round");
		}

		if (lifespan.isPresent() && maturityAge >= lifespan.get().max()) {
			throw new IllegalArgumentException(id + " declares maturity_age " + maturityAge + " at or "
					+ "above the top of its lifespan " + lifespan.get() + "; nobody of this people "
					+ "would finish growing up alive");
		}
	}

	/**
	 * <b>Every convenience constructor below collapses the two ages</b>, declaring a people whose
	 * biological maturity is not distinguished from its social adulthood (T4.1b). That is a legal
	 * people and it is what the shipped beasts are; it is spelled as a constructor rather than as a
	 * codec default so that a <em>file</em> can never acquire the collapse by omission. A pack states
	 * both numbers or fails the reload.
	 */

	/** A people: the ordinary case, and what every race file that says nothing about it declares. */
	public Race(Identifier id, Identifier language, int minAge, int maxAge, int adultAge) {
		this(id, language, minAge, maxAge, adultAge, false);
	}

	/**
	 * A people age never kills (§A7.3): no band, so the natural-death draw is never made for them.
	 */
	public Race(Identifier id, Identifier language, int adultAge) {
		this(id, language, Optional.empty(), adultAge, adultAge, false, OrientationOdds.DEFAULT,
				SexOdds.DEFAULT, Traits.EMPTY);
	}

	/**
	 * The shape the canonical constructor had before biological maturity arrived, kept because the
	 * ages a fixture cares about are the ones the pass reads. Collapses the two, per the note above.
	 */
	public Race(Identifier id, Identifier language, Optional<Lifespan> lifespan, int adultAge,
			boolean wild, OrientationOdds orientation, SexOdds sex, Traits traits) {
		this(id, language, lifespan, adultAge, adultAge, wild, orientation, sex, traits);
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

	/** A race whose lifespan is a flat band rather than the absent one (§A7.3). */
	public Race(Identifier id, Identifier language, int minAge, int maxAge, int adultAge,
			boolean wild, OrientationOdds orientation, SexOdds sex, Traits traits) {
		this(id, language, Optional.of(new Lifespan(minAge, maxAge)), adultAge, adultAge, wild,
				orientation, sex, traits);
	}

	/**
	 * The codec for the file declaring {@code id}. The id is the filename, never the body.
	 *
	 * <p>{@code wild} defaults to false rather than being required, because a pack that does not
	 * mention it is describing a people — the reading a file written before wild races existed
	 * already had, and the one a pack author who has never heard of them intends.
	 *
	 * <p>{@code maturity_age} is required for the reason {@code adult_age} is: a file has one shape,
	 * and a defaulted second age would be a number nobody chose sitting where a fact about a people
	 * belongs. Nothing reads it yet (T4.1b).
	 *
	 * <p>{@code lifespan} is the one optional field whose absence is not a default: it means age
	 * never kills this people (§A7.3). The flat {@code min_age} / {@code max_age} pair it replaces
	 * is refused by name in {@link RaceLoader}'s field whitelist rather than ignored, because a file
	 * still writing the old pair would otherwise load as an immortal people in silence — which is
	 * exactly the state this field was added to make sayable on purpose.
	 */
	public static Codec<Race> codec(Identifier id) {
		return RecordCodecBuilder.create(instance -> instance.group(
				Identifier.CODEC.fieldOf("language").forGetter(Race::language),
				Lifespan.CODEC.optionalFieldOf("lifespan").forGetter(Race::lifespan),
				Codec.INT.fieldOf("adult_age").forGetter(Race::adultAge),
				Codec.INT.fieldOf("maturity_age").forGetter(Race::maturityAge),
				Codec.BOOL.optionalFieldOf("wild", false).forGetter(Race::wild),
				OrientationOdds.CODEC.optionalFieldOf("orientation", OrientationOdds.DEFAULT)
						.forGetter(Race::orientation),
				SexOdds.CODEC.optionalFieldOf("sex", SexOdds.DEFAULT).forGetter(Race::sex),
				Traits.CODEC.optionalFieldOf("traits", Traits.EMPTY).forGetter(Race::traits))
				.apply(instance,
						(language, lifespan, adultAge, maturityAge, wild, orientation, sex, traits) ->
								new Race(id, language, lifespan, adultAge, maturityAge, wild,
										orientation, sex, traits)));
	}

	/**
	 * Whether this people can produce a next generation of itself, which is the first half of the
	 * placement pool's eligibility test (§S3.2.2).
	 *
	 * <p>Derived rather than declared, from the field that already says it: {@link SexOdds} is
	 * weights, "a zero on one side removes it outright", and a people with no males is a people
	 * whose line ends. A {@code breeds} flag beside the distribution would be two records of one
	 * fact, and the pair where the flag is set and one weight is zero has no meaning anybody chose.
	 *
	 * <p>Read by the placement pool and by nothing else. The birth path does not consult it — it
	 * tests a spouse link and a sex per figure, and a people whose weights make one sex unreachable
	 * simply never produces a pair, which is the same statement arrived at one figure at a time.
	 */
	public boolean breeds() {
		return sex.male() > 0 && sex.female() > 0;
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
		return id + " (" + (wild ? "wild, " : "") + language + ", adult at " + adultAge
				+ (maturityAge == adultAge ? "" : ", mature at " + maturityAge) + ", "
				+ lifespan.map(Lifespan::toString).orElse("no lifespan") + ", sex " + sex
				+ (traits.isEmpty() ? "" : ", " + traits.size() + " traits") + ")";
	}

	/**
	 * The band a death by age is drawn across, inclusive at both ends — DF's {@code MAXAGE:150:170}
	 * means 150 and 170 are both reachable.
	 *
	 * <p>A record rather than two fields on {@link Race} because the two ends only mean anything
	 * together: the absent case is "age does not kill this people", and a shape where {@code max}
	 * could go missing while {@code min} stayed would make that a pair of fields that can disagree
	 * (§A7.3). This is {@link com.dwarfcraft.sim.value.ValueDeclaration.Range}'s shape and it is the
	 * same argument.
	 *
	 * @param min the earliest age at which age alone kills anybody of this people
	 * @param max the latest age anybody of this people reaches
	 */
	public record Lifespan(int min, int max) {
		public static final Codec<Lifespan> CODEC =
				RecordCodecBuilder.create(instance -> instance.group(
						Codec.INT.fieldOf("min").forGetter(Lifespan::min),
						Codec.INT.fieldOf("max").forGetter(Lifespan::max))
						.apply(instance, Lifespan::new));

		public Lifespan {
			if (min < 0) {
				throw new IllegalArgumentException("a lifespan starts at " + min + ", which is "
						+ "before birth");
			}

			if (max <= min) {
				throw new IllegalArgumentException("lifespan " + min + ".." + max + " ends at or "
						+ "below where it starts; the two are the ends of the range a death year is "
						+ "drawn across, and a band with no width between them gives every member "
						+ "of the people the same age at death (§A7.2). A people age does not kill "
						+ "declares no lifespan at all rather than a wide or a backwards one (§A7.3)");
			}
		}

		/** How many ages are in the band. At least two: a band with no width is refused above. */
		public int width() {
			return max - min + 1;
		}

		@Override
		public String toString() {
			return min + "-" + max;
		}
	}
}
