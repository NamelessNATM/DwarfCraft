package com.dwarfcraft.sim.site;

import com.dwarfcraft.sim.ethics.EthicBlock;
import com.dwarfcraft.sim.id.GovernmentId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.dwarfcraft.sim.race.CivTemplate;
import com.dwarfcraft.sim.race.CivTemplates;
import com.dwarfcraft.sim.value.ValueProfile;
import com.dwarfcraft.sim.value.ValueTier;
import com.dwarfcraft.sim.value.Values;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The body that governs one site: a separate entity derived from a civilization, never a field on
 * the site (§S3.5, §59.8).
 *
 * <h2>A derived entity begins as its parent's worldview, never its estate</h2>
 *
 * <p>Everything here was copied from the civilization that founded the site, and everything a
 * civilization owns was left behind — its id, its name, its seat, its span, its links, its offices'
 * occupants. That sentence is the whole record. {@link GovernmentMint} is the copy and the only
 * thing that performs it.
 *
 * <p><b>There is no reference to the parent, and its absence is the design (§S3.5.1).</b> DF's
 * derivation takes the parent as a parameter, reads it and discards it, so what an entity inherited
 * is unrecoverable from the entity afterwards. Nothing here is a {@code parent} field, nothing is a
 * {@code civ} field, and the id is derived from the <em>site</em> rather than from the maker for the
 * same reason ({@link GovernmentId}). A back-reference would also be the second answer to a question
 * the link list already answers, which is D12's rule about DF's dead current-owner field arriving
 * one entity kind later.
 *
 * <h2>What is copied, and what most of it turns into here</h2>
 *
 * <p>§S3.5.1's copy list is template pointer, race, three flag bits, performed forms, ethics, values,
 * scholar flag and permitted skills — plus deities and worship, and plus positions where the seat is
 * not a fortress. On our tree most of that list <b>is the template pointer</b>: ethics, the offices a
 * roster names, the value declarations and the evil flag all live on {@link CivTemplate}, shared by
 * every civilization of that people and dereferenced at use (§S3.1). Copying the pointer copies them,
 * and a second ethics block here would be exactly the divergence that record exists to prevent.
 * Performed forms, the scholar flag, permitted skills, deities and worship have no counterpart in
 * this tree at all, and a field for each would be eight fields nothing writes.
 *
 * <p><b>The flag bits have nothing to propagate, and the shape they would need is recorded rather
 * than built.</b> DF masks an entity's flag word down to three bits and then re-adds specific ones
 * as independent tests — two steps, because one wider mask agrees with DF on today's bits and
 * diverges the moment a bit is added. We have no per-entity flag word: the one flag in the tree is
 * {@link CivTemplate#evil}, which is on the shared block and arrives with the pointer. If an entity
 * ever gains a flag of its own, it is the two-step shape that goes here.
 *
 * <p><b>Values are the one item that is genuinely stored, and the one that could have gone wrong
 * silently.</b> A civilization's block is derived from its own id and written down nowhere
 * (§S3.1.2), which is correct there because nothing overwrites it. A government's block is
 * <em>inherited</em>, so it is not a function of this record's identity: a government that derived
 * one from its own id would roll a fresh character and look exactly like a working copy. It is a
 * snapshot in the strict sense — it keeps the numbers taken at derivation even if the derivation
 * scheme is later re-versioned and its parent re-draws, which is what a one-shot copy means.
 *
 * @param positions the offices this government has, in the roster's declaration order — <b>and never
 *        who holds them</b>. Every seat starts vacant, and the universal vacancy pass fills them
 *        immediately afterwards (§3.2, §59.6). Empty for a fortress seat, which inherits no offices
 *        at all.
 *        <p>~~A vacancy is the absence of an {@link com.dwarfcraft.sim.history.Incumbency} rather
 *        than a record holding nobody.~~ Falsified by succession.md §2.1: an empty seat is a
 *        {@link com.dwarfcraft.sim.office.Seat} that exists and holds nobody, and it has to be, or
 *        an office nobody ever materialised a seat for and a seat somebody was carried out of are
 *        the same nothing. What stays true is the half this list was written for — <em>these ids are
 *        a declaration</em>, and a government's roster copy never becomes the seat record
 */
public record SiteGovernment(GovernmentId id, Identifier template, Identifier race,
		ValueProfile values, List<Identifier> positions) {
	public SiteGovernment {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(template, "template");
		Objects.requireNonNull(race, "race");
		Objects.requireNonNull(values, "values");
		positions = List.copyOf(Objects.requireNonNull(positions, "positions"));

		if (values.tier() != ValueTier.ENTITY) {
			throw new IllegalArgumentException("a site government holds a " + values.tier()
					+ " value profile; a government is something a figure belongs to rather than a "
					+ "rung of its own, so its block sits in the same slot a civilization's does (§E4)");
		}
	}

	/**
	 * The codec for a government, over the value registry its block is checked against.
	 *
	 * <p>A factory rather than a constant because {@link ValueProfile#codec} is one — see there. No
	 * store calls this yet: the ledger that holds governments arrives with the founding door that has
	 * somewhere to commit them, the same way the link book did.
	 */
	public static Codec<SiteGovernment> codec(Values values) {
		return RecordCodecBuilder.create(instance -> instance.group(
				SimIdCodecs.GOVERNMENT.fieldOf("id").forGetter(SiteGovernment::id),
				Identifier.CODEC.fieldOf("template").forGetter(SiteGovernment::template),
				Identifier.CODEC.fieldOf("race").forGetter(SiteGovernment::race),
				ValueProfile.codec(ValueTier.ENTITY, values).fieldOf("values")
						.forGetter(SiteGovernment::values),
				Identifier.CODEC.listOf().fieldOf("positions").forGetter(SiteGovernment::positions))
				.apply(instance, SiteGovernment::new));
	}

	/**
	 * The template this government reads, or empty if the pack no longer ships it — the same
	 * degrading state {@link com.dwarfcraft.sim.history.Civilization#template} gets, and the reader
	 * that makes "ethics were copied by copying the pointer" true rather than asserted.
	 *
	 * <p>The instance is the registry's, so a government and the civilization it was derived from
	 * resolve the one block and cannot come to disagree about it.
	 */
	public Optional<CivTemplate> template(CivTemplates templates) {
		Objects.requireNonNull(templates, "templates");
		return templates.get(template);
	}

	/** What this government criminalises, which is its people's block and not its own (§S3.1). */
	public Optional<EthicBlock> ethics(CivTemplates templates) {
		return template(templates).map(CivTemplate::ethics);
	}

	@Override
	public String toString() {
		return "SiteGovernment[" + id.display() + ", " + template + ", " + positions.size()
				+ " offices]";
	}
}
