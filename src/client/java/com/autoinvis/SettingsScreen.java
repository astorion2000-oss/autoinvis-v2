package com.autoinvis;

import com.autoinvis.mixin.KeyMappingAccessor;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * Settings window. Everything is drawn by hand (no vanilla widgets):
 * dark graphite panel, one muted teal accent, switches that say ВКЛ / ВЫКЛ right on them.
 */
public class SettingsScreen extends Screen {
	private static final int COLOR_DIM = 0xA0000000;
	private static final int COLOR_PANEL = 0xF0141619;
	private static final int COLOR_BORDER = 0xFF2B3036;
	private static final int COLOR_ACCENT = 0xFF5FB3B3;
	private static final int COLOR_ACCENT_DARK_TEXT = 0xFF0E1012;
	private static final int COLOR_LABEL = 0xFF8F96A0;
	private static final int COLOR_VALUE = 0xFFE8EAED;
	private static final int COLOR_BTN = 0xFF23272D;
	private static final int COLOR_BTN_HOVER = 0xFF2E343B;
	private static final int COLOR_BTN_BORDER = 0xFF3A4048;
	private static final int COLOR_OFF_TEXT = 0xFFB0B6BE;
	private static final int COLOR_ROW_HOVER = 0x14FFFFFF;
	private static final int COLOR_NOTICE = 0xFFD9826B;

	private static final int PANEL_W = 320;
	private static final int ROW_H = 18;
	private static final int HEADER_H = 38;
	private static final int FOOTER_H = 56;
	private static final int PAD = 14;

	private enum Kind { TOGGLE, STEPPER, KEY }

	private static final class Row {
		final Kind kind;
		final String label;
		BooleanSupplier on;
		Runnable toggle;
		IntSupplier value;
		IntConsumer set;
		int min;
		int max;
		int step;
		Supplier<KeyMapping> key;

		Row(Kind kind, String label) {
			this.kind = kind;
			this.label = label;
		}
	}

	private final List<Row> rows = new ArrayList<>();
	private KeyMapping capturing = null;
	private String notice = "";

	public SettingsScreen() {
		super(Component.literal("AutoInvis"));
		Config cfg = Config.get();

		rows.add(toggle("Автопитьё сейчас", AutoInvisClient::isAutoDrinkEnabled,
				() -> AutoInvisClient.setAutoDrinkEnabled(!AutoInvisClient.isAutoDrinkEnabled())));
		rows.add(toggle("Включать при запуске игры", () -> cfg.autoDrinkOnStart,
				() -> cfg.autoDrinkOnStart = !cfg.autoDrinkOnStart));
		rows.add(toggle("Виджет на экране", () -> cfg.hudEnabled,
				() -> cfg.hudEnabled = !cfg.hudEnabled));
		rows.add(toggle("Красное предупреждение", () -> cfg.warnEnabled,
				() -> cfg.warnEnabled = !cfg.warnEnabled));
		rows.add(stepper("Пить за (сек до конца)", () -> cfg.drinkThresholdSeconds,
				v -> cfg.drinkThresholdSeconds = v, 3, 60, 1));
		rows.add(stepper("Предупреждать за (сек)", () -> cfg.warnSeconds,
				v -> cfg.warnSeconds = v, 5, 120, 5));
		rows.add(stepper("Виджет: отступ слева", () -> cfg.hudX,
				v -> cfg.hudX = v, 0, 1000, 5));
		rows.add(stepper("Виджет: отступ сверху", () -> cfg.hudY,
				v -> cfg.hudY = v, 0, 1000, 5));
		rows.add(keyRow("Клавиша автопитья", AutoInvisClient::toggleKey));
		rows.add(keyRow("Клавиша настроек", AutoInvisClient::openKey));
	}

	private static Row toggle(String label, BooleanSupplier on, Runnable toggle) {
		Row r = new Row(Kind.TOGGLE, label);
		r.on = on;
		r.toggle = toggle;
		return r;
	}

	private static Row stepper(String label, IntSupplier value, IntConsumer set, int min, int max, int step) {
		Row r = new Row(Kind.STEPPER, label);
		r.value = value;
		r.set = set;
		r.min = min;
		r.max = max;
		r.step = step;
		return r;
	}

	private static Row keyRow(String label, Supplier<KeyMapping> key) {
		Row r = new Row(Kind.KEY, label);
		r.key = key;
		return r;
	}

