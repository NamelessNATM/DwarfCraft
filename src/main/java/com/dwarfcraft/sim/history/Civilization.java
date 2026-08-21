package com.dwarfcraft.sim.history;

import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.race.CivTemplate;
import com.dwarfcraft.sim.race.CivTemplates;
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
 * <p><b>The template is referenced by id and dereferenced at use.</b> That is the project's standing
 * reference rule and it is also §1's: DF stores the template pointer verbatim and never clones it,
 * because the per-template placement quota (§S3.2.2) tallies civs <em>by template identity</em> — a
 * tally a clone would silently defeat by giving each civ its own template to be counted against.
 * Two civs of one template resolve the one {@link CivTemplates} entry and therefore the one
 * {@link CivTemplate} instance.
 *
 * <p><b>The template and the people are two fields because they are two facts</b> (T2.4b). A
 * civilization is minted from a {@link com.dwarfcraft.sim.history.PlacementPool.Placement} — a
 * (template, people) pair — and the template is not derivable from the people: one template can be
 * founded by several peoples and one people can be named by several templates. Storing the race
 * alone worked only while each shipped people had exactly one template, which is agreement under
 * current data and not a reference.
 *
 * <p><b>Values are the one per-civ property and they are still not stored</b> (§S3.1.2). O2 is
 * answered: no writer targets a Civilization, so a civ's value block is write-once at mint, and a
 * fact written once from inputs that never change is a fact that can be recomputed. {@link
 * #values(Values, CivTemplates)} derives it from the id — see {@link CivValues}. There is deliberately no
 * stored block against the day religion needs one: the two entity kinds that overwrite values are
 * both out of scope, and a field nothing writes is indistinguishable from a field someone forgot.
 *
 * <p><b>There is no ruler field, and that is not an omission.</b> Who rules is a {@link Reign} whose
 * span contains the year asked about, so "who rules now" and "who ruled when this hall was built"
 * are one lookup with a different argument (§A8.2). A current-ruler field beside the reigns would be
 * two records of one fact, which is the defect §S3.6.4 refuses to copy from DF — and it would answer
 * the year-300 question to a region catching up at year 40.
 *
 * <p><b>The seat is the region it was founded in, and it is not a site link</b> (§S3.3's fourth
 * step). It is stored rather than derived because it depends on which regions the civilizations
 * before it settled, which is not a function of {@link #id}. <b>It is no longer exclusive</b>: two
 * civilizations may be founded in one region, crowded rather than excluded (F1.2, {@link CivSeats}).
 *
 * <p><b>The settlement it founded is not here either, and that is D1's scoping.</b> The year-1 pass
 * secures a {@link com.dwarfcraft.sim.site.Site} before it mints this record, so no civilization
 * comes out of that pass siteless — but the site belongs to the transaction and not to the type. A
 * field here would make a siteless civilization unrepresentable, which would block nomadic groups and
 * outcast bands permanently and would be wrong about a civilization that has lost every site it held.
 *
 * <p><b>There are no site or territory links on the record</b> (§S3.4, §S3.5). Both are stores keyed
 * elsewhere — the link book answers what this civilization holds and where it is seated, and the
 * territory record what it claims and reaches — and a list here would be a second copy of an answer
 * they already give.
 *
 * @param template the {@link CivTemplate} this civilization reads. An id rather than the block
 *        itself: the block is shared, and a resolved-at-use id is what keeps it shared.
 * @param race the people that founded it, whose tongue its members' names are composed in
 * @param seat the civilized region it was founded in, held for as long as the record stands — a
 *        civilization does not move, and if one ever does this becomes a span like the rest
 */
public record Civilization(CivId id, Identifier template, Identifier race, Name name, RegionPos seat,
		Span span) {
	public static final Codec<Civilization> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			SimIdCodecs.CIV.fieldOf("id").forGetter(Civilization::id),
			Identifier.CODEC.fieldOf("template").forGetter(Civilization::template),
			Identifier.CODEC.fieldOf("race").forGetter(Civilization::race),
			Name.CODEC.fieldOf("name").forGetter(Civilization::name),
			RegionPos.CODEC.fieldOf("seat").forGetter(Civilization::seat),
			Span.CODEC.forGetter(Civilization::span))
			.apply(instance, Civilization::new));

	public Civilization {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(template, "template");
		Objects.requireNonNull(race, "race");
		Objects.requireNonNull(name, "name");
		Objects.requireNonNull(seat, "seat");
		Objects.requireNonNull(span, "span");
	}

	/**
	 * A civilization of {@code template} founded by {@code race} in {@code year}, still standing.
	 *
	 * <p><b>{@code template} and {@code seat} are required fields on a persisted record and there is
	 * no migration, because there is no save that can be missing them.</b> Until this build nothing
	 * minted a civilization at all — {@link CivPlacement} was built with no founder to call — so every
	 * {@link WorldHistory} written before it holds an empty civilization list, which parses under this
	 * codec as it did under the last one. {@link WorldHistoryData#DATA_VERSION} therefore does not
	 * move.
	 *
	 * <p><b>This is the last change that may reason that way.</b> {@link CivFounding} is now wired
	 * into both founding paths, so the next world created writes civilizations to disk; from here on,
	 * renaming or removing a field on this record is a migration and a load test against a save made
	 * by this build.
	 */
	public static Civilization founded(CivId id, Identifier template, Identifier race, Name name,
			RegionPos seat, int year) {
		return new Civilization(id, template, race, name, seat, Span.opened(year));
	}

	/** Whether it stood in {@code year}. */
	public boolean stoodIn(int year) {
		return span.contains(year);
	}

	/** This civilization, fallen in {@code year}. The record gains a date; nothing is deleted. */
	public Civilization fallen(int year) {
		return new Civilization(id, template, race, name, seat, span.ending(year));
	}

	/**
	 * The template this civilization dereferences, or empty if the pack no longer ships it.
	 *
	 * <p>Empty is a legal, degrading state rather than a broken world, for the reason {@link
	 * CivTemplates#get} gives: a template id outlives the table it was written against. What it
	 * costs is that this civ's ethics fall through to the baseline and its values to neutral — its
	 * record, its name and its history stay readable, which is what the tombstone posture requires
	 * of every dangling reference (§S3.6.3).
	 *
	 * <p>The instance is the registry's, never a copy: every civilization of one template gets the
	 * same object back, which is what the per-template placement quota counts against (§S3.2.2).
	 */
	public Optional<CivTemplate> template(CivTemplates templates) {
		Objects.requireNonNull(templates, "templates");
		return templates.get(template);
	}

	/**
	 * The people that founded it, or empty if the pack no longer ships it — the same degrading state
	 * the template gets, and the field the tongue of its members' names is read from.
	 */
	public Optional<Race> people(Races races) {
		Objects.requireNonNull(races, "races");
		return races.get(race);
	}

	/**
	 * What this civilization holds every value at: §S3.1.1's racial constants, and a draw for each
	 * value its people declares a band across.
	 *
	 * <p>Recomputed rather than read (§S3.1.2), so the answer is the same in every year, on every
	 * load, and on both sides of a reload — and no save carries it. A civ whose template the pack has
	 * dropped holds no position on anything and its members inherit from the tier above.
	 *
	 * <p>This is a {@link ValueTier#ENTITY} profile because a civilization is one of the things a
	 * figure can belong to, not a rung of its own (§E4). It reaches a member through their
	 * primary-entity slot and {@link CivEntityValues}, and it reaches nobody who does not name this
	 * civilization there.
	 */
	public ValueProfile values(Values values, CivTemplates templates) {
		Objects.requireNonNull(values, "values");

		return template(templates)
				.map(template -> CivValues.derive(values, id, template.values()))
				.orElseGet(() -> ValueProfile.empty(ValueTier.ENTITY));
	}
}
