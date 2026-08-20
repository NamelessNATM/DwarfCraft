package com.dwarfcraft.sim.site;

import com.dwarfcraft.sim.history.Civilization;
import com.dwarfcraft.sim.id.GovernmentId;
import com.dwarfcraft.sim.race.CivTemplate;
import com.dwarfcraft.sim.race.CivTemplates;
import com.dwarfcraft.sim.value.ValueProfile;
import com.dwarfcraft.sim.value.Values;

import net.minecraft.resources.Identifier;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The one door a site government comes through, and the whole of §S3.5.1's derivation copy (§59.8).
 *
 * <h2>One body, and every founding door calls it</h2>
 *
 * <p><b>No year, no game mode and no stage is read here, and that is a finding rather than a
 * simplification.</b> DF's mint reads none of them either: worldgen civ placement and both stage-8
 * expansion doors push identical arguments into an identical function, so the year-1 path takes no
 * shortcut the conquest path does not get. There is therefore nothing to arm on — a conquest mint is
 * this call with a different parent and a different ordinal on the id, and a second body written for
 * it would be a copy free to drift from this one.
 *
 * <p>That is also why <b>conquest mints a fresh government rather than transferring one</b>. Nothing
 * here looks for an existing government of the site, because there is nothing to look with: the
 * parameters are a parent, a template table, a value table and a site type. Governments accumulate,
 * and a world's government count is not a function of its site count in either direction (§S3.5).
 *
 * <h2>The site contributes one bit</h2>
 *
 * <p>DF's mint reads the site six ways and five of them are linkage — the id, the position, the depth
 * pair and the flag all go into stamping links and territory, which is the caller's work on every
 * founding path (§59.9, §59.11) and is {@link SiteLinks}' here. What is left is
 * {@code sete(type == 8 Fortress)}: one bit, suppressing the position copy.
 *
 * <p><b>So the site arrives as its type and nothing else.</b> A {@link Site} parameter would put the
 * position, the maker and the depth pair in reach of a function that must not read them, and the
 * natural implementation reads what it is handed. This takes the type id, reduces it to the bit with
 * {@link SiteTypes#isFortress}, and has no second question it could ask by adding a lookup — the same
 * seam {@link FoundingTile} takes on the allocator's terrain side.
 */
public final class GovernmentMint {
	private GovernmentMint() {
	}

	/**
	 * The government of a site of {@code siteType}, derived from {@code parent} and holding
	 * {@code id}.
	 *
	 * <p><b>{@code parent} is read and discarded.</b> Nothing it names survives into the return value
	 * except what §S3.5.1 copies: its template pointer, its people, and the value block its id draws.
	 * Its own id is not among them (§S3.5.1's no-back-reference), and neither is its name, its seat or
	 * its span — a derived entity begins as its parent's worldview, never its estate.
	 *
	 * <p><b>Nothing is linked here.</b> The residence link that makes this government the site's owner
	 * is stamped by the caller after this returns, which is DF's pattern at every call site and T0.3's
	 * (§59.9): the mint's parent is the civilization, so the founding door writes the government's
	 * link first and the civilization's second, and no civ-to-government link is written at all.
	 *
	 * <p><b>And nothing is seated.</b> The roster copied here is offices with zero incumbents; the
	 * universal vacancy pass runs immediately afterwards and fills them, and it is the same pass that
	 * fills a civilization's (§59.6). Derive empty, then fill — offices-at-creation and claims-at-
	 * runtime are two halves of one mechanism (§3.2).
	 *
	 * @param siteType what the site is, as {@link Site#type()} carries it. The only thing the site
	 *        says to this function, and it says it once
	 */
	public static SiteGovernment derive(GovernmentId id, Civilization parent, CivTemplates templates,
			Values values, Identifier siteType) {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(parent, "parent");
		Objects.requireNonNull(templates, "templates");
		Objects.requireNonNull(values, "values");
		Objects.requireNonNull(siteType, "siteType");

		Optional<CivTemplate> block = parent.template(templates);

		// The conditional arm, reproduced rather than smoothed (§S3.5, T3.5). A government seated at
		// a fortress inherits no offices at all — not a shorter roster, none — so its every seat is
		// unfillable and the vacancy pass has nothing to run over. A template the pack has since
		// dropped lands in the same place by a different route: there is no roster to copy, and an
		// invented one would be offices this people never declared (§S3.6.3).
		List<Identifier> positions = SiteTypes.isFortress(siteType) || block.isEmpty()
				? List.of()
				: block.get().positions();

		// The one item that is copied as a value rather than as a pointer, and the copy is taken here
		// because it is a function of the parent's id — see SiteGovernment. Deriving it later, from
		// this record, would roll a character instead of inheriting one.
		ValueProfile inherited = parent.values(values, templates);

		return new SiteGovernment(id, parent.template(), parent.race(), inherited, positions);
	}
}
