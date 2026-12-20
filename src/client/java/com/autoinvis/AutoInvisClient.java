package com.autoinvis;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import org.lwjgl.glfw.GLFW;

/**
 * Client-side only. When the invisibility effect is about to run out, drinks a regular
 * invisibility potion from the hotbar and returns to the previously selected slot.
 * It does NOT move the player, rotate the camera, click in inventories or run commands.
 */
public class AutoInvisClient implements ClientModInitializer {

	/** Give up on a single drinking attempt after this many ticks. */
	private static final int DRINK_TIMEOUT_TICKS = 80;
	/** Pause after a drink before checking again (covers server lag on the effect update). */
	private static final int COOLDOWN_TICKS = 100;
	/** How often to warn that there is no potion in the hotbar. */
	private static final int NO_POTION_WARN_TICKS = 200;

	private static KeyMapping toggleKey;
	private static KeyMapping openKey;

	/** True while drinking; read by the mixin that stops the game from cancelling the drink. */
	private static volatile boolean drinkingFlag = false;
	private static volatile boolean autoDrinkEnabled = true;
	private static volatile PotionStats latest = null;

	private boolean drinking = false;
	private int drinkTicks = 0;
	private int cooldown = 0;
	private int warnCooldown = 0;
	private int previousSlot = -1;

	public static boolean isDrinking() {
		return drinkingFlag;
	}

	public static boolean isAutoDrinkEnabled() {
		return autoDrinkEnabled;
	}

	public static void setAutoDrinkEnabled(boolean value) {
		autoDrinkEnabled = value;
	}

	public static PotionStats stats() {
		return latest;
	}

	public static KeyMapping toggleKey() {
		return toggleKey;
	}

	public static KeyMapping openKey() {
		return openKey;
	}

	@Override
	public void onInitializeClient() {
		Config.load();
		autoDrinkEnabled = Config.get().autoDrinkOnStart;

		toggleKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
				"key.autoinvis.toggle",
				InputConstants.Type.KEYSYM,
				GLFW.GLFW_KEY_K,
				KeyMapping.Category.MISC
		));
		openKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
				"key.autoinvis.open",
				InputConstants.Type.KEYSYM,
				GLFW.GLFW_KEY_RIGHT_SHIFT,
				KeyMapping.Category.MISC
		));
		ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
		HudRenderer.register();
	}

	private void onTick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null || mc.gameMode == null) {
			resetState();
			latest = null;
			return;
		}

		Config cfg = Config.get();
		PotionStats stats = PotionStats.compute(player, cfg);
		latest = stats;

		while (openKey.consumeClick()) {
			if (mc.screen == null) {
				mc.setScreen(new SettingsScreen());
			}
		}

		while (toggleKey.consumeClick()) {
			autoDrinkEnabled = !autoDrinkEnabled;
			player.displayClientMessage(
					Component.literal("AutoInvis: " + (autoDrinkEnabled ? "ВКЛ" : "ВЫКЛ")), true);
			if (!autoDrinkEnabled && drinking) {
				finishDrinking(player);
			}
		}

		if (!autoDrinkEnabled) {
			return;
		}

		// Any open screen (inventory, chat, menu): do not interfere.
		if (mc.screen != null) {
			if (drinking) {
				finishDrinking(player);
			}
			return;
		}

		if (drinking) {
			drinkTicks++;
			if (player.isUsingItem() && drinkTicks < DRINK_TIMEOUT_TICKS) {
				return; // still drinking; the mixin stops the game from cancelling it
			}
			if (!player.isUsingItem() && drinkTicks <= 2) {
				return; // the use may not have registered yet
			}
			finishDrinking(player);
			return;
		}

		if (cooldown > 0) {
			cooldown--;
			return;
		}
		if (warnCooldown > 0) {
			warnCooldown--;
		}

		// The player is busy with something else (eating, blocking, etc.)
		if (player.isUsingItem()) {
			return;
		}

		if (stats.hasEffect) {
			if (stats.effectInfinite || stats.effectRemainingSeconds > cfg.drinkThresholdSeconds) {
				return;
			}
		}

		int slot = stats.firstHotbarSlot;
		if (slot < 0) {
			if (warnCooldown == 0) {
				player.displayClientMessage(
						Component.literal("AutoInvis: нет зелья невидимости в хотбаре"), true);
				warnCooldown = NO_POTION_WARN_TICKS;
			}
			return;
		}

		Inventory inventory = player.getInventory();
		previousSlot = inventory.getSelectedSlot();
		inventory.setSelectedSlot(slot);
		mc.gameMode.useItem(player, InteractionHand.MAIN_HAND);
		drinking = true;
		drinkingFlag = true;
		drinkTicks = 0;
	}

	private void finishDrinking(LocalPlayer player) {
		drinkingFlag = false;
		if (previousSlot >= 0 && previousSlot <= 8) {
			player.getInventory().setSelectedSlot(previousSlot);
		}
		previousSlot = -1;
		drinking = false;
		drinkTicks = 0;
		cooldown = COOLDOWN_TICKS;
	}

	private void resetState() {
		drinkingFlag = false;
		drinking = false;
		drinkTicks = 0;
		previousSlot = -1;
		cooldown = 0;
	}
}
