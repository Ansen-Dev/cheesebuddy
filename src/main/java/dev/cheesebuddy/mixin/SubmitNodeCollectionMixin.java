package dev.cheesebuddy.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.cheesebuddy.MiniMe;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(SubmitNodeCollection.class)
abstract class SubmitNodeCollectionMixin {
	// The third int argument of submitModel is the colour the model is multiplied by.
	@ModifyVariable(method = "submitModel", at = @At("HEAD"), ordinal = 2, argsOnly = true)
	private int cheesebuddy$tint(int color, @Local(argsOnly = true) Model<?> model, @Local(argsOnly = true) Object state) {
		return MiniMe.tint(state, model, color);
	}
}
