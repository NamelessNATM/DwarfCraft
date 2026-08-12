package com.dwarfcraft.mixin;

import net.minecraft.resources.Identifier;
import net.minecraft.world.level.storage.SavedDataStorage;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.nio.file.Path;

/**
 * Exposes where a {@link SavedDataStorage} keeps a given saved-data file, so
 * {@link com.dwarfcraft.sim.save.SaveIntegrity} can tell "this world has never had one" apart from
 * "this world has one and it did not load". If this silently stops applying, the build fails at the
 * call site rather than at runtime — it is an invoker, not an injection, so there is nothing to
 * silently not apply.
 *
 * <p>An {@code @Invoker} rather than an {@code @Inject} on purpose (mixins.md's second question):
 * nothing about vanilla's behaviour changes here, and the layout of the data folder stays vanilla's
 * business rather than being restated as {@code "dimensions/" + ns + "/…/data"} in our code, which
 * would quietly disagree with it the next time Mojang moves the folder.
 */
@Mixin(SavedDataStorage.class)
public interface SavedDataStorageAccessor {
	@Invoker("getDataFile")
	Path dwarfcraft$dataFile(Identifier id);
}
