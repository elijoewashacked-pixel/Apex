package com.apex.client.gui;

import com.apex.client.visual.VisualSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import org.lwjgl.glfw.GLFW;

/** GTA-inspired radial selector for the player's existing nine hotbar slots. */
public final class ApexInventoryWheelScreen extends Screen {
    private static final double TWO_PI=Math.PI*2.0;
    private int selected,wheelX,wheelY,outerRadius,innerRadius;

    public ApexInventoryWheelScreen(){
        super(Component.literal("Apex Radial Inventory"));
        Player player=Minecraft.getInstance().player;
        if(player!=null)selected=player.getInventory().getSelectedSlot();
    }

    @Override public boolean isPauseScreen(){return false;}

    @Override public void render(GuiGraphics g,int mouseX,int mouseY,float partialTick){
        g.fill(0,0,width,height,0x75060A13);
        outerRadius=Math.max(76,Math.min(166,Math.min(width,height)/2-34));
        innerRadius=Math.round(outerRadius*.46f);
        wheelX=width/2;wheelY=height/2-5;
        drawWheel(g,Minecraft.getInstance().player,wheelX,wheelY,outerRadius,innerRadius,selected);
        String hint="MOVE TO A SLOT  /  CLICK TO EQUIP  /  1–9 QUICK SELECT  /  ESC CLOSE";
        g.drawString(font,hint,(width-font.width(hint))/2,Math.min(height-24,wheelY+outerRadius+22),0xFFE0E7F0,false);
        super.render(g,mouseX,mouseY,partialTick);
    }

    /** Shared renderer used by both the live menu preview and the full-screen wheel. */
    public static void drawWheel(GuiGraphics g,Player player,int cx,int cy,int outer,int inner,int selected){
        var theme=VisualSettings.theme;
        drawCircle(g,cx,cy,outer+9,0xA9060A12);
        drawCircle(g,cx,cy,outer+3,alpha(theme.surface,238));
        drawCircle(g,cx,cy,outer,0xB72A3443);
        double step=TWO_PI/9.0;
        for(int i=0;i<9;i++){
            double center=-Math.PI/2.0+i*step,start=center-step*.43,end=center+step*.43;
            if(i==selected)drawSlice(g,cx,cy,inner+3,outer-3,start,end,alpha(theme.accent,105));
            else drawArc(g,cx,cy,(outer+inner)/2,start,end,alpha(theme.secondary,36),Math.max(2,(outer-inner)/3));
        }
        drawCircle(g,cx,cy,inner+1,0xC00B111C);
        drawCircleOutline(g,cx,cy,outer,alpha(theme.accent,150),2);
        drawCircleOutline(g,cx,cy,inner,alpha(theme.secondary,125),1);
        for(int i=0;i<9;i++){
            double a=-Math.PI/2.0+(i-.5)*step;
            line(g,cx+(int)(Math.cos(a)*(inner+3)),cy+(int)(Math.sin(a)*(inner+3)),
                    cx+(int)(Math.cos(a)*(outer-3)),cy+(int)(Math.sin(a)*(outer-3)),alpha(0xFFB8C6D8,95),1);
        }

        Minecraft client=Minecraft.getInstance();
        int itemRadius=(inner+outer)/2;
        for(int i=0;i<9;i++){
            double angle=-Math.PI/2.0+i*step;
            int sx=cx+(int)Math.round(Math.cos(angle)*itemRadius),sy=cy+(int)Math.round(Math.sin(angle)*itemRadius);
            boolean active=i==selected;
            drawCircle(g,sx,sy,active?22:19,active?alpha(theme.accent,220):0xB5293443);
            drawCircleOutline(g,sx,sy,active?22:19,active?0xFFF5FBFF:alpha(0xFFD8E2EE,90),1);
            ItemStack stack=player==null?ItemStack.EMPTY:player.getInventory().getItem(i);
            if(!stack.isEmpty()){
                int ix=sx-8,iy=sy-8;g.renderItem(stack,ix,iy);g.renderItemDecorations(client.font,stack,ix,iy);
            }else{
                String slot=Integer.toString(i+1);
                g.drawString(client.font,slot,sx-client.font.width(slot)/2,sy-4,active?0xFF101722:0xFF9CA9B9,false);
            }
            String key=Integer.toString(i+1);
            g.drawString(client.font,key,sx-client.font.width(key)/2,sy+22,0xFFD1D9E4,false);
        }

        ItemStack current=player==null?ItemStack.EMPTY:player.getInventory().getItem(Math.max(0,Math.min(8,selected)));
        String name=current.isEmpty()?"EMPTY SLOT":current.getHoverName().getString().toUpperCase();
        int maxText=Math.max(40,inner*2-18);
        while(client.font.width(name)>maxText&&name.length()>4)name=name.substring(0,name.length()-2)+"…";
        g.drawString(client.font,"INVENTORY",cx-client.font.width("INVENTORY")/2,cy-inner/2-11,0xFF9BAABD,false);
        g.drawString(client.font,name,cx-client.font.width(name)/2,cy-2,theme.text,false);
        String meta=(selected+1)+" / 9";
        if(!current.isEmpty()&&current.getCount()>1)meta+="   •   "+current.getCount();
        g.drawString(client.font,meta,cx-client.font.width(meta)/2,cy+13,theme.accent,false);
        drawCircleOutline(g,cx,cy,inner-7,alpha(theme.accent,100),1);
    }

