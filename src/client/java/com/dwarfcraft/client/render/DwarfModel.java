package com.dwarfcraft.client.render;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;

/**
 * The dwarf's geometry, rebuilt from {@code assets/dwarf/Dwarf.bbmodel}.
 *
 * <p>Blockbench exports the whole thing as one flat part; the six cubes are split into separate
 * parts here because a single part cannot be animated. Cube positions and texture offsets are
 * otherwise exactly what the export produced — the model coordinate convention is vanilla's, with
 * y running downward from the top of the entity, so the ground is y = 24.
 */
public class DwarfModel extends EntityModel<LivingEntityRenderState> {
	/** Both legs and both arms rotate about the same point on their own axis. */
	private static final float LIMB_SWING_SCALE = 0.6662F;

	private final ModelPart head;
	private final ModelPart body;
	private final ModelPart rightArm;
	private final ModelPart leftArm;
	private final ModelPart rightLeg;
	private final ModelPart leftLeg;

	public DwarfModel(ModelPart root) {
		super(root);
		this.head = root.getChild("head");
		this.body = root.getChild("body");
		this.rightArm = root.getChild("right_arm");
		this.leftArm = root.getChild("left_arm");
		this.rightLeg = root.getChild("right_leg");
		this.leftLeg = root.getChild("left_leg");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		root.addOrReplaceChild("head",
				CubeListBuilder.create().texOffs(0, 0)
						.addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F),
				PartPose.offset(0.0F, 8.0F, 0.0F));

		root.addOrReplaceChild("body",
				CubeListBuilder.create().texOffs(0, 16)
						.addBox(-5.0F, 8.0F, -3.0F, 10.0F, 10.0F, 6.0F),
				PartPose.ZERO);

		root.addOrReplaceChild("right_arm",
				CubeListBuilder.create().texOffs(0, 32)
						.addBox(-4.0F, 0.0F, -2.0F, 4.0F, 11.0F, 4.0F),
				PartPose.offset(-5.0F, 9.0F, 0.0F));

		root.addOrReplaceChild("left_arm",
				CubeListBuilder.create().texOffs(32, 0)
						.addBox(0.0F, 0.0F, -2.0F, 4.0F, 11.0F, 4.0F),
				PartPose.offset(5.0F, 9.0F, 0.0F));

		root.addOrReplaceChild("right_leg",
				CubeListBuilder.create().texOffs(32, 15)
						.addBox(-2.0F, 0.0F, -2.0F, 4.0F, 6.0F, 4.0F),
				PartPose.offset(-2.0F, 18.0F, 0.0F));

		root.addOrReplaceChild("left_leg",
				CubeListBuilder.create().texOffs(16, 32)
						.addBox(-2.0F, 0.0F, -2.0F, 4.0F, 6.0F, 4.0F),
				PartPose.offset(2.0F, 18.0F, 0.0F));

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
