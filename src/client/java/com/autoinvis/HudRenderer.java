package com.autoinvis;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;

import java.util.Locale;

/** Draws the small info panel and the red screen-edge warning. */
public final class HudRenderer {
	private static final Identifier WIDGET_ID = Identifier.fromNamespaceAndPath("autoinvis", "widget");
	private static final Identifier WARNING_ID = Identifier.fromNamespaceAndPath("autoinvis", "warning");

	// Dark graphite panel with one muted teal accent.
	private static final int COLOR_PANEL = 0xD0141619;
	private static final int COLOR_BORDER = 0xFF2B3036;
	private static final int COLOR_ACCENT = 0xFF5FB3B3;
	private static final int COLOR_LABEL = 0xFF8F96A0;
	private static final int COLOR_VALUE = 0xFFE8EAED;
	private static final int COLOR_OFF = 0xFF9A8F8F;

	private HudRenderer() {
	}

	public static void register() {
		HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, WIDGET_ID, HudRenderer::renderWidget);
		HudElementRegistry.attachElementAfter(VanillaHudElements.MISC_OVERLAYS, WARNING_ID, HudRenderer::renderWarning);
	}

	private static void renderWidget(GuiGraphics g, DeltaTracker tracker) {
		Config cfg = Config.get();
		PotionStats s = AutoInvisClient.stats();
		if (!cfg.hudEnabled || s == null) {
			return;
		}

		Font font = Minecraft.getInstance().font;

		boolean on = AutoInvisClient.isAutoDrinkEnabled();
		String[] labels = {"Автоинвиз", "Хотбар / всего", "Эффект", "AFK"};
		String[] values = {
				on ? "ВКЛ" : "ВЫКЛ",
				s.hotbarCount + " / " + s.totalCount,
				effectText(s),
				afkText(s)
		};
		int[] valueColors = {on ? COLOR_ACCENT : COLOR_OFF, COLOR_VALUE, COLOR_VALUE, COLOR_VALUE};

		int pad = 6;
		int gap = 16;
		int lineH = font.lineHeight + 3;

		int maxLabel = 0;
		int maxValue = 0;
		for (int i = 0; i < labels.length; i++) {
			maxLabel = Math.max(maxLabel, font.width(labels[i]));
			maxValue = Math.max(maxValue, font.width(values[i]));
		}
		int width = pad + maxLabel + gap + maxValue + pad;
		int height = pad + labels.length * lineH - 3 + pad;

		int x = cfg.hudX;
		int y = cfg.hudY;

		// panel, 1px border and a thin accent strip on the left
		g.fill(x, y, x + width, y + height, COLOR_PANEL);
		g.fill(x, y, x + width, y + 1, COLOR_BORDER);
		g.fill(x, y + height - 1, x + width, y + height, COLOR_BORDER);
		g.fill(x, y, x + 1, y + height, COLOR_BORDER);
		g.fill(x + width - 1, y, x + width, y + height, COLOR_BORDER);
		g.fill(x, y, x + 2, y + height, COLOR_ACCENT);

		for (int i = 0; i < labels.length; i++) {
			int ty = y + pad + i * lineH;
			g.drawString(font, labels[i], x + pad + 2, ty, COLOR_LABEL);
			g.drawString(font, values[i], x + width - pad - font.width(values[i]), ty, valueColors[i]);
		}
	}

	private static void renderWarning(GuiGraphics g, DeltaTracker tracker) {
		Config cfg = Config.get();
		PotionStats s = AutoInvisClient.stats();
		if (!cfg.warnEnabled || s == null || !shouldWarn(cfg, s)) {
			return;
		}

		int w = g.guiWidth();
		int h = g.guiHeight();
		// slow pulse between about 30% and 100% strength
		double pulse = 0.65 + 0.35 * Math.sin(System.currentTimeMillis() / 160.0);

		int layers = 22;
		int step = 3;
		for (int i = 0; i < layers; i++) {
			double f = 1.0 - (double) i / layers;
			int alpha = (int) (140 * f * f * pulse);
			if (alpha <= 0) {
				continue;
			}
			int color = (alpha << 24) | 0x00B01E1E;
			int a = i * step;
			int b = (i + 1) * step;
			g.fill(0, a, w, b, color);               // top
			g.fill(0, h - b, w, h - a, color);       // bottom
			g.fill(a, b, b, h - b, color);           // left
			g.fill(w - b, b, w - a, h - b, color);   // right
		}
	}

	/** Warn only when the effect is about to end and the mod is not going to drink by itself. */
	private static boolean shouldWarn(Config cfg, PotionStats s) {
		if (!s.hasEffect || s.effectInfinite) {
			return false;
		}
		if (s.effectRemainingSeconds > cfg.warnSeconds) {
			return false;
		}
		return !AutoInvisClient.isAutoDrinkEnabled() || s.hotbarCount == 0;
	}

	private static String effectText(PotionStats s) {
		if (!s.hasEffect) {
			return "нет";
		}
		if (s.effectInfinite) {
			return "∞";
		}
		return format(s.effectRemainingSeconds);
	}

	private static String afkText(PotionStats s) {
		String main = format(s.hotbarAfkSeconds);
		if (s.totalCount > s.hotbarCount) {
			return main + " (всё: " + format(s.totalAfkSeconds) + ")";
		}
		return main;
	}

	private static String format(double seconds) {
		long t = Math.max(0, Math.round(seconds));
		long h = t / 3600;
		long m = (t % 3600) / 60;
		long sec = t % 60;
		if (h > 0) {
			return String.format(Locale.ROOT, "%d:%02d:%02d", h, m, sec);
		}
		return String.format(Locale.ROOT, "%d:%02d", m, sec);
	}
}
