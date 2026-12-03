package com.zyon.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/** Tela para arrastar os blocos do HUD com o dedo/mouse. */
public final class ZyonHudEditor extends Screen {
    private static final String[] NAMES = {"Info / modulos", "Achados / contadores", "Teclas"};
    private static final int[] BW = {120, 140, 64};
    private static final int[] BH = {80, 56, 62};
    private static final int[] COLORS = {0xFF7C5CFF, 0xFF34D399, 0xFFF97316};

    private int active = -1;
    private int grabX, grabY;

    public ZyonHudEditor() { super(Text.literal("Editar HUD")); }

    private int posX(int i) {
        DiscoverySettings s = ZyonClient.SETTINGS;
        if (i == 0) return s.hudLX;
        if (i == 1) return (s.hudRX < 0 ? width - 4 : s.hudRX) - BW[1];
        return s.hudKX < 0 ? width - 66 : s.hudKX;
    }

    private int posY(int i) {
        DiscoverySettings s = ZyonClient.SETTINGS;
        if (i == 0) return s.hudLY;
        if (i == 1) return s.hudRY;
        return s.hudKY < 0 ? height - 72 : s.hudKY;
    }

    private void setPos(int i, int x, int y) {
        DiscoverySettings s = ZyonClient.SETTINGS;
        x = Math.max(0, Math.min(width - BW[i], x));
        y = Math.max(0, Math.min(height - BH[i], y));
        if (i == 0) {
            s.hudLX = x;
            s.hudLY = y;
        } else if (i == 1) {
            s.hudRX = x + BW[1];
            s.hudRY = y;
        } else {
            s.hudKX = x;
            s.hudKY = y;
        }
    }

    @Override
    protected void init() {
        addDrawableChild(ButtonWidget.builder(Text.literal("Voltar"),
                b -> MinecraftClient.getInstance().setScreen(new ZyonScreen()))
                .dimensions(width / 2 - 85, height - 28, 80, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Padrao"), b -> {
            DiscoverySettings s = ZyonClient.SETTINGS;
            s.hudLX = 4;
            s.hudLY = 4;
            s.hudRX = -1;
            s.hudRY = 4;
            s.hudKX = -1;
            s.hudKY = -1;
        }).dimensions(width / 2 + 5, height - 28, 80, 20).build());
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        boolean down = MinecraftClient.getInstance().mouse.wasLeftButtonClicked();
        if (down) {
            if (active < 0) {
                for (int i = 2; i >= 0; i--) {
                    int x = posX(i), y = posY(i);
                    if (mouseX >= x && mouseX < x + BW[i] && mouseY >= y && mouseY < y + BH[i]) {
                        active = i;
                        grabX = mouseX - x;
                        grabY = mouseY - y;
                        break;
                    }
                }
            } else {
                setPos(active, mouseX - grabX, mouseY - grabY);
            }
        } else if (active >= 0) {
            active = -1;
            ZyonData.saveSettings("current");
        }

        for (int i = 0; i < 3; i++) {
            int x = posX(i), y = posY(i);
            int c = COLORS[i];
            ctx.fill(x, y, x + BW[i], y + BH[i], (c & 0x00FFFFFF) | 0x66000000);
            ctx.fill(x, y, x + BW[i], y + 1, c);
            ctx.fill(x, y + BH[i] - 1, x + BW[i], y + BH[i], c);
            ctx.fill(x, y, x + 1, y + BH[i], c);
            ctx.fill(x + BW[i] - 1, y, x + BW[i], y + BH[i], c);
            ctx.drawText(textRenderer, NAMES[i], x + 4, y + 4, 0xFFFFFFFF, true);
        }
        String hint = "Arraste os blocos para onde quiser";
        ctx.drawText(textRenderer, hint, width / 2 - textRenderer.getWidth(hint) / 2, 8, 0xFFE6E9F2, true);
    }

    @Override
    public boolean shouldPause() { return false; }
}
