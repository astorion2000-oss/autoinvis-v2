package com.autoinvis;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;

/** A snapshot: how many invisibility potions the player has and for how long that lasts. */
public final class PotionStats {
	/** Drinking a potion takes about 1.6 seconds. */
	private static final double DRINK_SECONDS = 1.6;

	public int hotbarCount;
	public int totalCount;
	public int firstHotbarSlot = -1;
	public boolean hasEffect;
	public boolean effectInfinite;
	public double effectRemainingSeconds;
	/** AFK time using only potions the mod can drink (hotbar). */
	public double hotbarAfkSeconds;
	/** AFK time if every potion in the inventory could be used. */
	public double totalAfkSeconds;

	public static PotionStats compute(LocalPlayer player, Config cfg) {
		PotionStats s = new PotionStats();

		MobEffectInstance effect = player.getEffect(MobEffects.INVISIBILITY);
		if (effect != null) {
			s.hasEffect = true;
			if (effect.isInfiniteDuration()) {
				s.effectInfinite = true;
			} else {
				s.effectRemainingSeconds = effect.getDuration() / 20.0;
			}
		}

		double threshold = cfg.drinkThresholdSeconds;
		double hotbarGain = 0;
		double totalGain = 0;

		Inventory inv = player.getInventory();
		for (int i = 0; i < 36; i++) {
			ItemStack stack = inv.getItem(i);
			int ticks = invisibilityDurationTicks(stack);
			if (ticks < 0) {
				continue;
			}
			int n = stack.getCount();
			double seconds = ticks > 0 ? ticks / 20.0 : cfg.fallbackPotionSeconds;
			double gain = Math.max(0, seconds - threshold + DRINK_SECONDS) * n;
			s.totalCount += n;
			totalGain += gain;
			if (i < 9) {
				s.hotbarCount += n;
				hotbarGain += gain;
				if (s.firstHotbarSlot < 0) {
					s.firstHotbarSlot = i;
				}
			}
		}

		ItemStack off = player.getOffhandItem();
		int offTicks = invisibilityDurationTicks(off);
		if (offTicks >= 0) {
			int n = off.getCount();
			double seconds = offTicks > 0 ? offTicks / 20.0 : cfg.fallbackPotionSeconds;
			s.totalCount += n;
			totalGain += Math.max(0, seconds - threshold + DRINK_SECONDS) * n;
		}

		double remaining = s.effectInfinite ? 0 : s.effectRemainingSeconds;
		s.hotbarAfkSeconds = afk(remaining, hotbarGain, s.hotbarCount > 0, threshold);
		s.totalAfkSeconds = afk(remaining, totalGain, s.totalCount > 0, threshold);
		return s;
	}

	/** If there are potions the mod drinks at "threshold" seconds left, so the effect counts at least that long. */
	private static double afk(double remaining, double gain, boolean hasPotions, double threshold) {
		if (!hasPotions) {
			return remaining;
		}
		return Math.max(remaining, threshold) + gain;
	}

	/** Length of the invisibility effect in ticks (0 if unknown), or -1 if this is not a drinkable invisibility potion. */
	public static int invisibilityDurationTicks(ItemStack stack) {
		if (stack.isEmpty() || !stack.is(Items.POTION)) {
			return -1;
		}
		PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
		if (contents == null) {
			return -1;
		}
		for (MobEffectInstance e : contents.getAllEffects()) {
			if (e.getEffect().value() == MobEffects.INVISIBILITY.value()) {
				return Math.max(e.getDuration(), 0);
			}
		}
		return -1;
	}
}
