package com.dwarfcraft.sim.figure;

import com.dwarfcraft.DwarfCraft;

import net.minecraft.server.MinecraftServer;

/**
 * Moves descent out of the figure records and into the link store, once, on the load that upgrades
 * a pre-v5 save (§5.2, §S6.5).
 *
 * <p><b>Why this is a step of its own.</b> The migration spans two files: the lineage is read by
 * {@code figures.dat}'s frozen readers and belongs in {@code relations.dat}. A codec cannot reach
 * across, and the figure ledger must not know what a link store is, so the one thing that knows
 * both is a startup step that runs after each of them is resident.
 *
 * <p><b>Idempotent, and cheap when there is nothing to do.</b> Links install by bond (§S3.5), so a
 * lineage already migrated is recognised rather than doubled, and a world saved since v5 arrives
 * with an empty salvage and pays a list probe. The year on each link is the child's birth year,
 * which is the only year the old layout could have meant.
 */
public final class DescentSalvage {
	private DescentSalvage() {
	}

	/**
	 * Installs whatever descent the figure ledger arrived carrying, and reports how many links were
	 * new. Server thread only, before anything reads a lineage.
	 */
	public static int migrate(MinecraftServer server) {
		FigureLedgerData figures = FigureLedgerStorage.figures(server);

		if (figures.salvagedDescent().isEmpty()) {
			return 0;
		}

		RelationLedger links = RelationLedgerStorage.ledger(server);
		int installed = 0;

		for (Relationship link : figures.salvagedDescent()) {
			if (links.install(link)) {
				installed++;
			}
		}

		// Only after they are all in: the field is the sole copy until the link store holds them,
		// and clearing it first would turn a crash between the two into a world with no lineages.
		figures.descentMigrated();

		DwarfCraft.LOGGER.info("Descent migrated out of the figure records: {} parent links installed "
				+ "(§5.2)", installed);
		return installed;
	}
}
