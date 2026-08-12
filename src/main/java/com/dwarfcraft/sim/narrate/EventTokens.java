package com.dwarfcraft.sim.narrate;

import com.dwarfcraft.sim.name.NameRenderer;
import com.dwarfcraft.sim.text.StandardTokens;
import com.dwarfcraft.sim.text.TextSets;
import com.dwarfcraft.sim.text.TokenSource;
import com.dwarfcraft.sim.text.WordTables;
import com.dwarfcraft.sim.title.Binding;

import net.minecraft.util.RandomSource;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * The token vocabulary of a narrated sentence: the account's own slots, its dates, and the shared
 * vocabulary underneath.
 *
 * <table>
 *   <caption>Tokens</caption>
 *   <tr><td>{@code [ACTOR]}, {@code [SITE]}, …</td><td>whatever roles the account binds</td></tr>
 *   <tr><td>{@code [YEAR]}</td><td>the year the knower believes it happened in</td></tr>
 *   <tr><td>{@code [YEARS_AGO]}</td><td>how long ago that is to them, as they are speaking</td></tr>
 *   <tr><td>everything else</td><td>{@link StandardTokens} — {@code [ADJ]}, {@code [PHRASE]}, …</td></tr>
 * </table>
 *
 * <p>Roles are asked first and the shared vocabulary second, but the two cannot actually collide:
 * {@code EventAccount.Role} refuses a token either layer already defines, so which is consulted
 * first is not load-bearing and no account can quietly redefine {@code [ADJ]}.
 *
 * <p>{@code [NAME]} is the account's {@link EventAccount#SUBJECT} role when it declares one and the
 * literal token {@code [NOUN]} when it does not — §2.2's self-referential fallback, unchanged: the
 * next substitution pass turns it into a random noun. An account whose subject is withheld by the
 * pool is built without that role and falls into the same case, so a knower who may not name the
 * king reads as prose about a noun rather than as prose with a hole in it.
 *
 * <p>Bindings render through the observer's {@link NameRenderer}, exactly as a title's do: the same
 * account narrated for a reader of another tongue is the same sentences with the names in theirs.
 */
public final class EventTokens implements TokenSource {
	private final Map<String, Binding> roles;
	private final int year;
	private final int yearsAgo;
	private final NameRenderer names;
	private final TextSets sets;
	private final StandardTokens shared;

	/**
	 * @param roles the slots this knower may speak — {@code EventAccount.speakableBy}, not every
	 *     role the account declares
	 * @param year the year narrated about; {@code yearsAgo} is how far back that is from the year
	 *     being spoken in, and is never negative
	 */
	public EventTokens(Map<String, Binding> roles, int year, int yearsAgo, NameRenderer names,
			WordTables words, TextSets sets) {
		this.roles = Map.copyOf(Objects.requireNonNull(roles, "roles"));
		this.year = year;
		this.yearsAgo = yearsAgo;
		this.names = Objects.requireNonNull(names, "names");
		this.sets = Objects.requireNonNull(sets, "sets");

		if (yearsAgo < 0) {
			throw new IllegalArgumentException("narrating " + year + " from " + (year + yearsAgo)
					+ ": nobody tells an event they believe has not happened yet");
		}

		Binding subject = this.roles.get(EventAccount.SUBJECT);
		this.shared = new StandardTokens(
				subject == null ? Binding.FALLBACK.subject(names, sets) : subject.subject(names, sets),
				Objects.requireNonNull(words, "words"), sets);
	}

	@Override
	public Optional<String> resolve(String token, RandomSource random) {
		Objects.requireNonNull(token, "token");
		Objects.requireNonNull(random, "random");

		Binding role = roles.get(token);

		if (role != null) {
			return Optional.of(role.subject(names, sets));
		}

		return switch (token) {
			case "YEAR" -> Optional.of(Integer.toString(year));
			case "YEARS_AGO" -> Optional.of(Integer.toString(yearsAgo));
			default -> shared.resolve(token, random);
		};
	}
}
