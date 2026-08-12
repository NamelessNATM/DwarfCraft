package com.dwarfcraft.sim.stage;

import com.dwarfcraft.sim.worklist.WorkListKey;
import com.dwarfcraft.sim.worklist.WorkListRegistry;

import java.util.List;
import java.util.Objects;

/**
 * Builds the named lists it is responsible for, for this scope, as of this year (§A4 stages 1–2).
 *
 * <p>Two instances ship: one for the entity lists and one for the actor lists, exactly as DF splits
 * them. Nothing distinguishes them but their name and their keys — the split is about ordering
 * (entities before the actors that belong to them), not about two kinds of building.
 *
 * <p>The lists are rebuilt here every year rather than assigned when a figure is minted (§A3), so a
 * figure whose actor category changed during last year's step turns up on a different list this
 * year without anything having removed them from the old one.
 */
public final class BuildListsStage implements Stage {
	private final String name;
	private final WorkListRegistry registry;
	private final List<WorkListKey<?>> keys;

	public BuildListsStage(String name, WorkListRegistry registry, List<WorkListKey<?>> keys) {
		this.name = Objects.requireNonNull(name, "name");
		this.registry = Objects.requireNonNull(registry, "registry");
		this.keys = List.copyOf(keys);
	}

	@Override
	public String name() {
		return name;
	}

	@Override
	public StagePhase phase() {
		return StagePhase.BUILD;
	}

	/**
	 * Never anything but annual, whatever else is on a cadence (§A4.3): a year whose lists were
	 * built nine years ago would step figures who have died and miss the ones born since.
	 */
	@Override
	public StageCadence cadence() {
		return StageCadence.ANNUAL;
	}

	@Override
	public void run(StageContext context) {
		context.lists().install(registry.rebuild(context.scope(), context.year(), keys));
	}

	/** The lists this stage is responsible for. */
	public List<WorkListKey<?>> keys() {
		return keys;
	}

	@Override
	public String toString() {
		return "BuildListsStage[" + name + " " + keys + "]";
	}
}