    private void updateSelection(double mx,double my){
        double dx=mx-wheelX,dy=my-wheelY,dist=Math.hypot(dx,dy);
        if(dist<innerRadius-13||dist>outerRadius+20)return;
        double angle=Math.atan2(dy,dx),offset=(angle+Math.PI/2.0+TWO_PI)%TWO_PI,step=TWO_PI/9.0;
        selected=(int)Math.floor((offset+step*.5)/step)%9;
    }

    private void equipAndClose(){
        Player player=Minecraft.getInstance().player;
        if(player!=null)player.getInventory().setSelectedSlot(Math.max(0,Math.min(8,selected)));
        Minecraft.getInstance().setScreen(null);
    }

    @Override public void mouseMoved(double mouseX,double mouseY){updateSelection(mouseX,mouseY);super.mouseMoved(mouseX,mouseY);}
    @Override public boolean mouseClicked(MouseButtonEvent event,boolean doubleClick){
        if(event.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT){updateSelection(event.x(),event.y());equipAndClose();return true;}
        return super.mouseClicked(event,doubleClick);
    }
    @Override public boolean keyPressed(KeyEvent event){
        int key=event.key();
        if(key>=GLFW.GLFW_KEY_1&&key<=GLFW.GLFW_KEY_9){selected=key-GLFW.GLFW_KEY_1;equipAndClose();return true;}
        if(key==GLFW.GLFW_KEY_ENTER||key==GLFW.GLFW_KEY_KP_ENTER||key==GLFW.GLFW_KEY_SPACE){equipAndClose();return true;}
        if(key==GLFW.GLFW_KEY_ESCAPE){Minecraft.getInstance().setScreen(null);return true;}
        return super.keyPressed(event);
    }

    private static void drawCircle(GuiGraphics g,int cx,int cy,int radius,int color){
        for(int row=-radius;row<=radius;row++){int half=(int)Math.sqrt(Math.max(0,radius*radius-row*row));g.fill(cx-half,cy+row,cx+half+1,cy+row+1,color);}
    }
    private static void drawCircleOutline(GuiGraphics g,int cx,int cy,int radius,int color,int thickness){
        int steps=Math.max(36,radius*2);
        for(int i=0;i<steps;i++){
            double a=TWO_PI*i/steps,b=TWO_PI*(i+1)/steps;
            line(g,cx+(int)(Math.cos(a)*radius),cy+(int)(Math.sin(a)*radius),cx+(int)(Math.cos(b)*radius),cy+(int)(Math.sin(b)*radius),color,thickness);
        }
    }
    private static void drawArc(GuiGraphics g,int cx,int cy,int radius,double start,double end,int color,int thickness){
        int steps=Math.max(8,(int)((end-start)*radius*.8));
        for(int i=0;i<steps;i++){
            double a=start+(end-start)*i/steps,b=start+(end-start)*(i+1)/steps;
            line(g,cx+(int)(Math.cos(a)*radius),cy+(int)(Math.sin(a)*radius),cx+(int)(Math.cos(b)*radius),cy+(int)(Math.sin(b)*radius),color,thickness);
        }
    }
    private static void drawSlice(GuiGraphics g,int cx,int cy,int inner,int outer,double start,double end,int color){
        int steps=Math.max(18,(int)((end-start)*outer*.55));
        for(int i=0;i<=steps;i++){
            double a=start+(end-start)*i/steps;
            line(g,cx+(int)(Math.cos(a)*inner),cy+(int)(Math.sin(a)*inner),cx+(int)(Math.cos(a)*outer),cy+(int)(Math.sin(a)*outer),color,5);
        }
    }
    private static void line(GuiGraphics g,int x1,int y1,int x2,int y2,int color,int thickness){
        int steps=Math.max(Math.abs(x2-x1),Math.abs(y2-y1)),size=Math.max(1,thickness);
        if(steps==0){g.fill(x1-size/2,y1-size/2,x1-size/2+size,y1-size/2+size,color);return;}
        for(int i=0;i<=steps;i++){int x=x1+(x2-x1)*i/steps,y=y1+(y2-y1)*i/steps;g.fill(x-size/2,y-size/2,x-size/2+size,y-size/2+size,color);}
    }
    private static int alpha(int color,int a){return(Math.max(0,Math.min(255,a))<<24)|(color&0xFFFFFF);}
}
