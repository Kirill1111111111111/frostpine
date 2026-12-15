package dev.frostpine.client;

import dev.frostpine.Frostpine;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

final class Winter {
    static final int WARM = 0xffffd889, WHITE = 0xffe1f6f3, SEA = 0xff99cecc;

    static void tex(GuiGraphics g, String sprite, int x, int y, int w, int h) {
        int size = sprite.equals("panel") || sprite.equals("tree") ? 512 : 256;
        g.blit(Frostpine.id("textures/gui/" + sprite + ".png"), x,y,w,h,0,0,size,size,size,size);
    }

    static void button(GuiGraphics g, String text, int x, int y, int w, int h, boolean active) {
        tex(g,"button",x,y,w,h);
        if (!active) g.fill(x+2,y+2,x+w-2,y+h-2,0x90071a22);
        g.drawCenteredString(Minecraft.getInstance().font,text,x+w/2,y+(h-8)/2,active ? WHITE : 0xff91aaa9);
    }

    static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x+w && my >= y && my < y+h;
    }
}
