package com.dwarfcraft.sim.narrate;

import com.dwarfcraft.sim.id.EventId;
import com.dwarfcraft.sim.knowledge.KnowledgeFlag;
import com.dwarfcraft.sim.knowledge.KnowledgePool;
import com.dwarfcraft.sim.title.Binding;

import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * One event as somebody holds it: what happened, when they think it happened, and who they can put
 * in the sentence (§2.3).
 *
 * <h2>Resolved by the caller, never by the narrator</h2>
 *
 * <p>Roles arrive as {@link Binding}s rather than as ids, for the reason {@code EventSubject}'s
 * participants do: resolving an id needs a ledger, and a narrator that resolved them would need to
 * know which ledger per kind of participant — the branch §2.2 exists to delete. Whoever assembles
 * an account has already resolved them, and has already decided which of them this knower believes
 * were there. A rumour, a dialogue line, a legends entry and a book page each build the account
 * their own way and share every word that comes out of it.
 *
 * <p><b>Never persisted.</b> There is no codec here and there must not be one. An account is a view
 * over the record plus one knower's belief at one moment, assembled to be narrated and dropped —
 * storing it would be storing a rendering decision, which is the mistake {@code TitleTuple} exists
 * not to make.
 *
 * <h2>Roles are token names</h2>
 *
 * <p>A role is the {@code [TOKEN]} an authored line writes to reach it — {@code ACTOR},
 * {@code TARGET}, {@code SITE} — so a bank ships new roles the day a caller supplies them and
 * nothing in Java names one. The standard vocabulary ({@code ADJ}, {@code PHRASE} and friends) and
 * the two the narrator itself fills are refused, because a role shadowing one of those would make
 * a line mean something different depending on which account filled it.
 *
 * <h2>What the knowledge pool is for</h2>
 *
 * <p>A role may name the {@link KnowledgeFlag} a knower needs before they can speak that slot at
 * all — the lineage that tells them whose son the king was, the geography that lets them place the
 * fortress. A knower without it does not get a hole in the sentence: {@link BankedNarrator} draws
 * only from lines that do not reach for a withheld slot, so the account comes out vaguer rather
 * than broken. That is the whole of the pool's job here, and it needs no new authored format.
 *
 * @param id the event this is an account of. A reference, per the UUID rule — nothing here holds
 *     the record, and two accounts of one event share this id and nothing else
 * @param type the event type, which is what selects the sentence bank
 * @param year the year this knower believes it happened in, which is not necessarily the year it
 *     did (§2.6)
 */
public record EventAccount(EventId id, Identifier type, int year, List<Role> roles) {
	/**
	 * The role a line reaches through {@code [NAME]}, if an account declares one. Prose written in
	 * the standard vocabulary then reads about the event's principal without the bank having to
	 * know which role that is; an account with no such role leaves {@code [NAME]} to widen into a
	 * random noun exactly as §2.2's fallback does.
	 */
	public static final String SUBJECT = "SUBJECT";

	/** Filled by the narrator from the account and the year it is asked about, not by a role. */
	static final Set<String> NARRATOR_TOKENS = Set.of("YEAR", "YEARS_AGO");

	/** {@code StandardTokens}' vocabulary. A role may not shadow one of these. */
	static final Set<String> STANDARD_TOKENS = Set.of(
			"NAME", "NO_ART_NAME", "ANY_PRONOUN", "ANY_AGE", "PHRASE", "ADJ", "NOUN");

	public EventAccount {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(type, "type");
		roles = List.copyOf(Objects.requireNonNull(roles, "roles"));

		Set<String> seen = new LinkedHashSet<>();

		for (Role role : roles) {
			if (!seen.add(role.token())) {
				// Two bindings for one slot is an account that cannot say which it meant, and the
				// line would silently take whichever the map happened to keep.
				throw new IllegalArgumentException("account of " + id.display() + " binds role ["
						+ role.token() + "] twice");
			}
		}
	}

	/** An account with no roles at all: the event happened, and this knower can name nothing in it. */
	public static EventAccount bare(EventId id, Identifier type, int year) {
		return new EventAccount(id, type, year, List.of());
	}

	/** This account with {@code role} added. */
	public EventAccount with(Role role) {
		List<Role> added = new ArrayList<>(roles);
		added.add(Objects.requireNonNull(role, "role"));

		return new EventAccount(id, type, year, added);
	}

