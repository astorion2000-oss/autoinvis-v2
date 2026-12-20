package com.autoinvis.mixin;

import com.autoinvis.AutoInvisClient;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The game cancels item use as soon as the right mouse button is not held.
 * While AutoInvis is drinking we skip that cancel, so the mod never has to
 * fake a held right-click (which made the game re-use items or open chests).
 */
@Mixin(MultiPlayerGameMode.class)
public class MultiPlayerGameModeMixin {
	@Inject(method = "releaseUsingItem", at = @At("HEAD"), cancellable = true)
	private void autoinvis$keepDrinking(Player player, CallbackInfo ci) {
		if (AutoInvisClient.isDrinking()) {
			ci.cancel();
		}
	}
}
