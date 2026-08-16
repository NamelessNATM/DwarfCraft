package com.dwarfcraft.client.render;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.entity.ElfEntity;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;

public class ElfRenderer extends MobRenderer<ElfEntity, LivingEntityRenderState, ElfModel> {
	private static final Identifier TEXTURE = DwarfCraft.id("textures/entity/elf.png");

	public ElfRenderer(EntityRendererProvider.Context context) {
		super(context, new ElfModel(context.bakeLayer(ModModelLayers.ELF)), 0.4F);
	}

	@Override
	public LivingEntityRenderState createRenderState() {
		return new LivingEntityRenderState();
	}

	@Override
	public Identifier getTextureLocation(LivingEntityRenderState state) {
		return TEXTURE;
	}
}
