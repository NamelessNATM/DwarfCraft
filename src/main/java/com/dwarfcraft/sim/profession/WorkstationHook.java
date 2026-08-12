package com.dwarfcraft.sim.profession;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.figure.Figure;
import com.dwarfcraft.sim.figure.FigureLedgerStorage;
import com.dwarfcraft.sim.population.PopulationRegionStorage;

import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerData;
import net.minecraft.world.entity.npc.villager.VillagerProfession;

import java.util.Optional;

/**
 * The game side of §S3.2: a villager claimed a workstation, so a figure is minted.
 *
 * <p><b>What fires this.</b> {@code com.dwarfcraft.mixin.VillagerMixin}, on
 * {@link Villager#setVillagerData}, and nothing else. Vanilla assigns a profession in
 * {@code AssignProfessionFromJobSite}, which converts the villager's potential job site into a real
 * {@code JOB_SITE} memory and only then sets the data — so by the time this runs, a genuine claim
 * has the memory and the outgoing profession is still {@code none}. That ordering is what
 * {@link ProfessionChange} reads, and it is why the hook can sit on a stable public method instead
 * of inside vanilla's behaviour lambdas.
 *
 * <p><b>What cannot fire it (§S3.3).</b> Trade, combat, conversation and proximity never write
 * villager data, so they do not reach this method at all. The transitions that do reach it and are
 * not claims — levelling up from trade, a cured zombie villager recovering its old job, a
 * structure-spawned villager, a baby, a villager losing its job site — are each refused by
 * {@link ProfessionChange#isWorkstationClaim()}. Contact mints nothing.
 *
 * <p>Server thread only, and server-side only: {@code setVillagerData} also runs on the client when
 * tracked data arrives, and the client never decides anything.
 */
public final class WorkstationHook {
	private WorkstationHook() {
	}

	/**
	 * Called with the data about to be written to {@code villager}. Returns the figure if this was a
	 * claim that the simulation could resolve, and an absence in every other case — including the
	 * ordinary one where the claim is real but the resolver does not know the claimant.
	 */
	public static Optional<Figure> onVillagerDataSet(Villager villager, VillagerData incoming) {
		if (!(villager.level() instanceof ServerLevel level)) {
			return Optional.empty();
		}

		ProfessionChange change = new ProfessionChange(
				professionId(villager.getVillagerData().profession()),
				professionId(incoming.profession()),
				villager.getBrain().hasMemoryValue(MemoryModuleType.JOB_SITE),
				!villager.isBaby());

		if (!change.isWorkstationClaim()) {
			return Optional.empty();
		}

		// Guaranteed present: the claim check above is exactly the assertion that it is.
		GlobalPos workstation = villager.getBrain().getMemory(MemoryModuleType.JOB_SITE).orElseThrow();
		Identifier profession = change.taken().orElseThrow();

		Optional<ClaimantResolver.Claimant> claimant = ClaimantResolver.forLevel(level)
				.resolve(level, villager.getUUID(), workstation, profession);

		if (claimant.isEmpty()) {
			// The live bridge cannot yet name this person (see ClaimantResolver). They stay
			// statistical, which is a legal state and not a failure: nothing was debited, so the
			// headcount they are still counted in remains correct (§S3.4).
			DwarfCraft.LOGGER.debug("Workstation claim at {} by {} took {}, but no claimant resolved",
					workstation.pos(), villager.getUUID(), profession);
			return Optional.empty();
		}

		MinecraftServer server = level.getServer();
		ProfessionMint mint = new ProfessionMint(
				FigureLedgerStorage.ledger(server, PopulationRegionStorage.forServer(server)));

		Figure minted = mint.professionTaken(claimant.get().origin(), claimant.get().draft());
		DwarfCraft.LOGGER.debug("Minted {} on claiming {} at {}", minted.id().display(), profession,
				workstation.pos());
		return Optional.of(minted);
	}

	/**
	 * The profession's id, or an absence for jobless. Vanilla's {@code none} is an absence rather
	 * than a value, and so is a profession the registry cannot name — an unnamed profession is not
	 * something a figure can be recorded as having.
	 */
	private static Optional<Identifier> professionId(Holder<VillagerProfession> profession) {
		return profession.is(VillagerProfession.NONE)
				? Optional.empty()
				: profession.unwrapKey().map(ResourceKey::identifier);
	}
}