	/**
	 * The slots {@code knower} may speak, in declaration order.
	 *
	 * <p>Order is kept because it is the order the caller stated, and a narrator's line draw is
	 * seeded off these token names — an iteration order that varied per run would make the same
	 * account read differently on two machines.
	 */
	public Map<String, Binding> speakableBy(KnowledgePool knower) {
		Objects.requireNonNull(knower, "knower");

		Map<String, Binding> speakable = new LinkedHashMap<>();

		for (Role role : roles) {
			if (role.knownTo(knower)) {
				speakable.put(role.token(), role.binding());
			}
		}

		return speakable;
	}

	/**
	 * Every token a teller holding {@code knower}'s knowledge can fill from this account: its
	 * speakable roles, the two the narrator fills from the dates, and the shared vocabulary.
	 *
	 * <p><b>A line reaching for anything outside this set is not drawn</b> ({@link BankedNarrator}).
	 * That is stricter than {@code TokenSubstituter}'s rule, which leaves an unknown token in place
	 * so the author can see what they mistyped, and the strictness is deliberate: an unfilled slot
	 * in a title is a debugging aid, and an unfilled slot in a book somebody is reading is a hole in
	 * the page. The cost is that a mistyped token silently costs a bank one line rather than showing
	 * itself, which is the right trade for prose and the wrong one for the substituter — hence two
	 * rules rather than one.
	 *
	 * <p><b>{@code [NAME]} is fillable only when {@link #SUBJECT} is.</b> The two are one slot
	 * written two ways. Leaving {@code [NAME]} in when the subject is withheld or was never bound
	 * would not widen the sentence — it would drop it into §2.2's random-noun fallback and have a
	 * teller who may not name the king confidently name a doorway instead. That fallback is for a
	 * title with nothing to be named after, which always needs <em>some</em> subject; a sentence
	 * has other lines to fall back to.
	 */
	public Set<String> fillableBy(KnowledgePool knower) {
		Set<String> fillable = new LinkedHashSet<>(speakableBy(knower).keySet());

		fillable.addAll(NARRATOR_TOKENS);
		fillable.addAll(STANDARD_TOKENS);

		if (!fillable.contains(SUBJECT)) {
			fillable.remove("NAME");
			fillable.remove("NO_ART_NAME");
		}

		return fillable;
	}

	@Override
	public String toString() {
		return "EventAccount[" + type + " in " + year + ", " + roles.size() + " roles, "
				+ id.display() + "]";
	}

	/**
	 * Why {@code token} is not a slot name, or empty if it is one.
	 *
	 * <p>Public, and the rule lives here, because a role name is checked twice over: once where the
	 * {@link Role} is built and once a step earlier, wherever the thing an account is assembled from
	 * is written down or read off disk. Two copies of this rule would let a name be legal in a save
	 * and illegal in the account made from it, which is a file that loads and then cannot be told.
	 */
	public static Optional<String> roleTokenProblem(String token) {
		Objects.requireNonNull(token, "token");

		if (!token.matches("[A-Z][A-Z0-9_]*")) {
			// The substituter only recognises this shape, so a role outside it would bind a slot no
			// line can ever reach.
			return Optional.of("role token '" + token + "' is not a [TOKEN] name: uppercase, digits "
					+ "and underscores, starting with a letter");
		}

		if (NARRATOR_TOKENS.contains(token) || STANDARD_TOKENS.contains(token)) {
			return Optional.of("role token [" + token + "] is already part of the shared vocabulary; "
					+ "a role that shadowed it would make one authored line mean two different things");
		}

		return Optional.empty();
	}

	/** {@code token}, or a throw saying why it is not a slot name. */
	public static String requireRoleToken(String token) {
		roleTokenProblem(token).ifPresent(problem -> {
			throw new IllegalArgumentException(problem);
		});

		return token;
	}

	/**
	 * One slot of an account: the token a line reaches it by, what goes there, and what a knower
	 * has to know before they can say it.
	 *
	 * @param requires empty for a slot anybody who knows of the event can speak, which is the
	 *     ordinary case — a gate on every role would make an unlearned knower silent rather than
	 *     vague
	 */
	public record Role(String token, Binding binding, Optional<KnowledgeFlag> requires) {
		public Role {
			requireRoleToken(token);
			Objects.requireNonNull(binding, "binding");
			Objects.requireNonNull(requires, "requires");
		}

		/** An ungated slot: everyone who knows the event happened can name this. */
		public static Role of(String token, Binding binding) {
			return new Role(token, binding, Optional.empty());
		}

		/** A slot only a knower holding {@code flag} can speak. */
		public static Role gated(String token, Binding binding, KnowledgeFlag flag) {
			return new Role(token, binding, Optional.of(Objects.requireNonNull(flag, "flag")));
		}

		public boolean knownTo(KnowledgePool knower) {
			return requires.map(knower::holds).orElse(true);
		}
	}
}
