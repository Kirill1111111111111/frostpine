package dev.frostpine.client;

import dev.frostpine.*;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

import static dev.frostpine.client.Winter.*;

public final class GiftInspectScreen extends Screen {
    private static final int GOLD = 0xfff5cc81, SNOW = 0xffe1f6f3, MUTED = 0xffafd1cd;
    private final Screen previous;
    private final int slot;
    private int left, top, viewWidth, viewHeight, right, panelWidth, tabY, rowY;
    private EditBox message, sender;
    private boolean actionsTab, editing, rewriting, rotating, inspecting, draggingTag;
    private int source = -1, shakeTicks, soundDelay, pending;
    private long lastFrame;
    private float yaw = 12, pitch = -13, zoom;
    private boolean hoveringTag;

    public GiftInspectScreen(Screen previous, int slot) {
        super(Component.literal("Новогодний подарок"));
        this.previous = previous;
        this.slot = slot;
    }

    @Override
    protected void init() {
        int w = Math.min(548, width - 12);
        int h = Math.min(298, height - 12);
        left = (width - w) / 2 + 10;
        top = (height - h) / 2 + 10;
        panelWidth = Math.max(128, (w - 32) * 2 / 5);
        viewWidth = w - panelWidth - 32;
        viewHeight = h - 20;
        right = left + viewWidth + 12;
        tabY = top + 2;
        rowY = top + (viewHeight - 149) / 2 + 18;
        message = field("Описание", rowY + 44, 64, message);
        sender = field("От кого", rowY + 81, 24, sender);
        if (editing) setInitialFocus(message);
    }

    private EditBox field(String name, int y, int limit, EditBox old) {
        EditBox field = addWidget(new EditBox(font, right, y, panelWidth, 18, Component.literal(name)));
        field.setMaxLength(limit);
        field.setTextColor(SNOW);
        if (old != null) field.setValue(old.getValue());
        field.setVisible(editing);
        return field;
    }

    private ItemStack gift() {
        return minecraft.player.getInventory().getItem(slot);
    }

    private int tagSlot() {
        for (int i = 0; i < 36; i++) {
            if (minecraft.player.getInventory().getItem(i).is(Items.NAME_TAG)) return i;
        }
        return -1;
    }

    private void edit(Label label, int index) {
        source = index;
        rewriting = label != null;
        editing = true;
        inspecting = false;
        message.setValue(rewriting ? label.message() : "");
        sender.setValue(rewriting && !label.sender().isBlank()
                ? label.sender() : minecraft.player.getGameProfile().getName());
        message.setVisible(true);
        sender.setVisible(true);
        setFocused(message);
    }

    private void finish(boolean save) {
        if (save && pending == 0) {
            Actions.gift(slot, rewriting ? 3 : 0, source, message.getValue().strip(), sender.getValue().strip());
            pending = 12;
        }
        setFocused(null);
        message.setVisible(false);
        sender.setVisible(false);
        editing = false;
        source = -1;
    }

    private void shake() {
        shakeTicks = 12;
        if (soundDelay == 0) {
            minecraft.player.playSound(SoundEvents.BUNDLE_INSERT, 0.85f, 1.13f);
            minecraft.player.playSound(SoundEvents.AMETHYST_BLOCK_HIT, 0.55f, 1.35f);
            soundDelay = 9;
        }
    }

    @Override
    public void tick() {
        if (minecraft.player == null || !minecraft.player.isAlive()) {
            minecraft.setScreen(null);
            return;
        }
        if (!gift().is(Content.item("gift"))) {
            onClose();
            return;
        }
        if (!gift().has(Content.LABEL.get())) inspecting = false;
        if (pending > 0) pending--;
        if (shakeTicks > 0) shakeTicks--;
        if (soundDelay > 0) soundDelay--;
        if (hasShiftDown() && !editing) shake();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        if (minecraft.player == null) return;
        Label label = gift().get(Content.LABEL.get());
        tex(g, "panel", left - 10, top - 10, viewWidth + panelWidth + 32, viewHeight + 20);
        g.fill(right - 7, top + 4, right - 6, top + viewHeight - 4, 0x66f9dfac);
        drawGift(g, mx, my, label);
        int half = panelWidth / 2;
        tab(g, "Бирка", right, half - 1, !actionsTab);
        tab(g, "Действия", right + half + 1, half - 1, actionsTab);
        if (actionsTab) {
            button(g, "Потрясти", right, rowY + 12, panelWidth, 22, true);
            button(g, inspecting ? "Отдалить" : "Осмотреть бирку", right, rowY + 47, panelWidth, 22, label != null);
            button(g, "Распаковать", right, rowY + 94, panelWidth, 22, pending == 0);
        } else {
            drawLabelPanel(g, mx, my, partial, label);
        }
    }

