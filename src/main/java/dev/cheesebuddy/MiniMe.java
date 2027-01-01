package dev.cheesebuddy;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** A small copy of your own player, drawn by the game's player renderer. */
public class MiniMe {
	private static EntityRenderState chibiState;

	/** Reshapes the posed model. Runs for the body and the armour, so they stay matched. */
	public static void chibi(Object state, HumanoidModel<?> model) {
		if (state != chibiState) return;
		float head = CheeseBuddy.config.headSize;
		model.head.xScale *= head;
		model.head.yScale *= head;
		model.head.zScale *= head;
		// Y points down and the feet are at 24, so shorter parts have to move down.
		model.head.y += 10.8f;
		model.body.y += 10.8f;
		model.body.yScale *= 0.6f;
		for (ModelPart arm : new ModelPart[] {model.rightArm, model.leftArm}) {
			arm.y += 10f;
			arm.yScale *= 0.6f;
		}
		for (ModelPart leg : new ModelPart[] {model.rightLeg, model.leftLeg}) {
			leg.y += 6f;
			leg.yScale *= 0.5f;
		}
	}

	static void render(LevelRenderContext context, Buddy buddy, PoseStack stack, float t, int light, float yaw,
			float lift, float squash, float turnX, float turnY, float turnZ, boolean sleeping) {
		Minecraft client = Minecraft.getInstance();
		LocalPlayer player = client.player;
		Config c = CheeseBuddy.config;
		EntityRenderDispatcher dispatcher = client.getEntityRenderDispatcher();
		EntityRenderer<? super LivingEntity, ?> renderer = dispatcher.getRenderer(player);
		// A fresh state every frame, so changing it never affects the real player.
		if (!(renderer.createRenderState(player, t) instanceof AvatarRenderState state)) return;

		if (c.cheeseTint) state.skin = CheeseSkin.apply(state.skin, c.type);
		state.lightCoords = light;
		state.outlineColor = 0;
		state.shadowPieces.clear();
		state.nameTag = null;
		state.scoreText = null;
		state.bodyRot = -yaw * Mth.RAD_TO_DEG;
		state.yRot = 0;
		state.xRot = 0;
		state.scale = 1;
		state.walkAnimationPos = Mth.lerp(t, buddy.lastStride, buddy.stride);
		state.walkAnimationSpeed = Mth.lerp(t, buddy.lastMoving, buddy.moving);
		state.pose = net.minecraft.world.entity.Pose.STANDING;
		state.deathTime = 0;
		state.isPassenger = false;
		state.isFallFlying = false;
		state.isVisuallySwimming = false;
		state.isAutoSpinAttack = false;
		state.swimAmount = 0;
		if (!c.copySneak) state.isCrouching = false;

		if (!c.heldItems) {
			state.rightHandItemState.clear();
			state.leftHandItemState.clear();
			state.rightArmPose = HumanoidModel.ArmPose.EMPTY;
			state.leftArmPose = HumanoidModel.ArmPose.EMPTY;
		}
		if (!c.armour) {
			state.headEquipment = ItemStack.EMPTY;
			state.chestEquipment = ItemStack.EMPTY;
			state.legsEquipment = ItemStack.EMPTY;
			state.feetEquipment = ItemStack.EMPTY;
			state.headItem.clear();
			state.wornHeadType = null;
		}

		float size = c.miniSize;
		float middle = c.chibi ? 0.7f : 0.9f; // turn around the waist
		stack.scale(size, size, size);
		stack.translate(0, lift, 0);
		stack.scale(2 - squash, squash, 2 - squash);
		// Tilts are relative to the way it faces.
		stack.translate(0, sleeping ? 0.15f : middle, 0);
		stack.mulPose(Axis.YP.rotation(yaw));
		stack.mulPose(Axis.YP.rotationDegrees(turnY));
		stack.mulPose(Axis.XP.rotationDegrees(sleeping ? -90 : turnX));
		stack.mulPose(Axis.ZP.rotationDegrees(turnZ));
		stack.mulPose(Axis.YP.rotation(-yaw));
		stack.translate(0, -middle, 0);

		chibiState = c.chibi ? state : null;
		dispatcher.submit(state, context.levelState().cameraRenderState, 0, 0, 0, stack, context.submitNodeCollector());
	}
}