	// ---------- layout ----------

	private int panelH() {
		return HEADER_H + rows.size() * ROW_H + FOOTER_H;
	}

	private int px() {
		return (width - PANEL_W) / 2;
	}

	private int py() {
		return Math.max(4, (height - panelH()) / 2);
	}

	private int rowY(int i) {
		return py() + HEADER_H + i * ROW_H;
	}

	private int rightEdge() {
		return px() + PANEL_W - PAD;
	}

	private int doneX() {
		return px() + (PANEL_W - 100) / 2;
	}

	private int doneY() {
		return py() + panelH() - 28;
	}

	private static boolean inside(int mx, int my, int x, int y, int w, int h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}

	// ---------- drawing ----------

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
		g.fill(0, 0, width, height, COLOR_DIM);

		int x = px();
		int y = py();
		int h = panelH();

		box(g, x, y, PANEL_W, h, COLOR_PANEL, COLOR_BORDER);
		g.fill(x, y, x + PANEL_W, y + 2, COLOR_ACCENT);
		g.drawString(font, "AutoInvis", x + PAD, y + 13, COLOR_VALUE);
		g.drawString(font, "настройки", x + PAD + font.width("AutoInvis") + 8, y + 13, COLOR_LABEL);
		g.fill(x + PAD, y + 29, x + PANEL_W - PAD, y + 30, COLOR_BORDER);

		int textDy = (ROW_H - font.lineHeight) / 2 + 1;
		for (int i = 0; i < rows.size(); i++) {
			Row r = rows.get(i);
			int ry = rowY(i);
			if (inside(mouseX, mouseY, x + 6, ry, PANEL_W - 12, ROW_H)) {
				g.fill(x + 6, ry, x + PANEL_W - 6, ry + ROW_H, COLOR_ROW_HOVER);
			}
			g.drawString(font, r.label, x + PAD, ry + textDy, COLOR_VALUE);
			drawControl(g, r, ry, mouseX, mouseY);
		}

		int hintY = py() + panelH() - FOOTER_H + 6;
		if (capturing != null) {
			g.drawString(font, "Нажмите новую клавишу. Esc — отмена, Backspace — снять.", x + PAD, hintY, COLOR_ACCENT);
		} else if (!notice.isEmpty()) {
			g.drawString(font, notice, x + PAD, hintY, COLOR_NOTICE);
		} else {
			g.drawString(font, "Клик по клавише — задать новую. Изменения сохраняются сразу.", x + PAD, hintY, COLOR_LABEL);
		}