    private void tab(GuiGraphics g, String title, int x, int w, boolean active) {
        tex(g, "tab", x, tabY, w, 20);
        if (active) g.fill(x + 4, tabY + 18, x + w - 4, tabY + 19, GOLD);
        g.drawCenteredString(font, title, x + w / 2, tabY + 6, active ? GOLD : MUTED);
    }

    private void drawLabelPanel(GuiGraphics g, int mx, int my, float partial, Label label) {
        int mid = right + panelWidth / 2;
        tex(g, "slot", mid - 13, rowY, 26, 26);
        if (label != null || editing) g.renderItem(new ItemStack(Items.NAME_TAG), mid - 8, rowY + 5);
        if (editing) {
            g.drawString(font, "Описание", right, rowY + 32, GOLD);
            g.drawString(font, "От кого", right, rowY + 69, GOLD);
            message.render(g, mx, my, partial);
            sender.render(g, mx, my, partial);
            button(g, "Записать", right, rowY + 112, panelWidth / 2 - 1, 20, true);
            button(g, "Отмена", mid + 1, rowY + 112, panelWidth / 2 - 1, 20, true);
        } else if (label != null) {
            g.drawCenteredString(font, "Бирка прикреплена", mid, rowY + 34, SNOW);
            button(g, "Подписать", right, rowY + 53, panelWidth, 20, pending == 0);
            g.drawCenteredString(font, "Клик по слоту сотрёт", mid, rowY + 91, 0xffffb7a0);
            g.drawCenteredString(font, "текст и саму бирку", mid, rowY + 104, 0xffffb7a0);
        } else {
            g.drawCenteredString(font, "Слот для бирки", mid, rowY + 32, GOLD);
            int index = tagSlot();
            if (index == -1) {
                g.drawCenteredString(font, "В инвентаре", mid, rowY + 65, MUTED);
                g.drawCenteredString(font, "нет бирки", mid, rowY + 78, MUTED);
                return;
            }
            g.drawCenteredString(font, "В инвентаре", mid, rowY + 55, MUTED);
            tex(g, "slot", mid - 13, rowY + 69, 26, 26);
            ItemStack stack = minecraft.player.getInventory().getItem(index);
            if (draggingTag) {
                g.renderItem(stack, mx - 8, my - 8);
            } else {
                g.renderItem(stack, mid - 8, rowY + 74);
                g.renderItemDecorations(font, stack, mid - 8, rowY + 74);
            }
            g.drawCenteredString(font, "Перетащите бирку", mid, rowY + 105, SNOW);
            g.drawCenteredString(font, "или нажмите на неё", mid, rowY + 117, SNOW);
        }
    }

    private void drawGift(GuiGraphics g, int mx, int my, Label label) {
        long now = Util.getMillis();
        float step = Math.min(0.15f, (now - lastFrame) / 320f);
        lastFrame = now;
        zoom = Mth.clamp(zoom + (inspecting ? step : -step), 0, 1);
        float t = zoom * zoom * (3 - 2 * zoom);
        float a = yaw * (1 - t), b = pitch * (1 - t);
        int mid = left + viewWidth / 2;
        float scale = Math.min(viewWidth, viewHeight - 44) * (0.76f + t * 1.2f);
        float cx = mid + t * 3 * scale / 16;
        float cy = top + viewHeight * (0.5f + 0.17f * t) - t * scale / 16;
        boolean over = inside(mx, my, left, top + 17, viewWidth, viewHeight - 43);
        hoveringTag = label != null && over && !editing && !inspecting && hitsTag(mx, my, cx, cy, scale, a, b);
        g.enableScissor(left, top + 17, left + viewWidth, top + viewHeight - 26);
        Viewport.gift(g, gift(), cx, cy, scale, a, b, shakeTicks > 0);
        g.disableScissor();
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        if (inspecting && label != null) {
            var lines = font.split(Component.literal(label.message().isBlank() ? "Без надписи" : label.message()), viewWidth - 12);
            var from = font.split(Component.literal("От " + (label.sender().isBlank() ? "тайного дарителя" : label.sender())), viewWidth - 12);
            int y = top + 6;
            g.fill(left, top, left + viewWidth, y + (lines.size() + from.size()) * 10 + 8, 0xe0081822);
            for (var line : lines) {
                g.drawCenteredString(font, line, mid, y, SNOW);
                y += 10;
            }
            for (var line : from) {
                g.drawCenteredString(font, line, mid, y + 3, GOLD);
                y += 10;
            }
        } else {
            g.drawCenteredString(font, getTitle(), mid, top + 7, GOLD);
        }
        String hint = inspecting ? "ЛКМ  ·  Отдалить" : hoveringTag ? "ЛКМ  ·  Читать бирку" : "ЛКМ  ·  Вращать";
        g.drawCenteredString(font, hint, mid, top + viewHeight - 22, hoveringTag ? GOLD : SNOW);
        if (!editing) g.drawCenteredString(font, "Shift  ·  Потрясти", mid, top + viewHeight - 10, MUTED);
        g.pose().popPose();
    }

