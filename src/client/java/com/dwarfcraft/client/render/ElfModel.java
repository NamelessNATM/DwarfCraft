package com.dwarfcraft.client.render;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;

/**
 * The elf's geometry, rebuilt from {@code assets/elf/Elf.bbmodel}.
 *
 * <p>Blockbench puts the head group's four cubes on one part and leaves body, arms and legs as loose
 * cubes on the {@code elf} part; the limbs are split into parts of their own here because a cube
 * cannot be animated without one. Cube positions, texture offsets and per-cube mirroring are
 * otherwise exactly what the export produced. Model coordinates are vanilla's, y running downward
 * from the top of the entity, so the ground is y = 24 and the hair reaches y = -10.5.
 *
 * <p><b>The hair encases the head</b> with a 0.5 margin on all six faces, front included, so the
 * face is only ever seen through the alpha-0 pixels of the hair texture. That is what fixes the
 * render type: {@link RenderTypes#entityCutout} discards fully transparent fragments rather than
 * blending them, so the discarded face pixels write no depth and the head cube behind shows through
 * at full opacity, in any draw order. Translucent would blend the hair over the face and need
 * back-to-front sorting the model cannot give it.
 */
public class ElfModel extends EntityModel<LivingEntityRenderState> {
	private static final float LIMB_SWING_SCALE = 0.6662F;

	private final ModelPart head;
	private final ModelPart body;
	private final ModelPart rightArm;
	private final ModelPart leftArm;
	private final ModelPart rightLeg;
	private final ModelPart leftLeg;

	public ElfModel(ModelPart root) {
		// Explicit rather than inherited: EntityModel's one-argument constructor happens to default
		// to this same function today, and the face showing through the hair depends on it.
		super(root, RenderTypes::entityCutout);

		ModelPart elf = root.getChild("elf");
		this.head = elf.getChild("head");
		this.body = elf.getChild("body");
		this.rightArm = elf.getChild("right_arm");
		this.leftArm = elf.getChild("left_arm");
		this.rightLeg = elf.getChild("right_leg");
		this.leftLeg = elf.getChild("left_leg");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		// The elf group's own origin. Everything below is stated relative to it, exactly as the
		// bbmodel nests it, so the numbers here can be read straight off Blockbench.
		PartDefinition elf = root.addOrReplaceChild("elf",
				CubeListBuilder.create(),
				PartPose.offset(0.0F, -2.0F, 0.0F));

		// Pivot at the neck (the bottom of the head cube), so head yaw and pitch turn the hair and
		// both ears with it.
		elf.addOrReplaceChild("head",
				CubeListBuilder.create()
						.texOffs(0, 0)
						.addBox(-3.5F, -8.0F, -3.5F, 7.0F, 8.0F, 7.0F)
						.texOffs(32, 0)
						.addBox(-4.0F, -8.5F, -4.0F, 8.0F, 9.0F, 8.0F)
						.texOffs(0, 16)
						.addBox(3.5F, -6.0F, -1.0F, 1.0F, 3.0F, 4.0F)
						.texOffs(0, 16).mirror()
						.addBox(-4.5F, -6.0F, -1.0F, 1.0F, 3.0F, 4.0F)
						.mirror(false),
				PartPose.ZERO);

		elf.addOrReplaceChild("body",
				CubeListBuilder.create().texOffs(0, 24)
						.addBox(-3.0F, 0.0F, -1.5F, 6.0F, 12.0F, 3.0F),
				PartPose.ZERO);

		elf.addOrReplaceChild("right_arm",
				CubeListBuilder.create().texOffs(20, 24).mirror()
						.addBox(-1.5F, 0.0F, -1.5F, 3.0F, 13.0F, 3.0F)
						.mirror(false),
				PartPose.offset(-4.5F, 1.0F, 0.0F));

		elf.addOrReplaceChild("left_arm",
				CubeListBuilder.create().texOffs(20, 24)
						.addBox(-1.5F, 0.0F, -1.5F, 3.0F, 13.0F, 3.0F),
				PartPose.offset(4.5F, 1.0F, 0.0F));

		elf.addOrReplaceChild("right_leg",
				CubeListBuilder.create().texOffs(44, 24).mirror()
						.addBox(-1.5F, 0.0F, -1.5F, 3.0F, 14.0F, 3.0F)
						.mirror(false),
				PartPose.offset(-1.5F, 12.0F, 0.0F));

		elf.addOrReplaceChild("left_leg",
				CubeListBuilder.create().texOffs(44, 24)
						.addBox(-1.5F, 0.0F, -1.5F, 3.0F, 14.0F, 3.0F),
				PartPose.offset(1.5F, 12.0F, 0.0F));

		return LayerDefinition.create(mesh, 64, 64);
	}

	@Override
	public void setupAnim(LivingEntityRenderState state) {
		super.setupAnim(state);

		this.head.yRot = state.yRot * Mth.DEG_TO_RAD;
		this.head.xRot = state.xRot * Mth.DEG_TO_RAD;

		float walk = state.walkAnimationPos;
		float speed = state.walkAnimationSpeed;

		this.rightArm.xRot = Mth.cos(walk * LIMB_SWING_SCALE + Mth.PI) * 2.0F * speed * 0.5F;
		this.leftArm.xRot = Mth.cos(walk * LIMB_SWING_SCALE) * 2.0F * speed * 0.5F;
		this.rightLeg.xRot = Mth.cos(walk * LIMB_SWING_SCALE) * 1.4F * speed;
		this.leftLeg.xRot = Mth.cos(walk * LIMB_SWING_SCALE + Mth.PI) * 1.4F * speed;
	}
}
