package com.dwarfcraft.sim.history;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * What the player wants done about each of §S3.2.4's three failure reasons: Reject the world, or
 * Ignore the reason and take the world it produced.
 *
 * <h2>The default is Reject, and it is a property of this record</h2>
 *
 * <p>A policy is a total function from {@link RejectReason} to {@link Response} — a reason left out
 * of the map is Reject, filled in at construction rather than answered at lookup. So
 * {@code new RejectPolicy(Map.of())} is the shipped default, a saved policy written before a fourth
 * reason existed still answers for it, and there is no path on which a reason has no answer.
 *
 * <h2>Reject is available to us because founding happens before the world opens</h2>
 *
 * <p>Discarding a world is only offerable while nobody has seen it. Our founding runs at world
 * creation, on the server thread, before any player is in the world (§A9), which is the same window
 * DF regenerates in — and the reason the toggle ports at all rather than becoming a "carry on and
 * warn" that DF's Reject never was.
 */
public record RejectPolicy(Map<RejectReason, Response> responses) {
	/** What a raised reason costs the world. */
	public enum Response {
		/** Discard the world and regenerate from the next derived attempt (§S3.2.4). */
		REJECT,

		/**
		 * Take the world as founded. History starts with fewer civilizations than the dial asked for
		 * — and it is said out loud, which is observability rather than behaviour (§S3.8).
		 */
		IGNORE
	}

	/** Every reason Reject: what a world is created with unless the player says otherwise. */
	public static final RejectPolicy DEFAULT = new RejectPolicy(Map.of());

	public RejectPolicy {
		Objects.requireNonNull(responses, "responses");

		Map<RejectReason, Response> filled = new EnumMap<>(RejectReason.class);

		for (RejectReason reason : RejectReason.values()) {
			filled.put(reason, responses.getOrDefault(reason, Response.REJECT));
		}

		responses = Collections.unmodifiableMap(filled);
	}

	/** This policy with {@code reason} answered by {@code response}. */
	public RejectPolicy with(RejectReason reason, Response response) {
		Objects.requireNonNull(reason, "reason");
		Objects.requireNonNull(response, "response");

		Map<RejectReason, Response> changed = new EnumMap<>(responses);
		changed.put(reason, response);
		return new RejectPolicy(changed);
	}

	/** The default with {@code reasons} turned to Ignore — the shape a test or a menu asks for. */
	public static RejectPolicy ignoring(RejectReason... reasons) {
		RejectPolicy policy = DEFAULT;

		for (RejectReason reason : reasons) {
			policy = policy.with(reason, Response.IGNORE);
		}

		return policy;
	}

	public Response response(RejectReason reason) {
		return responses.get(Objects.requireNonNull(reason, "reason"));
	}

	/** Whether a world that raised {@code reason} is discarded and regenerated. */
	public boolean rejects(RejectReason reason) {
		return response(reason) == Response.REJECT;
	}

	@Override
	public String toString() {
		StringBuilder text = new StringBuilder("RejectPolicy[");

		for (RejectReason reason : RejectReason.values()) {
			text.append(reason == RejectReason.values()[0] ? "" : ", ")
					.append(reason.name().toLowerCase()).append(' ')
					.append(response(reason).name().toLowerCase());
		}

		return text.append(']').toString();
	}
}
