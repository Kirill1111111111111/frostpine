package dev.frostpine.client;

import java.util.*;
import dev.frostpine.*;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import static dev.frostpine.client.Winter.*;

public final class TreeMenuScreen extends AbstractContainerScreen<TreeMenu> {
    private final Inventory inventory;
    private int left, top, w, h, split, mid, selected = -1;
    private boolean rotating;
    private float drawer, yaw = 12, pitch = -9;
    private long last;
    private TreeDecorate3DScreen editor;

    public TreeMenuScreen(TreeMenu menu, Inventory inventory, Component title) {
        super(menu,inventory,title);
        this.inventory = inventory;
    }

    @Override protected void init() {
        imageWidth = w = Math.min(width-8,568);
        imageHeight = h = Math.min(height-8,320);
        super.init();
        left = leftPos;
        top = topPos;
        split = left + w - Math.max(132,w*2/5);
        mid = (split + left + w)/2;
        last = Util.getMillis();
        if (editor != null) editor.init(minecraft,width,height);
    }

    private FestivalEntity tree() {
        return minecraft.level.getBlockEntity(menu.pos) instanceof FestivalEntity fir && fir.stage() >= 0 ? fir : null;
    }

    private ItemStack at(int slot) {
        var fir = tree();
        if (fir == null) return ItemStack.EMPTY;
        var trim = fir.trim();
        return slot < trim.getSlots() ? trim.getStackInSlot(slot) : ItemStack.EMPTY;
    }

    private int sx(int i) {
        if (i >= Trim.BRANCHES) return mid-50+(i-Trim.BRANCHES)*20;
        if (i == 0) return mid;
        return mid + (i%2 == 1 ? -1 : 1)*(19 + (i-1)/2*10);
    }

    private int sy(int i) {
        if (i >= Trim.BRANCHES) return top+h-47;
        return top+31+(i+1)/2*(h-107)/4;
    }

    private int findSlot(double x, double y) {
        for (int i=0;i<Trim.SLOTS;i++) if (inside(x,y,sx(i)-9,sy(i)-9,18,18)) return i;
        return -1;
    }

    @Override protected void renderBg(GuiGraphics g,float tick,int mx,int my) {
        tex(g,"panel",left,top,w,h);
        g.fill(split,top+14,split+1,top+h-14,0x55ffe1ab);
    }

    @Override public void render(GuiGraphics g, int mx, int my, float tick) {
        var tree = tree();
        if (tree == null) return;
        if (editor != null) {
            editor.render(g,mx,my,tick);
            return;
        }
        renderBackground(g,mx,my,tick);
        int cx = (left+split)/2;
        int height = TreeRules.height(tree.stage());
        float pixels = Math.min((h-65f)/(height+4), (split-left-12f)/32f);
        g.enableScissor(left+6,top+18,split-1,top+h-19);
        Viewport.draw(g,tree,cx,top+h*.5f+3,pixels*16,yaw,pitch,height*.5f);
        g.disableScissor();
        g.drawCenteredString(font,"Новогодняя ёлка",cx,top+10,WARM);
        g.drawCenteredString(font,"ЛКМ  ·  Вращать",cx,top+h-18,SEA);
        g.drawCenteredString(font,"Украшения",mid,top+10,WARM);
        tex(g,"tree",mid-55,top+22,110,h-83);
        drawStrings(g,tree);
        int hover = findSlot(mx,my);
        for (int i=0;i<Trim.SLOTS;i++) {
            int x=sx(i), y=sy(i);
            tex(g,"slot",x-10,y-10,20,20);
            if (i==hover) g.fill(x-8,y-8,x+8,y+8,0x66ffe1ad);
            var stack=at(i);
            if (!stack.isEmpty()) g.renderItem(stack,x-8,y-8);
            else if (i==0) g.drawCenteredString(font,"★",x,y-4,WARM);
        }
        int level=tree.treeLevel();
        g.drawCenteredString(font,"Уровень " + level,mid,top+h-31,WARM);
        g.drawCenteredString(font,String.format(Locale.ROOT,"Подарок  %.2f%%",TreeRules.chance(level)*100),mid,top+h-18,WHITE);
        drawInventory(g,mx,my);
        if (selected >= 0) {
            g.pose().pushPose();
            g.pose().translate(0,0,540);
            g.renderItem(inventory.getItem(selected),mx-8,my-8);
            g.pose().popPose();
        } else if (hover >= 0 && !overDrawer(mx,my)) {
            if (!at(hover).isEmpty()) g.renderTooltip(font,at(hover),mx,my);
            else g.renderTooltip(font,Component.literal(hover==0 ? "Верхушка" : hover<Trim.BRANCHES ? "Игрушка" : "Нить"),mx,my);
        }
    }

