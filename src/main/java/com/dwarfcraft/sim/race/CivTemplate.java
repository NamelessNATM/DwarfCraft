package com.dwarfcraft.sim.race;

import com.dwarfcraft.sim.ethics.EthicBlock;
import com.dwarfcraft.sim.site.SiteShaping;
import com.dwarfcraft.sim.value.ValueDeclarations;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * The half of a civilization a record dereferences rather than stores (§S3.1), and the peoples it
 * can be founded by.
 *
 * <p>A civilization is small. Everything on this record is shared by every civ drawn from this
 * template and is read through the template pointer at the point of use — which is why the block
 * lives here and not on the civ record. Two civs of one template cannot differ in their ethics,
 * their default site type or their offices, and nothing downstream is allowed to make them.
 *
 * <h2>The template holds the races, not the other way round (T2.4b)</h2>
 *
 * <p>This was a field on {@link Race} — one optional block per people — and the relation was wrong
 * in both directions. A template is founded by a <em>list</em> of peoples (DF's entity raws name
 * fourteen creature tokens in one), and one people can appear under more than one template. The
 * placement pool is that relation flattened: one entry per (template, people) pair, every entry of
 * a template holding the one template instance, which is what the per-template quota tallies on
 * (§S3.2.2).
 *
 * <p>The shape only looked right because each shipped people has exactly one template. That is
 * agreement-under-current-data, and it is this project's most repeated defect.
 *
 * <p>{@link #races} is a list of ids resolved at use, never {@link Race} objects: the project's
 * standing reference rule, and here it also means a template naming a people the pack has since
 * dropped is a dangling id rather than a load failure.
 *
 * <p><b>The one exception is values, and it is not represented here.</b> {@link
 * com.dwarfcraft.sim.value.ValueDeclaration} carries a band a civ's strength is drawn across, so
 * values are the single thing the mint rolls; the declaration is shared, the draw is not.
 *
 * <p><b>The tongue is not on this record.</b> It is {@link Race#language} — the people a civ was
 * founded by is what its members' names are composed in, and now that one template can be founded
 * by several peoples, a tongue here would be a second record of that fact that could disagree with
 * the first.
 *
 * <p><b>There is no tier field and none should be added.</b> Goblins are drawn from the same pool,
 * take the same mint and get the same ruler; what makes them primitive is entirely the data on this
 * record — a permissive ethics block, a different default site type, a different roster, the evil
 * flag. A tier would be an original design decision standing in front of a mechanic that is already
 * data (§S3.7).
 *
 * <h2>Every site-shaping list is here, and none of them is on a people (F1.4)</h2>
 *
 * <p>{@link #siteShaping} is where a civilization may be founded, what a biome is worth to it, which
 * settlements it will take from somebody else, and which of a site's farming ladders its members
 * will work. DF holds all of it on the entity raws and none of it on the creature, and the reason is
 * the one T2.4b already learned here: <b>one template can be founded by several peoples</b>, so a
 * biome list on a race would let two founders of one civilization disagree about where it may stand,
 * with nothing able to resolve the disagreement.
 *
 * <p>The other half of that is enforced at the other loader: {@link RaceLoader}'s field whitelist
 * refuses a race file that writes {@code start_biome} rather than ignoring it.
 *
 * <p><b>Empty and unspecified are opposite there and every field is therefore required</b> — see
 * {@link SiteShaping}. A template that omits a list fails the reload; one that writes {@code []} has
 * said "nowhere" on purpose.
 *
 * <h2>Roster order is load-bearing</h2>
 *
 * <p><b>{@link #positions} is a list, is not sorted, and its order decides who rules.</b> A
 * civilization's first ruler is seated in the office {@link #lawMakingOffice()} returns, which is
 * the backwards scan §S3.1 asks for — so which office is filled at founding is declaration order
 * rather than precedence. <b>Reordering a roster looks cosmetic and changes who rules a whole
 * world.</b> The list therefore keeps the order the file wrote it in, all the way through the
 * codec: {@link List#copyOf} preserves it, the codec is a plain list codec, and nothing anywhere
 * sorts it.
 *
 * <p>This is the registry, in the sense that matters: an office exists because a roster names it,
 * and there is no other table of positions to be the authority instead. The shipped rosters
 * therefore declare their law-making office <b>last</b> — {@code monarch}, {@code druid},
 * {@code demon} — and a pack that declares one first has written a world its hammerer rules.
 *
 * <p>Offices, never incumbents. Every seat but the ruler's starts vacant and is filled by the claim
 * work-list at runtime — offices-at-creation and claims-at-runtime are two halves of one mechanism
 * (§S3.2).
 *
 * @param id the resource path the entry was loaded from, so a generated template pack is
 *        indistinguishable from this one downstream (§S11.1)
 * @param defaultSiteType what a civilization of this template founds. Not checked against a
 *        registry: there is no site-type table yet, and the id is what site realisation will read.
 * @param siteShaping where its settlements may stand, what they are worth, which it takes over and
 *        what its ground may feed it with (F1.4)
 * @param ethics stance per trigger, raw-authored and dereferenced (§S3.1)
 * @param values a base and an optional band per value type (§S3.1.1)
 * @param positions the offices this template's civilizations have, in declaration order
 * @param races the peoples a civilization of this template can be founded by, as ids
 * @param evil DF's entity flag bits 21/30: whether this people's animals and plants are
 *        evil-aligned. <b>Read by region selection</b> — a founder of an evil template takes DF's
 *        {@code +100000} override in a virgin evil region and nothing else reads it on that path
 *        (§59.1, F2.2). The held underworld-breach mechanic is still the second reader and is still
 *        owed (§S3.7). <b>There is no good flag</b>, which is DF's bits 31/32 and an authoring line
 *        rather than a mechanism: {@link com.dwarfcraft.sim.region.RegionAlignment} carries the case
 *        so that writing the flag is all it would cost.
 */
public record CivTemplate(Identifier id, Identifier defaultSiteType, SiteShaping siteShaping,
		EthicBlock ethics, ValueDeclarations values, List<Identifier> positions,
		List<Identifier> races, boolean evil) {
	public CivTemplate {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(defaultSiteType, "default_site_type");
		Objects.requireNonNull(siteShaping, "site shaping");
		Objects.requireNonNull(ethics, "ethics");
		Objects.requireNonNull(values, "values");
		positions = List.copyOf(Objects.requireNonNull(positions, "positions"));
		races = List.copyOf(Objects.requireNonNull(races, "races"));

		if (ethics.isEmpty()) {
			throw new IllegalArgumentException("a civ template declares no ethics; §E3's baseline is "
					+ "complete over every registered trigger, and an empty block resolves every act "
					+ "to not_applicable while looking like a people with no opinions");
		}

		if (values.isEmpty()) {
			throw new IllegalArgumentException("a civ template declares no values; the declarations "
					+ "are what the mint draws a civilization's character from, so a people with "
					+ "none produces civs that are identical and care about nothing");
		}

		if (positions.isEmpty()) {
			throw new IllegalArgumentException("a civ template declares no positions; a civilization "
					+ "seats a real ruler at founding and is never headless (§S3.1), so a roster "
					+ "with no law-making office in it has nobody to seat");
		}

		if (races.isEmpty()) {
			throw new IllegalArgumentException("civ template " + id + " names no races; a template "
					+ "is founded by the peoples it names (§S3.2.2), so one naming none contributes "
					+ "no entry to the placement pool and is a block nothing can ever read");
		}

		if (!siteShaping.tolerates(defaultSiteType)) {
			// The one cross-field statement a file can make that has no reading at all. Every other
			// combination of these lists is a legal, if odd, people: founding nowhere, wanting
			// nothing, farming nothing. A people that will not live in the settlement it builds is
			// a founding that produces a site its own founders walk out of, and the symptom lands
			// in migration rather than in the file that caused it.
			throw new IllegalArgumentException("civ template " + id + " founds " + defaultSiteType
					+ " and does not tolerate it; a people that will not live in what it builds has "
					+ "no reading, and 'tolerates_site' is the list that has to name it");
		}

		requireDistinct(positions, "office", "a roster is offices, and one office is one seat");
		requireDistinct(races, "race", "a template deals each of its peoples one entry per cycle, "
				+ "and a people listed twice would be dealt twice against one quota");
	}

	/**
	 * The office a civilization of this template seats its first ruler in (§S3.1): the roster scanned
	 * backwards, which is the last office declared.
	 *
	 * <p><b>Backwards, and the direction is the whole mechanism.</b> DF scans an entity's positions
	 * from the end and takes the first one carrying the law-making responsibility, so a raws file
	 * that declares its throne after its lesser offices — which every shipped DF entity does — seats
	 * the throne. We have no responsibility table and no position definitions at all: an office is an
	 * id a roster names, and nothing anywhere can be asked whether it makes laws. So every office on
	 * a roster is a candidate, the scan terminates on the first entry it reads, and the law-making
	 * office is <em>defined</em> as the last one declared.
	 *
	 * <p>That is a weaker statement than DF's and it is deliberately not papered over. A predicate
	 * that returned true for everything would be a filtered scan wearing a table's clothes, and would
	 * read as though the responsibility data were present. When positions gain definitions this
	 * becomes a filtered backwards scan and the shipped rosters keep their answers unchanged, because
	 * their law-making office is already the last entry.
	 *
	 * <p>Total, never optional: an empty roster is refused at construction, because a civilization is
	 * never headless and a template with nobody to seat could not found one.
	 */
	public Identifier lawMakingOffice() {
		return positions.getLast();
	}

	/** A template whose civilizations are not the evil kind: everything but the goblins. */
	public CivTemplate(Identifier id, Identifier defaultSiteType, SiteShaping siteShaping,
			EthicBlock ethics, ValueDeclarations values, List<Identifier> positions,
			List<Identifier> races) {
		this(id, defaultSiteType, siteShaping, ethics, values, positions, races, false);
	}

	/**
	 * The codec for the file declaring {@code id}. The id is the filename, never the body — the
	 * shape {@link Race#codec} has, and for the same reason.
	 */
	public static Codec<CivTemplate> codec(Identifier id) {
		return RecordCodecBuilder.create(instance -> instance.group(
				Identifier.CODEC.fieldOf("default_site_type").forGetter(CivTemplate::defaultSiteType),
				SiteShaping.CODEC.forGetter(CivTemplate::siteShaping),
				EthicBlock.CODEC.fieldOf("ethics").forGetter(CivTemplate::ethics),
				ValueDeclarations.CODEC.fieldOf("values").forGetter(CivTemplate::values),
				Identifier.CODEC.listOf().fieldOf("positions").forGetter(CivTemplate::positions),
				Identifier.CODEC.listOf().fieldOf("races").forGetter(CivTemplate::races),
				Codec.BOOL.optionalFieldOf("evil", false).forGetter(CivTemplate::evil))
				.apply(instance, (site, shaping, ethics, values, positions, races, evil) ->
						new CivTemplate(id, site, shaping, ethics, values, positions, races, evil)));
	}

	/**
	 * Refused because both lists are scanned by position: the same office twice is one seat that can
	 * be filled twice, and the duplicate would silently win the backwards scan for the ruler.
	 */
	private static void requireDistinct(List<Identifier> entries, String what, String why) {
		Set<Identifier> seen = new HashSet<>(entries.size());

		for (Identifier entry : entries) {
			if (!seen.add(entry)) {
				throw new IllegalArgumentException("a civ template lists the " + what + " " + entry
						+ " twice; " + why);
			}
		}
	}

	@Override
	public String toString() {
		return "CivTemplate[" + id + (evil ? ", evil" : "") + ", " + races.size() + " races, "
				+ ethics.size() + " ethics, " + values.size() + " values, " + positions.size()
				+ " offices, " + siteShaping + "]";
	}
}
