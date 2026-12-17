package com.apex.client;

import com.apex.client.config.ClientConfig;
import com.apex.client.visual.VisualSettings;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;
import java.util.Locale;

/** Informational HUD widgets with individually saved positions. */
public final class ApexHud {
 public static final int FPS=0,PING=1,COORDS=2,TPS=3,DIRECTION=4,KEYS=5,ARMOR=6;
 private static final int[] BX=new int[7],BY=new int[7],BW=new int[7],BH=new int[7];
 private static final String[] TEXT=new String[7];
 private static long refreshAt,lastPacketNanos;private static long lastGameTime=Long.MIN_VALUE;private static double tps=-1;
 private static boolean editing;private static int drag=-1;private static double offsetX,offsetY;
 private ApexHud(){}
 public static void register(){HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("apex","visual_hud"),(g,t)->render(g));}
 public static void recordServerTimeUpdate(long gameTime){
  long now=System.nanoTime();if(lastGameTime==Long.MIN_VALUE){lastGameTime=gameTime;lastPacketNanos=now;return;}
  long ticks=gameTime-lastGameTime;double elapsed=(now-lastPacketNanos)/1e9;
  if(elapsed>10||ticks<0){lastGameTime=gameTime;lastPacketNanos=now;return;}
  if(elapsed>=.5&&ticks>0){double sample=ticks/elapsed;if(Double.isFinite(sample)&&sample>=0&&sample<=40){double v=Math.min(20,sample);tps=tps<0?v:tps*.65+v*.35;}lastGameTime=gameTime;lastPacketNanos=now;}
 }
 public static void toggleEditMode(Minecraft c){if(c.screen!=null)return;if(editing){editing=false;drag=-1;ClientConfig.save();c.mouseHandler.grabMouse();}else{editing=true;drag=-1;c.mouseHandler.releaseMouse();}}
 public static void stopEditMode(){if(editing)ClientConfig.save();editing=false;drag=-1;}
 public static boolean handleMouseButton(int button,int action,double mx,double my){
  if(button!=GLFW.GLFW_MOUSE_BUTTON_LEFT)return false;Minecraft c=Minecraft.getInstance();if(c.screen!=null)return false;
  int sw=c.getWindow().getGuiScaledWidth(),sh=c.getWindow().getGuiScaledHeight(),px=sw-31,py=sh-31;
  if(action==GLFW.GLFW_PRESS&&inside(mx,my,px,py,23,23)){toggleEditMode(c);return true;}if(!editing)return false;
  if(action==GLFW.GLFW_PRESS){drag=-1;for(int i=0;i<7;i++)if(inside(mx,my,BX[i],BY[i],BW[i],BH[i])){drag=i;offsetX=mx-VisualSettings.hudX[i];offsetY=my-VisualSettings.hudY[i];break;}return true;}
  if(action==GLFW.GLFW_RELEASE){if(drag>=0)ClientConfig.save();drag=-1;return true;}return true;
 }
 public static void handleMouseMove(double mx,double my){
  if(!editing||drag<0)return;Minecraft c=Minecraft.getInstance();int sw=c.getWindow().getGuiScaledWidth(),sh=c.getWindow().getGuiScaledHeight();
  VisualSettings.hudX[drag]=clamp((int)Math.round(mx-offsetX),0,Math.max(0,sw-Math.max(42,BW[drag])));
  VisualSettings.hudY[drag]=clamp((int)Math.round(my-offsetY),0,Math.max(0,sh-Math.max(22,BH[drag])));
 }
 private static void render(GuiGraphics g){
  Minecraft c=Minecraft.getInstance();if(c.options.hideGui||c.player==null)return;
  if(System.nanoTime()>=refreshAt){refresh(c);refreshAt=System.nanoTime()+100_000_000L;}
  for(int i=0;i<7;i++){if(!VisualSettings.hudVisible[i]){BW[i]=BH[i]=0;continue;}if(i==KEYS)renderKeys(g,c);else renderText(g,c,i);}
  if(editing)renderEdit(g,c);renderPencil(g,c);
 }
 private static void refresh(Minecraft c){
  PlayerInfo info=c.getConnection()==null?null:c.getConnection().getPlayerInfo(c.player.getUUID());int ping=info==null?-1:info.getLatency();
  TEXT[FPS]="FPS  /  "+c.getFps();TEXT[PING]="PING  /  "+(ping<0?"--":ping+" ms");
  TEXT[COORDS]=String.format(Locale.ROOT,"XYZ  /  %.1f  %.1f  %.1f",c.player.getX(),c.player.getY(),c.player.getZ());
  TEXT[TPS]="SERVER TPS  /  "+(tps<0?"--":String.format(Locale.ROOT,"%.1f",tps));
  TEXT[DIRECTION]="FACING  /  "+c.player.getDirection().getName().toUpperCase(Locale.ROOT);TEXT[ARMOR]="ARMOR  /  "+c.player.getArmorValue();
 }
 private static void renderText(GuiGraphics g,Minecraft c,int i){
  String s=TEXT[i];if(s==null)return;int w=c.font.width(s)+20,x=clamp(VisualSettings.hudX[i],0,Math.max(0,c.getWindow().getGuiScaledWidth()-w)),y=clamp(VisualSettings.hudY[i],0,Math.max(0,c.getWindow().getGuiScaledHeight()-22));
  surface(g,x,y,w,20);g.drawString(c.font,s,x+10,y+6,VisualSettings.theme.text,false);BX[i]=x;BY[i]=y;BW[i]=w;BH[i]=20;
 }
 private static void renderKeys(GuiGraphics g,Minecraft c){
  int w=76,h=43,x=clamp(VisualSettings.hudX[KEYS],0,Math.max(0,c.getWindow().getGuiScaledWidth()-w)),y=clamp(VisualSettings.hudY[KEYS],0,Math.max(0,c.getWindow().getGuiScaledHeight()-h));
  surface(g,x,y,w,h);key(g,c,"W",x+28,y+3,c.options.keyUp.isDown());key(g,c,"A",x+6,y+22,c.options.keyLeft.isDown());key(g,c,"S",x+28,y+22,c.options.keyDown.isDown());key(g,c,"D",x+50,y+22,c.options.keyRight.isDown());
  BX[KEYS]=x;BY[KEYS]=y;BW[KEYS]=w;BH[KEYS]=h;
 }
 private static void key(GuiGraphics g,Minecraft c,String s,int x,int y,boolean down){int a=VisualSettings.theme.accent;g.fill(x,y,x+20,y+17,down?alpha(a,220):0xB8111B2B);border(g,x,y,x+20,y+17,down?0xFFF4FBFF:alpha(a,125));g.drawString(c.font,s,x+7,y+4,down?0xFF0C1520:VisualSettings.theme.text,false);}
 private static void surface(GuiGraphics g,int x,int y,int w,int h){
  var t=VisualSettings.theme;int radius=Math.round(t.radius*.55f*t.scale);
  rounded(g,x+1,y+2,w,h,radius,alpha(0xFF000000,(int)(t.shadow*90)));
  rounded(g,x,y,w,h,radius,alpha(t.surface,(int)(Math.max(.25f,t.opacity)*245)));
  if(t.gradient){int bands=Math.max(2,Math.min(6,h/4));for(int i=0;i<bands;i++){float p=i/(float)(bands-1);int c=mixColor(t.accent,t.secondary,p);int y1=y+1+i*(h-2)/bands,y2=y+1+(i+1)*(h-2)/bands;g.fill(x+2,y1,x+w-2,Math.max(y1+1,y2),alpha(c,15));}}
  if(t.glossy)g.fill(x+2,y+1,x+w-2,y+2,alpha(0xFFFFFFFF,(int)(t.frost*80)));
  border(g,x,y,x+w,y+h,alpha(t.accent,(int)(t.border*65+t.glow*70)));g.fill(x+1,y+3,x+3,y+h-3,alpha(t.accent,(int)(t.glow*150)));
 }
 private static int mixColor(int a,int b,float p){int red=Math.round(((a>>16)&255)*(1-p)+((b>>16)&255)*p),green=Math.round(((a>>8)&255)*(1-p)+((b>>8)&255)*p),blue=Math.round((a&255)*(1-p)+(b&255)*p);return 0xFF000000|(red<<16)|(green<<8)|blue;}
 private static void renderEdit(GuiGraphics g,Minecraft c){for(int i=0;i<7;i++){if(BW[i]<=0||BH[i]<=0)continue;border(g,BX[i]-2,BY[i]-2,BX[i]+BW[i]+2,BY[i]+BH[i]+2,0xFFFF72C5);g.drawString(c.font,VisualSettings.WIDGET_NAMES[i],BX[i],Math.max(2,BY[i]-11),0xFFFFFFFF,true);}g.drawString(c.font,"HUD EDIT  /  DRAG WIDGETS  /  CLICK THE PENCIL TO FINISH",8,8,0xFFFFFFFF,true);}
 private static void renderPencil(GuiGraphics g,Minecraft c){int x=c.getWindow().getGuiScaledWidth()-31,y=c.getWindow().getGuiScaledHeight()-31;g.fill(x,y,x+23,y+23,editing?0xFFE858A5:0xD9101827);border(g,x,y,x+23,y+23,alpha(VisualSettings.theme.accent,230));int a=0xFFF4F8FC;g.fill(x+8,y+5,x+12,y+17,a);g.fill(x+11,y+4,x+15,y+15,a);g.fill(x+7,y+16,x+11,y+19,0xFFFFD18A);}
 private static void rounded(GuiGraphics g,int x,int y,int w,int h,int r,int c){r=Math.max(0,Math.min(r,Math.min(w,h)/2));for(int row=0;row<h;row++){int e=Math.min(row,h-1-row),in=e<r?(int)Math.ceil(r-Math.sqrt(Math.max(0,r*r-(r-e)*(r-e)))):0;if(w-in*2>0)g.fill(x+in,y+row,x+w-in,y+row+1,c);}}
 private static void border(GuiGraphics g,int x1,int y1,int x2,int y2,int c){g.fill(x1,y1,x2,y1+1,c);g.fill(x1,y2-1,x2,y2,c);g.fill(x1,y1,x1+1,y2,c);g.fill(x2-1,y1,x2,y2,c);}
 private static int alpha(int c,int a){return(Math.max(0,Math.min(255,a))<<24)|(c&0xFFFFFF);}
 private static int clamp(int v,int a,int b){return Math.max(a,Math.min(b,v));}
 private static boolean inside(double x,double y,int a,int b,int w,int h){return x>=a&&y>=b&&x<a+w&&y<b+h&&w>0&&h>0;}
}
