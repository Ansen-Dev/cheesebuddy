package dev.cheesebuddy;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** A small copy of your own player, drawn by the game's player renderer. */
public class MiniMe {
	// Models are posed after every buddy has been submitted, so each one keeps its own settings.
	private record Rig(Config look, boolean swim, boolean working, boolean falling, boolean carrying, float time, float moving,
			boolean zombie, boolean breathing) {}

	private static final Map<Object, Rig> rigs = new IdentityHashMap<>();

	static void newFrame() {
		rigs.clear();
	}

	/** Reshapes the posed model. Runs for the body and the armour, so they stay matched. */
	public static void chibi(Object state, HumanoidModel<?> model) {
		Rig rig = rigs.get(state);
		if (rig == null) return;
		animate(model, rig);
		if (!rig.look.chibi) return;
		float head = rig.look.headSize;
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

	/** A big, fast run with flapping arms, and arms up during the idle jump. Added on top of item and attack poses. */
	private static void animate(HumanoidModel<?> model, Rig rig) {
		boolean swim = rig.swim, working = rig.working, falling = rig.falling, carrying = rig.carrying;
		float time = rig.time, moving = rig.moving;
		float energy = rig.look.bounciness, m = moving;
		if (rig.zombie) { // arms straight out, big stomping steps
			float stomp = Mth.sin(time * 0.45f) * moving;
			model.rightArm.xRot = -1.57f + Mth.sin(time * 0.2f) * 0.1f;
			model.leftArm.xRot = -1.57f - Mth.sin(time * 0.2f) * 0.1f;
			model.rightLeg.xRot = stomp;
			model.leftLeg.xRot = -stomp;
			model.head.zRot += stomp * 0.15f;
			if (rig.breathing) model.head.xRot -= 0.25f;
			return;
		}
		if (swim) {
			float stroke = time * 0.4f;
			// Big arm strokes and a quick flutter kick.
			model.rightArm.xRot = -1.6f + Mth.sin(stroke) * 1.4f;
			model.leftArm.xRot = -1.6f - Mth.sin(stroke) * 1.4f;
			model.rightArm.zRot += 0.4f;
			model.leftArm.zRot -= 0.4f;
			model.rightLeg.xRot = Mth.sin(time * 0.9f) * 0.6f;
			model.leftLeg.xRot = -Mth.sin(time * 0.9f) * 0.6f;
			model.head.xRot -= 0.5f * moving;
			return;
		}
		if (falling) { // hang on to that hat
			model.rightArm.xRot = model.leftArm.xRot = -2.8f;
			model.rightLeg.xRot = Mth.sin(time * 0.6f) * 0.7f;
			model.leftLeg.xRot = -model.rightLeg.xRot;
			return;
		}
		if (carrying) { // both arms out under the block, legs still walking
			model.rightArm.xRot = model.leftArm.xRot = -1.35f;
			if (working) model.rightArm.xRot += Mth.sin(time * 1.1f) * 0.6f;
			float walk = Mth.sin(time * 0.55f) * moving;
			model.rightLeg.xRot += walk;
			model.leftLeg.xRot -= walk;
			return;
		}
		float step = Mth.sin(time * 0.55f); // same beat as the hops
		float run = Math.min(1.5f, energy) * m;
		model.rightLeg.xRot += step * 1.3f * run;
		model.leftLeg.xRot -= step * 1.3f * run;
		model.rightArm.xRot -= step * 1.6f * run;
		model.leftArm.xRot += step * 1.6f * run;
		float flap = (0.35f + Math.abs(step) * 0.45f) * run;
		model.rightArm.zRot += flap;
		model.leftArm.zRot -= flap;
		model.head.zRot += step * 0.15f * run;
		model.head.xRot += Mth.sin(time * 1.1f) * 0.08f * run;

		float u = (time % 120) / 20;
		if (u < 1 && m < 0.2f && energy > 0) {
			float cheer = Mth.sin(Mth.PI * u);
			float wave = Mth.sin(time * 1.2f) * 0.3f * cheer;
			model.rightArm.xRot -= 2.7f * cheer;
			model.leftArm.xRot -= 2.7f * cheer;
			model.rightArm.zRot += wave;
			model.leftArm.zRot -= wave;
		}
	}

	static void render(LevelRenderContext context, Buddy buddy, AbstractClientPlayer player, PoseStack stack, float t, int light, float yaw,
			float lift, float squash, float turnX, float turnY, float turnZ, boolean sleeping) {
		Minecraft client = Minecraft.getInstance();
		Config c = buddy.look;
		EntityRenderDispatcher dispatcher = client.getEntityRenderDispatcher();
		EntityRenderer<? super LivingEntity, ?> renderer = dispatcher.getRenderer(player);
		// A fresh state every frame, so changing it never affects the real player.
		if (!(renderer.createRenderState(player, t) instanceof AvatarRenderState state)) return;

		if (c.cheeseTint || buddy.scales > 0) state.skin = CheeseSkin.apply(player.getUUID(), state.skin, c, buddy.scales);
		state.lightCoords = light;
		state.outlineColor = 0;
		state.shadowPieces.clear();
		state.nameTag = null;
		state.scoreText = null;
		state.bodyRot = -yaw * Mth.RAD_TO_DEG;
		state.yRot = 0;
		state.xRot = 0;
		state.scale = 1;
		// The normal player walk is off. animate() does the running instead.
		state.walkAnimationPos = 0;
		state.walkAnimationSpeed = 0;
		float time = buddy.age + t;
		float moving = Mth.clamp(Mth.lerp(t, buddy.lastMoving, buddy.moving), 0, 1);
		boolean swim = buddy.swimming;
		state.pose = net.minecraft.world.entity.Pose.STANDING;
		state.deathTime = 0;
		state.isPassenger = false;
		state.isFallFlying = false;
		state.isVisuallySwimming = false;
		state.isAutoSpinAttack = false;
		state.swimAmount = 0;
		if (!c.copySneak) state.isCrouching = false;

		if (!c.heldItems || buddy.scales > 0) {
			state.rightHandItemState.clear();
			state.leftHandItemState.clear();
			state.rightArmPose = HumanoidModel.ArmPose.EMPTY;
			state.leftArmPose = HumanoidModel.ArmPose.EMPTY;
		}
		if (!c.armour || buddy.scales > 0.5f) {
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
		stack.mulPose(Axis.XP.rotationDegrees(sleeping ? -90 : turnX + (swim ? 10 * moving : 14 * moving * Math.min(1, c.bounciness))));
		stack.mulPose(Axis.ZP.rotationDegrees(turnZ));
		stack.mulPose(Axis.YP.rotation(-yaw));
		stack.translate(0, -middle, 0);

		rigs.put(state, new Rig(c, swim, buddy.working, buddy.falling, buddy.carrying != null, time, moving,
				buddy.scales >= 1, buddy.breathing()));
		dispatcher.submit(state, context.levelState().cameraRenderState, 0, 0, 0, stack, context.submitNodeCollector());
	}
}