		boolean doneHover = inside(mouseX, mouseY, doneX(), doneY(), 100, 18);
		button(g, doneX(), doneY(), 100, 18, "Готово", doneHover, true);
	}

	private void drawControl(GuiGraphics g, Row r, int ry, int mx, int my) {
		int cy = ry + 2;
		int rx = rightEdge();
		switch (r.kind) {
			case TOGGLE -> {
				int cx = rx - 46;
				boolean on = r.on.getAsBoolean();
				boolean hover = inside(mx, my, cx, cy, 46, 14);
				if (on) {
					box(g, cx, cy, 46, 14, COLOR_ACCENT, hover ? COLOR_VALUE : COLOR_ACCENT);
					g.drawCenteredString(font, "ВКЛ", cx + 23, cy + 3, COLOR_ACCENT_DARK_TEXT);
				} else {
					box(g, cx, cy, 46, 14, hover ? COLOR_BTN_HOVER : COLOR_BTN, hover ? COLOR_VALUE : COLOR_BTN_BORDER);
					g.drawCenteredString(font, "ВЫКЛ", cx + 23, cy + 3, COLOR_OFF_TEXT);
				}
			}
			case STEPPER -> {
				int minusX = rx - 76;
				int valueX = rx - 58;
				int plusX = rx - 14;
				button(g, minusX, cy, 14, 14, "-", inside(mx, my, minusX, cy, 14, 14), false);
				box(g, valueX, cy, 40, 14, COLOR_PANEL, COLOR_BTN_BORDER);
				g.drawCenteredString(font, String.valueOf(r.value.getAsInt()), valueX + 20, cy + 3, COLOR_VALUE);
				button(g, plusX, cy, 14, 14, "+", inside(mx, my, plusX, cy, 14, 14), false);
			}
			case KEY -> {
				int cx = rx - 96;
				KeyMapping km = r.key.get();
				boolean waiting = capturing == km;
				boolean hover = inside(mx, my, cx, cy, 96, 14);
				box(g, cx, cy, 96, 14, hover ? COLOR_BTN_HOVER : COLOR_BTN, waiting ? COLOR_ACCENT : COLOR_BTN_BORDER);
				String text = waiting ? "нажмите..." : km.getTranslatedKeyMessage().getString();
				g.drawCenteredString(font, text, cx + 48, cy + 3, waiting ? COLOR_ACCENT : COLOR_VALUE);
			}
		}
	}

	private void box(GuiGraphics g, int x, int y, int w, int h, int fill, int border) {
		g.fill(x, y, x + w, y + h, border);
		g.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
	}

	private void button(GuiGraphics g, int x, int y, int w, int h, String text, boolean hover, boolean accent) {
		if (accent) {
			box(g, x, y, w, h, hover ? 0xFF74C4C4 : COLOR_ACCENT, hover ? COLOR_VALUE : COLOR_ACCENT);
			g.drawCenteredString(font, text, x + w / 2, y + (h - font.lineHeight) / 2 + 1, COLOR_ACCENT_DARK_TEXT);
		} else {
			box(g, x, y, w, h, hover ? COLOR_BTN_HOVER : COLOR_BTN, hover ? COLOR_VALUE : COLOR_BTN_BORDER);
			g.drawCenteredString(font, text, x + w / 2, y + (h - font.lineHeight) / 2 + 1, COLOR_VALUE);
		}
	}

	// ---------- input ----------

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		int mx = (int) event.x();
		int my = (int) event.y();
		int btn = event.button();

		if (capturing != null) {
			if (btn >= 2) {
				bind(capturing, InputConstants.Type.MOUSE.getOrCreate(btn));
			} else {
				capturing = null;
			}
			return true;
		}
		if (btn != 0) {
			return super.mouseClicked(event, doubleClick);
		}

		if (inside(mx, my, doneX(), doneY(), 100, 18)) {
			onClose();
			return true;
		}

		int rx = rightEdge();
		for (int i = 0; i < rows.size(); i++) {
			Row r = rows.get(i);
			int cy = rowY(i) + 2;
			switch (r.kind) {
				case TOGGLE -> {
					if (inside(mx, my, rx - 46, cy, 46, 14)) {
						r.toggle.run();
						Config.save();
						notice = "";
						return true;
					}
				}
				case STEPPER -> {
					if (inside(mx, my, rx - 76, cy, 14, 14)) {
						r.set.accept(Math.max(r.min, r.value.getAsInt() - r.step));
						Config.save();
						return true;
					}
					if (inside(mx, my, rx - 14, cy, 14, 14)) {
						r.set.accept(Math.min(r.max, r.value.getAsInt() + r.step));
						Config.save();
						return true;
					}
				}
				case KEY -> {
					if (inside(mx, my, rx - 96, cy, 96, 14)) {
						capturing = r.key.get();
						notice = "";
						return true;
					}
				}
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (capturing != null) {
			int code = event.key();
			if (code == GLFW.GLFW_KEY_ESCAPE) {
				capturing = null;
			} else if (code == GLFW.GLFW_KEY_BACKSPACE || code == GLFW.GLFW_KEY_DELETE) {
				bind(capturing, InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_UNKNOWN));
			} else {
				bind(capturing, InputConstants.Type.KEYSYM.getOrCreate(code));
			}
			return true;
		}
		return super.keyPressed(event);
	}

	private void bind(KeyMapping km, InputConstants.Key key) {
		Minecraft mc = Minecraft.getInstance();
		((KeyMappingAccessor) km).autoinvis$setKey(key);
		mc.options.save();
		KeyMapping.resetMapping();
		capturing = null;
		notice = "";

		if (key.getValue() != GLFW.GLFW_KEY_UNKNOWN) {
			String code = km.saveString();
			for (KeyMapping other : mc.options.keyMappings) {
				if (other != km && other.saveString().equals(code)) {
					notice = "Клавиша уже занята: " + Component.translatable(other.getName()).getString();
					break;
				}
			}
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		Config.save();
		super.onClose();
	}
}
