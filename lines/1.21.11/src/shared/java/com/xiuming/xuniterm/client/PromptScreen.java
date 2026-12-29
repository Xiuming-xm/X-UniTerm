package com.xiuming.xuniterm.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class PromptScreen extends Screen {
    public interface Callback {
        void onConfirm(Screen self, String value);
    }

    private final Screen parent;
    private final String hint;
    private final String initial;
    private final boolean numeric;
    private final int min;
    private final int max;
    private final boolean showInput;
    private final Callback callback;
    private EditBox box;

    public PromptScreen(Screen parent, String title, String hint, String initial,
                        boolean numeric, int min, int max, boolean showInput, Callback callback) {
        super(Component.literal(title == null ? "" : title));
        this.parent = parent;
        this.hint = hint == null ? "" : hint;
        this.initial = initial == null ? "" : initial;
        this.numeric = numeric;
        this.min = min;
        this.max = max;
        this.showInput = showInput;
        this.callback = callback;
    }

    @Override
    protected void init() {
        final int w = 240;
        final int x = (this.width - w) / 2;
        final int y = this.height / 2 - 50;
        if (showInput) {
            box = new EditBox(this.font, x, y + 28, w, 20, Component.literal(hint));
            box.setMaxLength(numeric ? 9 : 80);
            box.setBordered(true);
            if (numeric) box.setFilter(s -> s.matches("\\d*"));
            box.setValue(initial);
            addRenderableWidget(box);
            this.setFocused(box);
            box.setFocused(true);
        }
        addRenderableWidget(Button.builder(Component.translatable("xuniterm.ui.ok"), b -> confirm())
                .bounds(x, y + 58, 116, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("xuniterm.ui.cancel"), b -> onClose())
                .bounds(x + 124, y + 58, 116, 20).build());
    }

    private void confirm() {
        if (!showInput) {
            onClose();
            if (callback != null) callback.onConfirm(this, "");
            return;
        }
        if (box == null) return;
        final String raw = box.getValue() == null ? "" : box.getValue().trim();
        if (numeric) {
            try {
                final int n = Integer.parseInt(raw);
                if (n < min || n > max) {
                    if (this.minecraft != null && this.minecraft.player != null) {
                        this.minecraft.player.displayClientMessage(Component.translatable("xuniterm.ui.prompt.invalid",
                                Component.literal(String.valueOf(min)), Component.literal(String.valueOf(max))), false);
                    }
                    return;
                }
                onClose();
                if (callback != null) callback.onConfirm(this, String.valueOf(n));
            } catch (NumberFormatException e) {
                if (this.minecraft != null && this.minecraft.player != null) {
                    this.minecraft.player.displayClientMessage(Component.translatable("xuniterm.ui.prompt.invalid",
                            Component.literal(String.valueOf(min)), Component.literal(String.valueOf(max))), false);
                }
            }
        } else {
            onClose();
            if (callback != null) callback.onConfirm(this, raw);
        }
    }

    @Override
    public void render(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        gg.fill(0, 0, this.width, this.height, 0xB0101010);
        gg.fill(this.width / 2 - 140, this.height / 2 - 66, this.width / 2 + 140, this.height / 2 + 44, 0xF81C1E2C);

        super.render(gg, mouseX, mouseY, partialTick);
        gg.drawCenteredString(this.font, this.title, this.width / 2, this.height / 2 - 54, 0xFFFFD45C);
        if (!hint.isEmpty()) {
            gg.drawCenteredString(this.font, this.font.plainSubstrByWidth(hint, 260), this.width / 2, this.height / 2 - 34, 0xFFC8C8D8);
        }
    }

    @Override
    public void onClose() {
        final Minecraft mc = Minecraft.getInstance();
        mc.setScreen(parent);
    }
}
