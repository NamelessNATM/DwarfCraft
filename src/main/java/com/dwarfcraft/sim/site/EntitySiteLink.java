package com.dwarfcraft.sim.site;

import com.dwarfcraft.sim.id.EntityId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.dwarfcraft.sim.id.SiteId;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * That an entity is something to a site, what, and what it used to be (§59.9).
 *
 * <h2>One object, two indexes, a stamped meaning</h2>
 *
 * <p>DF has one link writer with 123 callers, and it files the object it mints into <em>both</em>
 * vectors — the entity's and the site's. "Which side does the link live on" is therefore not a
 * question anyone gets to answer per call site: it lives on both, as one object, and what varies
 * between callers is only which entity owns it. {@link SiteLinks} is that writer, and it is the
 * reason nothing here is public to construct: a link built directly would be filed in neither
 * index, and the failure is invisible from either side alone.
 *
 * <p><b>The creator stamps nothing meaningful.</b> A fresh link is {@link SiteLinkType#NONE} with
 * no flags — every meaning arrives from the caller after the mint returns. That is the same
 * caller-stamped pattern as the depth pair (§59.9) and the promotion buffer (T0.3), and it is what
 * lets one writer serve the government mint, the founding pass and the seat without knowing why any
 * of them asked.
 *
 * <h2>The archive word is the whole history layer</h2>
 *
 * <p>Nothing is ever nulled and no link is ever deleted. Clearing a flag moves it into
 * {@link #archived} in the same act — {@code former |= (flags & cleared); flags &= ~cleared} — so
 * <b>a lapsed claim is a link with archived flags, never an absent link</b> (§59.13, D12). It buys
 * <em>this was once the capital</em> for free, and it costs one word per link.
 *
 * <p>It also makes two different questions answerable forever off the same list: <em>does this
 * entity hold a site now</em> and <em>has it ever held one</em>. An ex-site-holding civilization
 * carries a full vector of dead links, which is a history rather than a leak, and a site with two
 * claimants — one lapsed, one live — needs no null state to express it (§59.14).
 *
 * <h2>What is deliberately not here</h2>
 *
 * <p><b>No site position.</b> DF copies the site's coordinates onto the link. Ours resolves through
 * {@link #site}, because a copied position is a second answer to a question the site record already
 * answers, and the two can disagree the first time anything moves.
 *
 * <p><b>No start or end year, no link strength, no cache index.</b> DF writes none of these at any
 * founding, and its ownership predicate reads the start only as {@code −1} — the value it never
 * leaves. A field written nowhere is a field nothing can read correctly, and this project's rule
 * about DF's dead current-owner field is precisely that declaring one gets it read as truth
 * eventually (D12). The door that ends a link is the door that adds an end year.
 *
 * @param entity who holds the tie. Typed on {@link EntityId} rather than on a civilization: DF's
 *        link owner is a historical entity, and at year 1 the first of the two links belongs to the
 *        site's government rather than to the civilization that minted it
 * @param site what the tie is to
 * @param type what kind of tie it is, and half the ownership predicate
 * @param flags what it means now
 * @param archived what it once meant. A flag may be in both — held before, held again
 */
public record EntitySiteLink(EntityId entity, SiteId site, SiteLinkType type,
		Set<SiteLinkFlag> flags, Set<SiteLinkFlag> archived) {
	public static final Codec<EntitySiteLink> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			SimIdCodecs.ENTITY.fieldOf("entity").forGetter(EntitySiteLink::entity),
			SimIdCodecs.SITE.fieldOf("site").forGetter(EntitySiteLink::site),
			SiteLinkType.CODEC.fieldOf("type").forGetter(EntitySiteLink::type),
			flagSet().fieldOf("flags").forGetter(EntitySiteLink::flags),
			flagSet().fieldOf("archived").forGetter(EntitySiteLink::archived))
			.apply(instance, EntitySiteLink::new));

	public EntitySiteLink {
		Objects.requireNonNull(entity, "entity");
		Objects.requireNonNull(site, "site");
		Objects.requireNonNull(type, "type");

		flags = immutable(flags, "flags");
		archived = immutable(archived, "archived");
	}

	/**
	 * A link that exists and means nothing yet — what {@link SiteLinks} mints and the only shape a
	 * link is ever born in.
	 *
	 * <p>Package-private, and that is the single-door guard: the writer is the one thing that can
	 * make a link, because it is the one thing that files it in both indexes.
	 */
	static EntitySiteLink fresh(EntityId entity, SiteId site) {
		return new EntitySiteLink(entity, site, SiteLinkType.NONE, Set.of(), Set.of());
	}

	/**
	 * This link given {@code type} and carrying {@code added} as well as what it already carried.
	 *
	 * <p>Package-private for the reason {@link #fresh} is: the object lives in the writer's map, so
	 * a stamp made anywhere else is a value nobody filed — a lost write that reads correctly at the
	 * call site and is absent from both indexes.
	 *
	 * @throws IllegalArgumentException if this link already has a different type. Retyping is a
	 *     change of what a tie <em>is</em> rather than of what it means, and nothing in the founding
	 *     path does it; a caller that means to is asking for a door that does not exist yet
	 */
	EntitySiteLink stamped(SiteLinkType stamp, Set<SiteLinkFlag> added) {
		Objects.requireNonNull(stamp, "type");

		if (type != SiteLinkType.NONE && type != stamp) {
			throw new IllegalArgumentException(entity.display() + "'s link to " + site.display()
					+ " is a " + type.getSerializedName() + " link and cannot be restamped as a "
					+ stamp.getSerializedName() + " one. A link's type is what the tie is, stamped "
					+ "once by the door that made it; what it means is the flags, and those move");
		}

		EnumSet<SiteLinkFlag> now = copy(flags);
		now.addAll(added);
		return new EntitySiteLink(entity, site, stamp, now, archived);
	}

	/**
	 * This link with {@code removed} cleared — <b>and archived in the same act</b>, which is the
	 * whole of the never-erase idiom (§59.13). A flag that was not set is not archived: it was never
	 * true, and recording it as former would be inventing a history.
	 */
	EntitySiteLink cleared(Set<SiteLinkFlag> removed) {
		EnumSet<SiteLinkFlag> lapsing = copy(flags);
		lapsing.retainAll(removed);

		EnumSet<SiteLinkFlag> now = copy(flags);
		now.removeAll(lapsing);

		EnumSet<SiteLinkFlag> former = copy(archived);
		former.addAll(lapsing);

		return new EntitySiteLink(entity, site, type, now, former);
	}

	/** What identifies a link: the pair. Two entities may hold links to one site; one may not hold two. */
	public Bond bond() {
		return new Bond(entity, site);
	}

	/** Whether the link means this now. */
	public boolean carries(SiteLinkFlag flag) {
		return flags.contains(flag);
	}

	/** Whether it ever did — including now. The question a null state could not have answered. */
	public boolean everCarried(SiteLinkFlag flag) {
		return flags.contains(flag) || archived.contains(flag);
	}

	/**
	 * Whether this link is the one that makes its entity the site's owner: {@link SiteLinkType#ALL}
	 * plus {@link SiteLinkFlag#RESIDENCE}.
	 *
	 * <p><b>Ownership is this predicate and nothing else.</b> No site carries a current-owner field
	 * and nothing rewrites a scalar on conquest, because there is no scalar to rewrite: who holds a
	 * site is derived from its link list every time it is asked (D12). DF declared such a field,
	 * wired it to nothing, and persists it in every save — the exact shape this project does not add.
	 */
	public boolean holding() {
		return type == SiteLinkType.ALL && carries(SiteLinkFlag.RESIDENCE);
	}

	@Override
	public String toString() {
		return entity.display() + " → " + site.display() + " " + type.getSerializedName()
				+ " " + flags + (archived.isEmpty() ? "" : " was " + archived);
	}

	/**
	 * The key a link is filed under, and what makes the writer a get-or-create rather than an
	 * appender: a second call for a pair that already has a link finds it.
	 *
	 * <p>That is what keeps a year-1 founding at two links rather than three — the capital stamp is
	 * a get, because the civilization already has the link the land-holder arm made (§59.9).
	 */
	public record Bond(EntityId entity, SiteId site) {
		public Bond {
			Objects.requireNonNull(entity, "entity");
			Objects.requireNonNull(site, "site");
		}
	}

	private static Codec<Set<SiteLinkFlag>> flagSet() {
		return SiteLinkFlag.CODEC.listOf().xmap(EntitySiteLink::immutableOf, List::copyOf);
	}

	private static Set<SiteLinkFlag> immutableOf(List<SiteLinkFlag> read) {
		return immutable(Set.copyOf(read), "flags");
	}

	/**
	 * An unmodifiable set in enum order, so that two links carrying the same flags serialize to the
	 * same bytes however they were stamped — a save that differs by stamping order is a save that
	 * looks changed on every rewrite.
	 */
	private static Set<SiteLinkFlag> immutable(Set<SiteLinkFlag> given, String what) {
		Objects.requireNonNull(given, what);
		return Collections.unmodifiableSet(copy(given));
	}

	private static EnumSet<SiteLinkFlag> copy(Set<SiteLinkFlag> given) {
		EnumSet<SiteLinkFlag> ordered = EnumSet.noneOf(SiteLinkFlag.class);
		ordered.addAll(given);
		return ordered;
	}
}
