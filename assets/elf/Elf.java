// Made with Blockbench 5.1.6
// Exported for Minecraft version 1.17 or later with Mojang mappings
// Paste this class into your mod and generate all required imports


public class Elf<T extends Entity> extends EntityModel<T> {
	// This layer location should be baked with EntityRendererProvider.Context in the entity renderer and passed into this model's constructor
	public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(new ResourceLocation("modid", "elf"), "main");
	private final ModelPart elf;
	private final ModelPart head;

	public Elf(ModelPart root) {
		this.elf = root.getChild("elf");
		this.head = this.elf.getChild("head");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition meshdefinition = new MeshDefinition();
		PartDefinition partdefinition = meshdefinition.getRoot();

		PartDefinition elf = partdefinition.addOrReplaceChild("elf", CubeListBuilder.create().texOffs(0, 24).addBox(-3.0F, 0.0F, -1.5F, 6.0F, 12.0F, 3.0F, new CubeDeformation(0.0F))
		.texOffs(20, 24).addBox(3.0F, 1.0F, -1.5F, 3.0F, 13.0F, 3.0F, new CubeDeformation(0.0F))
		.texOffs(20, 24).mirror().addBox(-6.0F, 1.0F, -1.5F, 3.0F, 13.0F, 3.0F, new CubeDeformation(0.0F)).mirror(false)
		.texOffs(44, 24).addBox(0.0F, 12.0F, -1.5F, 3.0F, 14.0F, 3.0F, new CubeDeformation(0.0F))
		.texOffs(44, 24).mirror().addBox(-3.0F, 12.0F, -1.5F, 3.0F, 14.0F, 3.0F, new CubeDeformation(0.0F)).mirror(false), PartPose.offset(0.0F, -2.0F, 0.0F));

		PartDefinition head = elf.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 0).addBox(-3.5F, -8.0F, -3.5F, 7.0F, 8.0F, 7.0F, new CubeDeformation(0.0F))
		.texOffs(32, 0).addBox(-4.0F, -8.5F, -4.0F, 8.0F, 9.0F, 8.0F, new CubeDeformation(0.0F))
		.texOffs(0, 16).addBox(3.5F, -6.0F, -1.0F, 1.0F, 3.0F, 4.0F, new CubeDeformation(0.0F))
		.texOffs(0, 16).mirror().addBox(-4.5F, -6.0F, -1.0F, 1.0F, 3.0F, 4.0F, new CubeDeformation(0.0F)).mirror(false), PartPose.offset(0.0F, 0.0F, 0.0F));

		return LayerDefinition.create(meshdefinition, 64, 64);
	}

	@Override
	public void setupAnim(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {

	}

	@Override
	public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red, float green, float blue, float alpha) {
		elf.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
	}
}