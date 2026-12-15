package dev.frostpine.client;

import java.util.*;
import dev.frostpine.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import org.lwjgl.glfw.GLFW;
import static dev.frostpine.client.Winter.*;

public final class TreeDecorate3DScreen extends Screen {
    private static final String[] MODES = {"Постоянно","Мигание","Волна","Бегущие огни"};
    private final TreeMenu menu;
    private final FestivalEntity tree, preview;
    private final int source, dest;
    private final Runnable back;
    private final ItemStack stack;
    private final List<Integer> path = new ArrayList<>();
    private final List<Integer> colors;
    private final boolean rgb, lights;
    private int mode, index, slider = -1;
    private float yaw;

    TreeDecorate3DScreen(TreeMenu menu,FestivalEntity tree,int source,int dest,ItemStack stack,Runnable back) {
        super(stack.getHoverName());
        this.menu=menu;
        this.tree=tree;
        this.source=source;
        this.dest=dest;
        this.stack=stack;
        this.back=back;
        lights=Trim.LIGHTS.contains(Trim.name(stack));
        rgb=Trim.name(stack).equals("rgb");
        colors=new ArrayList<>(Trim.colors(stack));
        mode=stack.getOrDefault(Content.MODE.get(),0);
        preview=new FestivalEntity(tree.getBlockPos(),tree.getBlockState());
        preview.setLevel(tree.getLevel());
    }

    private int cx() { return (width-(lights ? 106 : 0))/2; }
    private int cy() { return (height-12)/2; }
    private int tall() { return TreeRules.height(tree.stage()); }
    private float unit() { return Math.min((height-86f)/(tall()+3), (cx()*2-16f)/32); }

    // Invert the front half of the cone under orthographic projection.
    private int hit(double x,double y) {
        double t=((cy()-y)/unit()+tall()*.5-9)/(tall()-9);
        if (t<.1 || t>.93) return -1;
        double u=(x-cx())/(unit()*Trim.radius(tree.stage(),t));
        if (Math.abs(u)>1.06) return -1;
        return Trim.point(yaw+Math.toDegrees(Math.asin(Math.clamp(u,-1,1))),t);
    }

    private boolean ready() { return path.stream().distinct().count()>=2; }

    @Override public void render(GuiGraphics g,int mx,int my,float tick) {
        tex(g,"panel",0,0,width,height);
        int cursor=hit(mx,my);
        var next=new ArrayList<>(path);
        if(cursor>=0 && next.size()<Trim.MAX_POINTS) next.add(cursor);
        var entries=NonNullList.withSize(Trim.SLOTS,ItemStack.EMPTY);
        tree.trim().copyInto(entries);
        if(!next.isEmpty()) {
            var draft=stack.copy();
            draft.set(Content.PATH.get(), List.copyOf(next));
            draft.set(Content.MODE.get(),mode);
            if(rgb) draft.set(Content.PALETTE.get(),List.copyOf(colors));
            entries.set(dest,draft);
        }
        preview.setComponents(tree.components());
        preview.put(Content.TRIM.get(),ItemContainerContents.fromItems(entries));
        Viewport.draw(g,preview,cx(),cy(),unit()*16,yaw,0,tall()*.5f);
        g.pose().pushPose();
        g.pose().translate(0,0,440);
        g.drawCenteredString(font,title,cx(),9,WARM);
        g.drawCenteredString(font,"Точки  "+path.size()+" / "+Trim.MAX_POINTS,cx(),22,SEA);
        if(cursor>=0) {
            g.fill(mx-4,my-1,mx+5,my+1,WARM);
            g.fill(mx-1,my-4,mx+1,my+5,WARM);
        }
        if (lights) {
            int x=width-111;
            button(g,MODES[mode],x,32,102,20,true);
            if(rgb) {
                for (int i=0;i<colors.size();i++) {
                    int a=x+i*13;
                    if(i==index) g.fill(a-1,58,a+12,72,WHITE);
                    g.fill(a,59,a+11,71,0xff000000|colors.get(i));
                }
                button(g,"+",x,76,48,17,colors.size()<8);
                button(g,"−",x+53,76,48,17,colors.size()>1);
                int col=colors.get(index);
                for (int i=0;i<3;i++) {
                    int y=101+i*16, shift=16-i*8;
                    int channel=(col>>shift)&255;
                    g.drawString(font,"RGB".substring(i,i+1),x,y,WHITE);
                    for(int j=0;j<88;j++) g.fill(x+12+j,y,x+13+j,y+8,0xff000000 | ((j*255/87)<<shift));
                    int mark=x+12+channel*87/255;
                    g.fill(mark-1,y-1,mark+1,y+9,WHITE);
                }
                g.drawCenteredString(font,String.format("#%06X",col),x+50,151,WARM);
            }
        }
        g.drawCenteredString(font,"ЛКМ  точка    ПКМ  отмена    Колесо  поворот",width/2,height-42,WHITE);
        tex(g,"confirm",width/2-54,height-28,108,21);
        if (!ready()) g.fill(width/2-53,height-27,width/2+53,height-8,0x88001f19);
        g.drawCenteredString(font,"Закрепить",width/2,height-21,ready()?WHITE:SEA);
        g.pose().popPose();
    }

    private void slide(double x) {
        int shift=16-slider*8;
        int value=(int)Math.clamp(Math.round((x-width+99)*255/87),0,255);
        colors.set(index, (colors.get(index)&~(255<<shift)) | (value<<shift));
    }

    @Override public boolean mouseClicked(double x,double y,int button) {
        if (button==1) {
            if (path.isEmpty()) back.run(); else path.removeLast();
            return true;
        }
        if (button!=0) return false;
        if (inside(x,y,width/2-54,height-28,108,21)) {
            if (ready()) {
                Actions.trim(menu,source,dest,mode,colors,path);
                back.run();
            }
            return true;
        }
        int a=width-111;
        if(lights && inside(x,y,a,32,102,20)) mode=(mode+1)%4;
        else if(rgb && inside(x,y,a,57,104,15)) index=Math.min(colors.size()-1,(int)(x-a)/13);
        else if(rgb && inside(x,y,a,76,48,17) && colors.size()<8) {
            colors.add(colors.get(index));
            index=colors.size()-1;
        } else if(rgb && inside(x,y,a+53,76,48,17) && colors.size()>1) {
            colors.remove(index);
            index=Math.min(index,colors.size()-1);
        } else if(rgb && inside(x,y,a+10,99,94,48)) {
            slider=(int)(y-99)/16;
            slide(x);
        } else {
            int point=hit(x,y);
            if(point>=0 && path.size()<Trim.MAX_POINTS) path.add(point);
        }
        return true;
    }

    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy) {
        if(slider>=0) slide(x);
        else if(button==2) yaw-=(float)dx;
        return true;
    }
    @Override public boolean mouseReleased(double x,double y,int button) { slider=-1; return true; }
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy) { yaw+=dy*12; return true; }
    @Override public boolean keyPressed(int key,int code,int mods) {
        switch(key) {
            case GLFW.GLFW_KEY_ESCAPE -> back.run();
            case GLFW.GLFW_KEY_LEFT -> yaw-=12;
            case GLFW.GLFW_KEY_RIGHT -> yaw+=12;
            default -> { return false; }
        }
        return true;
    }
}
