package com.dwarfcraft.sim.history;

import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.race.CivTemplate;
import com.dwarfcraft.sim.race.Race;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.value.CivValues;
import com.dwarfcraft.sim.value.ValueProfile;
import com.dwarfcraft.sim.value.ValueTier;
import com.dwarfcraft.sim.value.Values;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;

import java.util.Objects;
import java.util.Optional;

/**
 * A civilization: who founded it, the people whose template it dereferences, and the years it stood
 * (§A8.1, §S3.1).
 *
 * <p>Founding and fall are two dates on one record rather than a "fallen" flag, so "did this
 * civilization exist in year 40" is a comparison against the same record that answers "does it
 * exist now". A flag would answer only the second question, and answer it wrongly for every region
 * still catching up.
 *
 * <h2>The record is small, and this is the whole design (§S3.1)</h2>
 *
 * <p>Almost every property a civilization appears to have is a property of its <em>people</em>, and
 * lives on {@link CivTemplate} where every civ of that race reads the one copy: the default site
 * type, the ethics block, the position roster, the evil flag. The tongue its names are composed in
 * is {@link Race#language}, resolved by name at each generation. None of it is here, and none of it
 * may be copied here — two civs of one race are not allowed to disagree about any of it, and the
 * cheapest way to keep that true is for there to be nowhere for them to disagree.
 *
 * <p><b>The template is referenced by race id and dereferenced at use.</b> That is the project's
 * standing reference rule and it is also §1's: DF stores the template pointer verbatim and never
 * clones it, because the per-template placement quota (§S3.2.2) tallies civs <em>by template
 * identity</em> — a tally a clone would silently defeat by giving each civ its own template to be
 * counted against. Two civs of one race resolve the one {@link Race} entry and therefore the one
 * {@link CivTemplate} instance.
 *
 * <p><b>Values are the one per-civ property and they are still not stored</b> (§S3.1.2). O2 is
 * answered: no writer targets a Civilization, so a civ's value block is write-once at mint, and a
 * fact written once from inputs that never change is a fact that can be recomputed. {@link
 * #values(Values, Races)} derives it from the id — see {@link CivValues}. There is deliberately no
 * stored block against the day religion needs one: the two entity kinds that overwrite values are
 * both out of scope, and a field nothing writes is indistinguishable from a field someone forgot.
 *
 * <p><b>There is no ruler field, and that is not an omission.</b> Who rules is a {@link Reign} whose
 * span contains the year asked about, so "who rules now" and "who ruled when this hall was built"
 * are one lookup with a different argument (§A8.2). A current-ruler field beside the reigns would be
 * two records of one fact, which is the defect §S3.6.4 refuses to copy from DF — and it would answer
 * the year-300 question to a region catching up at year 40.
 *
 * <p><b>There are no site or territory links yet</b> (§S3.4, §S3.5). Both are append-only stores
 * stamped per founded site, and no site is founded by a civilization yet; they arrive with site
 * realisation, as stores rather than as empty lists nothing appends to.
 *
 * @param race the people whose {@link CivTemplate} this civilization reads. An id rather than the
 *        block itself: the block is shared, and a resolved-at-use id is what keeps it shared.
 */
public record Civilization(CivId id, Identifier race, Name name, Span span) {
	public static final Codec<Civilization> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			SimIdCodecs.CIV.fieldOf("id").forGetter(Civilization::id),
			Identifier.CODEC.fieldOf("race").forGetter(Civilization::race),
			Name.CODEC.fieldOf("name").forGetter(Civilization::name),
			Span.CODEC.forGetter(Civilization::span))
			.apply(instance, Civilization::new));

	public Civilization {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(race, "race");
		Objects.requireNonNull(name, "name");
		Objects.requireNonNull(span, "span");
	}

	/** A civilization of {@code race} founded in {@code year} and still standing. */
	public static Civilization founded(CivId id, Identifier race, Name name, int year) {
		return new Civilization(id, race, name, Span.opened(year));
	}

	/** Whether it stood in {@code year}. */
	public boolean stoodIn(int year) {
		return span.contains(year);
	}

	/** This civilization, fallen in {@code year}. The record gains a date; nothing is deleted. */
	public Civilization fallen(int year) {
		return new Civilization(id, race, name, span.ending(year));
	}

	/**
	 * The template this civilization dereferences, or empty if the pack no longer ships its people.
	 *
	 * <p>Empty is a legal, degrading state rather than a broken world, for the reason {@link
	 * Races#get} gives: a race id outlives the race table it was written against. What it costs is
	 * that this civ's ethics fall through to the baseline and its values to neutral — its record,
	 * its name and its history stay readable, which is what the tombstone posture requires of every
	 * dangling reference (§S3.6.3).
	 *
	 * <p>The instance is the registry's, never a copy: every civilization of one people gets the
	 * same object back, which is what the per-template placement quota counts against (§S3.2.2).
	 */
	public Optional<CivTemplate> template(Races races) {
		Objects.requireNonNull(races, "races");
		return races.get(race).flatMap(Race::civilization);
	}

	/**
	 * What this civilization holds every value at: §S3.1.1's racial constants, and a draw for each
	 * value its people declares a band across.
	 *
	 * <p>Recomputed rather than read (§S3.1.2), so the answer is the same in every year, on every
	 * load, and on both sides of a reload — and no save carries it. A civ whose people the pack has
	 * dropped holds no position on anything and its members inherit from the tier above.
	 *
	 * <p>This is a {@link ValueTier#ENTITY} profile because a civilization is one of the things a
	 * figure can belong to, not a rung of its own (§E4). It reaches a member through their
	 * primary-entity slot and {@link CivEntityValues}, and it reaches nobody who does not name this
	 * civilization there.
	 */
	public ValueProfile values(Values values, Races races) {
		Objects.requireNonNull(values, "values");

		return template(races)
				.map(template -> CivValues.derive(values, id, template.values()))
				.orElseGet(() -> ValueProfile.empty(ValueTier.ENTITY));
	}
}