    private void drawStrings(GuiGraphics g, FestivalEntity tree) {
        for (int i=Trim.BRANCHES;i<Trim.SLOTS;i++) {
            ItemStack s=at(i);
            if (s.isEmpty()) continue;
            int j=0, px=0, py=0;
            for (Vec3 p : Trim.trace(4,s.getOrDefault(Content.PATH.get(),List.of()))) {
                int x=mid+(int)(p.x*3.2), y=top+26+(int)((46-p.y)*(h-93)/46);
                int color=0xff000000 | Trim.color(s,tree.getLevel().getGameTime(),j);
                if (j>0) {
                    int steps=Math.max(1,Math.max(Math.abs(x-px),Math.abs(y-py)));
                    for(int k=1;k<steps;k++) {
                        int a=px+(x-px)*k/steps,b=py+(y-py)*k/steps;
                        g.fill(a,b,a+2,b+2,color);
                    }
                }
                g.fill(x-2,y-2,x+2,y+(Trim.name(s).equals("rain") ? 10 : 2),color);
                px=x; py=y; j++;
            }
        }
    }

    private int drawerX() { return left+Math.round(180*(drawer-1)); }
    private int drawerY() { return top+h/2-55; }
    private boolean overDrawer(double x, double y) {
        return x>=left && inside(x,y,drawerX(),drawerY(),198,110);
    }

    private int inventoryIndex(double x,double y) {
        int dx=(int)x-drawerX()-9, dy=(int)y-drawerY()-23;
        if (x<left || dx<0 || dx>=162 || dy<0 || dy>=72 || drawer<.95) return -1;
        return (dx/18 + (dy/18+1)*9)%36;
    }

    private void drawInventory(GuiGraphics g,int mx,int my) {
        long now=Util.getMillis();
        boolean open=overDrawer(mx,my);
        float delta=Math.clamp((now-last)/160f,0f,.25f);
        last=now;
        drawer=Math.clamp(drawer+(open ? delta : -delta),0f,1f);
        int x=drawerX(),y=drawerY();
        g.pose().pushPose();
        g.pose().translate(0,0,335);
        g.enableScissor(left,y,left+202,y+112);
        button(g,"|||",x+179,y+32,19,44,true);
        if (drawer>0) {
            tex(g,"panel",x,y,180,110);
            g.drawCenteredString(font,"Инвентарь",x+90,y+10,WARM);
            for(int n=0;n<36;n++) {
                int a=x+9+n%9*18, b=y+23+n/9*18;
                tex(g,"slot",a,b,18,18);
                ItemStack stack=inventory.getItem((n+9)%36);
                g.renderItem(stack,a+1,b+1);
                g.renderItemDecorations(font,stack,a+1,b+1);
            }
        }
        g.disableScissor();
        g.pose().popPose();
        int idx=inventoryIndex(mx,my);
        if(idx>=0 && selected<0 && !inventory.getItem(idx).isEmpty()) {
            g.pose().pushPose();
            g.pose().translate(0,0,350);
            g.renderTooltip(font,inventory.getItem(idx),mx,my);
            g.pose().popPose();
        }
    }

    @Override public boolean mouseClicked(double x,double y,int button) {
        if (tree()==null) return true;
        if (editor!=null) return editor.mouseClicked(x,y,button);
        if (button==1 && selected>=0) { selected=-1; return true; }
        int idx=inventoryIndex(x,y);
        if (idx>=0) {
            var stack=inventory.getItem(idx);
            String kind=Trim.name(stack);
            if (Trim.flexible(kind)) {
                for (int i=Trim.BRANCHES;i<Trim.SLOTS;i++) if(at(i).isEmpty()) {
                    startEditor(idx, i, stack);

                    return true;
                }
                inventory.player.displayClientMessage(Component.literal("Снимите одну из шести нитей"),true);
            } else if (Trim.ornament(kind)) selected=idx;
            return true;
        }
        if (overDrawer(x,y)) return true;
        int target=findSlot(x,y);
        if (target>=0) {
            if (selected<0 && !at(target).isEmpty()) Actions.trim(menu,-1,target,0,List.of(),List.of());
            else place(target);
        } else if (x<split) rotating=true;
        return true;
    }

    void startEditor(int idx, int dest, ItemStack stack) {
        editor=new TreeDecorate3DScreen(menu,tree(),idx,dest,stack.copyWithCount(1),()->editor=null);
        editor.init(minecraft,width,height);
        drawer=0;
        selected=-1;
    }

    private void place(int target) {
        if (selected<0 || target<0 || target>=Trim.BRANCHES || !at(target).isEmpty()) return;
        if (Trim.name(inventory.getItem(selected)).equals("star") != (target==0)) return;
        Actions.trim(menu,selected,target,0,List.of(),List.of());
        selected=-1;
    }

    @Override public boolean mouseReleased(double x,double y,int button) {
        if (editor!=null) return editor.mouseReleased(x,y,button);
        rotating=false;
        if (button==0 && selected>=0) place(findSlot(x,y));
        return true;
    }

    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy) {
        if (editor!=null) return editor.mouseDragged(x,y,button,dx,dy);
        if(rotating) {
            yaw-=(float)dx;
            pitch=Math.clamp(pitch-(float)dy,-80f,80f);
        }
        return true;
    }

    @Override public boolean keyPressed(int key,int scan,int mods) {
        if (editor!=null) return editor.keyPressed(key,scan,mods);
        if (key==256 && selected>=0) {selected=-1;return true;}
        return super.keyPressed(key,scan,mods);
    }
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy) {
        return editor!=null && editor.mouseScrolled(x,y,dx,dy);
    }
}
