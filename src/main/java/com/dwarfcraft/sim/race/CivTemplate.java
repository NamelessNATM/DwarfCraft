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
 * The half of a race template a civilization dereferences rather than stores (§S3.1).
 *
 * <p>A civilization is small. Everything on this record is shared by every civ of the people that
 * declares it and is read through the template pointer at the point of use — which is why the block
 * lives here and not on the civ record. Two civs of one race cannot differ in their ethics, their
 * default site type or their offices, and nothing downstream is allowed to make them.
 *
 * <p><b>The one exception is values, and it is not represented here.</b> {@link
 * com.dwarfcraft.sim.value.ValueDeclaration} carries a band a civ's strength is drawn across, so
 * values are the single thing the mint rolls; the declaration is shared, the draw is not.
 *
 * <p><b>The people's tongue is not on this record either.</b> It is {@link Race#language}, which is
 * already the translation token §S3.1 names and is already resolved by name at every generation
 * rather than cached. A second field for one fact is the shape that lets two records of it
 * disagree.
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
 * @param defaultSiteType what a civilization of this people founds. Not checked against a registry:
 *        there is no site-type table yet, and the id is what site realisation will read.
 * @param ethics stance per trigger, raw-authored and dereferenced (§S3.1)
 * @param values a base and an optional band per value type (§S3.1.1)
 * @param positions the offices this people's civilizations have, in declaration order
 * @param evil data with no consumer: what the held underworld-breach mechanic will read (§S3.7).
 *        Deliberately unread — do not add a consumer to justify the field.
 */
public record CivTemplate(Identifier defaultSiteType, EthicBlock ethics, ValueDeclarations values,
		List<Identifier> positions, boolean evil) {
	public static final Codec<CivTemplate> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Identifier.CODEC.fieldOf("default_site_type").forGetter(CivTemplate::defaultSiteType),
			EthicBlock.CODEC.fieldOf("ethics").forGetter(CivTemplate::ethics),
			ValueDeclarations.CODEC.fieldOf("values").forGetter(CivTemplate::values),
			Identifier.CODEC.listOf().fieldOf("positions").forGetter(CivTemplate::positions),
			Codec.BOOL.optionalFieldOf("evil", false).forGetter(CivTemplate::evil))
			.apply(instance, CivTemplate::new));

	public CivTemplate {
		Objects.requireNonNull(defaultSiteType, "default_site_type");
		Objects.requireNonNull(ethics, "ethics");
		Objects.requireNonNull(values, "values");
		positions = List.copyOf(Objects.requireNonNull(positions, "positions"));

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

		requireDistinct(positions);
	}

	/** A people whose civilizations are not the evil kind: everything but the goblins. */
	public CivTemplate(Identifier defaultSiteType, EthicBlock ethics, ValueDeclarations values,
			List<Identifier> positions) {
		this(defaultSiteType, ethics, values, positions, false);
	}

	/**
	 * Refused because a roster is scanned by position: the same office twice is one seat that can be
	 * filled twice, and the duplicate would silently win the backwards scan for the ruler.
	 */
	private static void requireDistinct(List<Identifier> positions) {
		Set<Identifier> seen = new HashSet<>(positions.size());

		for (Identifier position : positions) {
			if (!seen.add(position)) {
				throw new IllegalArgumentException("a civ template lists the office " + position
						+ " twice; a roster is offices, and one office is one seat");
			}
		}
	}

	@Override
	public String toString() {
		return "CivTemplate[" + defaultSiteType + (evil ? ", evil" : "") + ", " + ethics.size()
				+ " ethics, " + values.size() + " values, " + positions.size() + " offices]";
	}
}
