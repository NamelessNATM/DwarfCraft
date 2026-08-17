package com.dwarfcraft.sim.race;

import com.dwarfcraft.sim.ethics.EthicBlock;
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
 * <h2>Roster order is load-bearing</h2>
 *
 * <p>{@link #positions} is a list and is <b>not sorted</b>. A civilization's first ruler is chosen
 * by scanning the roster backwards, so which law-making office is filled at founding is registry
 * order rather than precedence. Reordering a roster looks cosmetic and changes who rules; the list
 * therefore keeps the order the file wrote it in, all the way through the codec.
 *
 * <p>Offices, never incumbents. Every seat but the ruler's starts vacant and is filled by the claim
 * work-list at runtime — offices-at-creation and claims-at-runtime are two halves of one mechanism
 * (§S3.2).
 *
 * @param id the resource path the entry was loaded from, so a generated template pack is
 *        indistinguishable from this one downstream (§S11.1)
 * @param defaultSiteType what a civilization of this template founds. Not checked against a
 *        registry: there is no site-type table yet, and the id is what site realisation will read.
 * @param ethics stance per trigger, raw-authored and dereferenced (§S3.1)
 * @param values a base and an optional band per value type (§S3.1.1)
 * @param positions the offices this template's civilizations have, in declaration order
 * @param races the peoples a civilization of this template can be founded by, as ids
 * @param evil data with no consumer: what the held underworld-breach mechanic will read (§S3.7).
 *        Deliberately unread — do not add a consumer to justify the field.
 */
public record CivTemplate(Identifier id, Identifier defaultSiteType, EthicBlock ethics,
		ValueDeclarations values, List<Identifier> positions, List<Identifier> races, boolean evil) {
	public CivTemplate {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(defaultSiteType, "default_site_type");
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

		requireDistinct(positions, "office", "a roster is offices, and one office is one seat");
		requireDistinct(races, "race", "a template deals each of its peoples one entry per cycle, "
				+ "and a people listed twice would be dealt twice against one quota");
	}

	/** A template whose civilizations are not the evil kind: everything but the goblins. */
	public CivTemplate(Identifier id, Identifier defaultSiteType, EthicBlock ethics,
			ValueDeclarations values, List<Identifier> positions, List<Identifier> races) {
		this(id, defaultSiteType, ethics, values, positions, races, false);
	}

	/**
	 * The codec for the file declaring {@code id}. The id is the filename, never the body — the
	 * shape {@link Race#codec} has, and for the same reason.
	 */
	public static Codec<CivTemplate> codec(Identifier id) {
		return RecordCodecBuilder.create(instance -> instance.group(
				Identifier.CODEC.fieldOf("default_site_type").forGetter(CivTemplate::defaultSiteType),
				EthicBlock.CODEC.fieldOf("ethics").forGetter(CivTemplate::ethics),
				ValueDeclarations.CODEC.fieldOf("values").forGetter(CivTemplate::values),
				Identifier.CODEC.listOf().fieldOf("positions").forGetter(CivTemplate::positions),
				Identifier.CODEC.listOf().fieldOf("races").forGetter(CivTemplate::races),
				Codec.BOOL.optionalFieldOf("evil", false).forGetter(CivTemplate::evil))
				.apply(instance, (site, ethics, values, positions, races, evil) ->
						new CivTemplate(id, site, ethics, values, positions, races, evil)));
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
				+ " offices]";
	}
}
