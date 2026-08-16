package com.dwarfcraft.registry;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.entity.DwarfEntity;
import com.dwarfcraft.entity.ElfEntity;
import com.dwarfcraft.entity.GoblinEntity;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

/**
 * Single entry point for entity type registration. Called from {@link com.dwarfcraft.DwarfCraft}.
 */
public final class ModEntities {
	private static final Identifier DWARF_ID = DwarfCraft.id("dwarf");
	private static final Identifier ELF_ID = DwarfCraft.id("elf");
	private static final Identifier GOBLIN_ID = DwarfCraft.id("goblin");

	/**
	 * The dwarf body (§ model only, for now).
	 *
	 * <p>Sized to the model rather than to a vanilla mob: the geometry runs from the ground to 24
	 * units, so the collision box is 1.5 blocks tall. Not on any spawn list — summoned by command
	 * until the sim owns who exists and where.
	 */
	public static final EntityType<DwarfEntity> DWARF = Registry.register(
			BuiltInRegistries.ENTITY_TYPE,
			DWARF_ID,
			EntityType.Builder.of(DwarfEntity::new, MobCategory.CREATURE)
					.sized(0.6F, 1.5F)
					.eyeHeight(1.3F)
					.clientTrackingRange(8)
					.build(ResourceKey.create(Registries.ENTITY_TYPE, DWARF_ID)));

	/**
	 * The elf body (§ model only, for now).
	 *
	 * <p>Sized to the model like the dwarf: the geometry runs from the ground to 34 units, so the
	 * collision box is 2.15 blocks tall. Not on any spawn list.
	 */
	public static final EntityType<ElfEntity> ELF = Registry.register(
			BuiltInRegistries.ENTITY_TYPE,
			ELF_ID,
			EntityType.Builder.of(ElfEntity::new, MobCategory.CREATURE)
					.sized(0.6F, 2.15F)
					.eyeHeight(1.9F)
					.clientTrackingRange(8)
					.build(ResourceKey.create(Registries.ENTITY_TYPE, ELF_ID)));

	/**
	 * The goblin body (§ model only, for now).
	 *
	 * <p>Sized to the model like the others: the geometry runs from the ground to 20 units, so the
	 * collision box is 1.25 blocks tall — shorter than the dwarf, and a declared departure from DF's
	 * roughly human-sized goblins rather than an oversight. Not on any spawn list.
	 */
	public static final EntityType<GoblinEntity> GOBLIN = Registry.register(
			BuiltInRegistries.ENTITY_TYPE,
			GOBLIN_ID,
			EntityType.Builder.of(GoblinEntity::new, MobCategory.CREATURE)
					.sized(0.6F, 1.25F)
					.eyeHeight(1.05F)
					.clientTrackingRange(8)
					.build(ResourceKey.create(Registries.ENTITY_TYPE, GOBLIN_ID)));

	private ModEntities() {
	}

	public static void init() {
		FabricDefaultAttributeRegistry.register(DWARF, DwarfEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(ELF, ElfEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(GOBLIN, GoblinEntity.createAttributes());
	}
}
