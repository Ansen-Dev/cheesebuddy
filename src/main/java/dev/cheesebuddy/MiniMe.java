package dev.cheesebuddy;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** A small copy of your own player, drawn by the game's player renderer. */
public class MiniMe {
	// Lets the tint mixin recognise the mini me's body and leave everything else alone.
	private static EntityRenderState tintState;
	private static Model<?> tintModel;

	public static int tint(Object state, Model<?> model, int color) {
		return state == tintState && model == tintModel ? CheeseBuddy.config.type.tint : color;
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
		float middle = 0.9f; // turn around the waist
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

		if (c.cheeseTint && renderer instanceof LivingEntityRenderer<?, ?, ?> living) {
			tintState = state;
			tintModel = living.getModel();
		} else {
			tintState = null;
		}
		dispatcher.submit(state, context.levelState().cameraRenderState, 0, 0, 0, stack, context.submitNodeCollector());
	}
}
