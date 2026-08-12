package com.dwarfcraft.sim.recall;

import com.dwarfcraft.sim.narrate.EventAccount;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;

/**
 * A slot name as it is read off disk.
 *
 * <p><b>Checked by the codec rather than by the record it builds.</b> The rule is the same one
 * {@link EventAccount#requireRoleToken} enforces in Java — it is that method the check is asked of
 * — but a constructor that throws mid-decode escapes the {@code DataResult} the loader is holding,
 * so the message arrives without the file that caused it. A bad token in an authored file is
 * something somebody has to go and fix, and "which file" is most of what they need.
 */
final class RoleTokens {
	static final Codec<String> CODEC = Codec.STRING.validate(RoleTokens::legal);

	private RoleTokens() {
	}

	private static DataResult<String> legal(String token) {
		return EventAccount.roleTokenProblem(token)
				.map(problem -> DataResult.<String>error(() -> problem))
				.orElseGet(() -> DataResult.success(token));
	}
}