    // Invert the orthographic projection on the 4 x 4 name_tag plane.
    private static boolean hitsTag(double x, double y, float cx, float cy, float scale, float yaw, float pitch) {
        double a = Math.toRadians(yaw), b = Math.toRadians(pitch);
        double cosA = Math.cos(a), cosB = Math.cos(b);
        if (cosA * cosB <= 0.03) return false;
        double localX = ((x - cx) * 16 / scale + 6.65 * Math.sin(a)) / cosA;
        double z = -localX * Math.sin(a) - 6.65 * cosA;
        double localY = ((cy - y) * 16 / scale + z * Math.sin(b)) / cosB;
        return Math.abs(localX + 3) <= 2.1 && Math.abs(localY + 1) <= 2.1;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button != 0) return super.mouseClicked(x, y, button);
        int mid = right + panelWidth / 2;
        if (inside(x, y, left, top, viewWidth, viewHeight)) {
            if (inspecting || hoveringTag) inspecting = !inspecting;
            else rotating = true;
            return true;
        }
        if (editing) {
            if (inside(x, y, right, rowY + 112, panelWidth, 20)) {
                finish(x < mid);
                return true;
            }
            return super.mouseClicked(x, y, button);
        }
        if (inside(x, y, right, tabY, panelWidth, 20)) {
            actionsTab = x >= mid;
            return true;
        }
        Label label = gift().get(Content.LABEL.get());
        if (actionsTab) {
            if (inside(x, y, right, rowY + 12, panelWidth, 22)) shake();
            if (label != null && inside(x, y, right, rowY + 47, panelWidth, 22)) inspecting = !inspecting;
            if (pending == 0 && inside(x, y, right, rowY + 94, panelWidth, 22)) {
                Actions.gift(slot, 2, -1, "", "");
                pending = 20;
            }
        } else if (pending == 0) {
            if (inside(x, y, mid - 13, rowY, 26, 26)) {
                if (label != null) {
                    Actions.gift(slot, 1, -1, "", "");
                    inspecting = false;
                    pending = 12;
                } else if (tagSlot() >= 0) {
                    edit(null, tagSlot());
                }
            } else if (label != null && inside(x, y, right, rowY + 53, panelWidth, 20)) {
                edit(label, -1);
            } else if (label == null && inside(x, y, mid - 13, rowY + 69, 26, 26)) {
                source = tagSlot();
                draggingTag = source >= 0;
            }
        }
        return true;
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (button == 0 && rotating) {
            yaw = Mth.wrapDegrees(yaw - (float) dx);
            pitch = Mth.wrapDegrees(pitch - (float) dy);
            return true;
        }
        return draggingTag || super.mouseDragged(x, y, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        if (button == 0) {
            rotating = false;
            if (draggingTag) {
                draggingTag = false;
                int sx = right + panelWidth / 2 - 13;
                if ((inside(x, y, sx, rowY, 26, 26) || inside(x, y, sx, rowY + 69, 26, 26))
                        && minecraft.player.getInventory().getItem(source).is(Items.NAME_TAG)
                        && !gift().has(Content.LABEL.get())) edit(null, source);
                return true;
            }
        }
        return super.mouseReleased(x, y, button);
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (editing) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                finish(false);
                return true;
            }
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                if (message.isFocused()) setFocused(sender);
                else finish(true);
                return true;
            }
        } else if (key == GLFW.GLFW_KEY_LEFT_SHIFT || key == GLFW.GLFW_KEY_RIGHT_SHIFT) {
            shake();
            return true;
        } else if (key == GLFW.GLFW_KEY_ESCAPE && inspecting) {
            inspecting = false;
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        minecraft.setScreen(previous);
    }
}
