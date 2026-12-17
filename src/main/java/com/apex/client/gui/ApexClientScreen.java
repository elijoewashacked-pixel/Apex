package com.apex.client.gui;

import com.apex.client.ApexHud;
import com.apex.client.config.ClientConfig;
import com.apex.client.visual.VisualSettings;
import com.google.gson.Gson;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import org.lwjgl.glfw.GLFW;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Premium visual studio for themes, HUD layout, viewmodels, and client presentation. */
public final class ApexClientScreen extends Screen {
 private static final String[] NAV={"OVERVIEW","THEME STUDIO","HUD","VIEWMODEL","MOTION"};
 private static final int[] SWATCH={0xFF69E4F4,0xFF9B7BFF,0xFFFF75B8,0xFFFFC77A,0xFF63E4B6,0xFF85A9FF,0xFFF1F5FA,0xFFFF6B65};
 private static final Gson GSON=new Gson();
 private record Hit(String action,int x,int y,int w,int h){}
 private final List<Hit> hits=new ArrayList<>();
 private final float[] hover=new float[4];
 private int page=0;
 private boolean offhand,renaming;
 private String nameBuffer="",status="A VISUAL EXPERIENCE THAT IS YOURS";
 private String activeSlider;
 private long lastNanos;
 private double pointerX,pointerY;
 public ApexClientScreen(){super(Component.literal("Apex Visual Studio"));}
 @Override protected void init(){}
 private int px(){return Math.max(10,(width-panelW())/2);}
 private int py(){return Math.max(10,(height-panelH())/2);}
 private int panelW(){return Math.max(260,Math.min(1020,width-20));}
 private int panelH(){return Math.max(220,Math.min(690,height-20));}
 @Override public void render(GuiGraphics g,int mx,int my,float partial){
  pointerX=mx;pointerY=my;long now=System.nanoTime();float dt=lastNanos==0?.016f:Math.max(0,Math.min(.05f,(now-lastNanos)/1e9f));lastNanos=now;
  updateHover(mx,my,dt);hits.clear();int x=px(),y=py(),w=panelW(),h=panelH();
  g.fill(0,0,width,height,0xE9080D17);
  if(VisualSettings.animatedBackdrop&&!VisualSettings.reduceMotion){int n=(int)((now/35_000_000L)%42);for(int yy=-42+n;yy<height;yy+=42)g.fill(0,yy,width,yy+1,0x0FFFFFFF);}
  if(VisualSettings.menuVignette){g.fill(0,0,width,14,0x30000000);g.fill(0,height-14,width,height,0x40000000);}
  surface(g,x,y,w,h,true);drawHeader(g,x,y,w);drawNav(g,x,y,w);
  switch(page){case 1->themePage(g,x,y,w,h);case 2->hudPage(g,x,y,w,h);case 3->viewPage(g,x,y,w,h);case 4->motionPage(g,x,y,w,h);default->homePage(g,x,y,w,h);}
  g.drawString(font,status,x+22,y+h-17,0xFF8696AA,false);
 }
 private void updateHover(int mx,int my,float dt){
  int gap=Math.max(6,Math.round(12*VisualSettings.theme.spacing)),x=px()+22,y=py()+145,w=(panelW()-58-gap)/2,h=Math.round(100*VisualSettings.theme.scale);
  for(int i=0;i<4;i++){int cx=x+(i%2)*(w+gap),cy=y+(i/2)*(h+gap);float target=page==0&&inside(mx,my,cx,cy,w,h)&&!VisualSettings.reduceMotion?1:0;float ease=1-(float)Math.exp(-dt*(12/Math.max(.08f,VisualSettings.theme.animation)));hover[i]+=(target-hover[i])*ease;}
 }
 private void drawHeader(GuiGraphics g,int x,int y,int w){
  apexMark(g,x+23,y+16,28,VisualSettings.theme.accent);g.drawString(font,"APEX",x+61,y+16,0xFFF5F8FC,false);g.drawString(font,"VISUAL CLIENT",x+61,y+30,0xFF91A3B9,false);g.drawString(font,"FABRIC  /  1.21.11",x+161,y+23,0xFF71839A,false);
  int bx=x+w-43;rounded(g,bx,y+14,26,25,6,0x3AFFFFFF);line(g,bx+8,y+8+13,bx+18,y+8+23,0xFFB9C7D7,1);line(g,bx+18,y+21,bx+8,y+31,0xFFB9C7D7,1);hit("close",bx,y+14,26,25);g.fill(x+18,y+50,x+w-18,y+51,0x2FFFFFFF);
 }
 private void drawNav(GuiGraphics g,int x,int y,int w){
  int gap=Math.max(2,Math.round(5*VisualSettings.theme.spacing)),nw=w-38,tw=(nw-gap*4)/5;for(int i=0;i<5;i++){int bx=x+19+i*(tw+gap),by=y+59;boolean on=page==i;rounded(g,bx,by,tw,25,7,on?alpha(VisualSettings.theme.accent,48):0x311E293B);if(on)outline(g,bx,by,tw,25,7,alpha(VisualSettings.theme.accent,210));String s=NAV[i];g.drawString(font,s,bx+(tw-font.width(s))/2,by+9,on?0xFFF5FAFF:0xFF99A8BA,false);hit("page:"+i,bx,by,tw,25);}
 }
 private void homePage(GuiGraphics g,int x,int y,int w,int h){
  g.drawString(font,"MAKE YOUR WORLD.",x+26,y+101,0xFF91A2B7,false);g.drawString(font,"YOUR OWN.",x+26,y+116,0xFFF5F8FC,false);g.drawString(font,"A premium visual layer for the way you play.",x+26,y+132,0xFF9DAABD,false);
  String[] title={"THEME STUDIO","HUD ARCHITECT","VIEWMODEL LAB","MOTION & FEEL"},sub={"Ten designed styles. Build your own.","Arrange every information widget.","Tune both hands and swing travel.","Set the pace, atmosphere and motion."},ico={"palette","hud","hand","motion"};
  int gap=Math.max(6,Math.round(12*VisualSettings.theme.spacing)),cw=(w-58-gap)/2,ch=Math.round(100*VisualSettings.theme.scale);for(int i=0;i<4;i++){
   int bx=x+22+(i%2)*(cw+gap),by=y+145+(i/2)*(ch+gap);float p=hover[i];int grow=Math.round(p*3),dx=bx-grow,dy=by-grow,dw=cw+grow*2,dh=ch+grow*2;
   rounded(g,dx-2,dy-2,dw+4,dh+4,Math.round(VisualSettings.theme.radius),alpha(VisualSettings.theme.accent,(int)(p*VisualSettings.theme.glow*65)));surface(g,dx,dy,dw,dh,false);
   if(p>.02f)outline(g,dx,dy,dw,dh,Math.round(VisualSettings.theme.radius),alpha(VisualSettings.theme.accent,(int)(90+p*150)));
   icon(g,ico[i],dx+16,dy+23,31,p>.05f?VisualSettings.theme.accent:0xFFB8C5D5);
   g.drawString(font,title[i],dx+60,dy+21,0xFFF6F9FD,false);g.drawString(font,sub[i],dx+60,dy+38,0xFF9EADBF,false);
   g.drawString(font,i==0?"10 PRESETS / LIVE PREVIEW":i==1?"7 INDEPENDENT WIDGETS":i==2?"MAIN HAND / OFFHAND":"LIGHTWEIGHT EFFECTS",dx+60,dy+dh-19,VisualSettings.theme.accent,false);
   line(g,dx+dw-22,dy+dh/2-4,dx+dw-15,dy+dh/2,VisualSettings.theme.accent,1);line(g,dx+dw-15,dy+dh/2,dx+dw-22,dy+dh/2+4,VisualSettings.theme.accent,1);hit("home:"+i,bx,by,cw,ch);
  }
 }
 private void themePage(GuiGraphics g,int x,int y,int w,int h){
  int top=y+100,left=x+22,lw=Math.min(244,Math.max(148,w/3)),right=left+lw+12,rw=x+w-22-right;
  g.drawString(font,"DESIGN SYSTEMS",left,top,0xFFBFCBDA,false);g.drawString(font,"Select a visual language",left,top+13,0xFF8293A9,false);
  surface(g,left,top+29,lw,h-158,false);
  int gap=Math.max(3,Math.round(5*VisualSettings.theme.spacing)),step=Math.max(28,Math.round(34*VisualSettings.theme.spacing)),cell=(lw-25-gap)/2;for(int i=0;i<10;i++){int bx=left+9+(i%2)*(cell+gap),by=top+39+(i/2)*step;boolean on=VisualSettings.theme.style.equals(VisualSettings.PRESETS[i]);rounded(g,bx,by,cell,29,6,on?alpha(VisualSettings.theme.accent,46):0x381D293A);if(on)outline(g,bx,by,cell,29,6,alpha(VisualSettings.theme.accent,190));String label=shortName(VisualSettings.PRESETS[i]);g.fill(bx+6,by+7,bx+13,by+22,VisualSettings.Theme.preset(i).accent);g.drawString(font,label,bx+18,by+11,0xFFDCE5EF,false);hit("preset:"+i,bx,by,cell,29);}
  surface(g,right,top+29,rw,h-158,false);g.drawString(font,"LIVE PREVIEW",right+12,top+40,0xFFB9C8D9,false);
  g.drawString(font,VisualSettings.theme.name,right+12,top+54,VisualSettings.theme.accent,false);
  int previewY=top+72,sw=Math.max(76,(rw-36)/2);previewButton(g,right+12,previewY,sw,27,"PRIMARY",true);previewButton(g,right+20+sw,previewY,sw,27,"SECONDARY",false);
  int sy=previewY+33;for(int i=0;i<SWATCH.length;i++){int bx=right+12+i*18;rounded(g,bx,sy,13,13,6,SWATCH[i]);if((VisualSettings.theme.accent&0xffffff)==(SWATCH[i]&0xffffff))outline(g,bx-2,sy-2,17,17,8,0xFFF5F9FD);hit("swatch:"+i,bx-2,sy-2,17,17);}
  int gradientX=right+rw-96;g.drawString(font,"GRADIENT",gradientX,sy+3,0xFF9EADBF,false);toggle(g,gradientX+58,sy,32,16,VisualSettings.theme.gradient);hit("gradient",gradientX+55,sy-2,36,20);
  String[] props={"opacity","frost","radius","glow","animation","spacing","scale","border","icon","shadow"};
  String[] labels={"PANEL OPACITY","FROST / SHEEN","CORNER RADIUS","SELECTION GLOW","MOTION SPEED","LAYOUT SPACING","UI SCALE","BORDER WEIGHT","ICON SCALE","SHADOW DEPTH"};
  int cols=rw>360?2:1,cellW=(rw-28-(cols-1)*10)/cols,baseY=sy+25;
  for(int i=0;i<props.length;i++){int bx=right+12+(i%cols)*(cellW+10),by=baseY+(i/cols)*30;slider(g,"theme:"+props[i],labels[i],bx,by,cellW,themeValue(props[i]),themeMin(props[i]),themeMax(props[i]));}
  int actionY=y+h-46,actions=6,aw=(rw-12-25)/6;String[] names={"SAVE","DUPLICATE","RENAME","EXPORT","IMPORT","RESET"};for(int i=0;i<6;i++){int bx=right+6+i*(aw+5);action(g,bx,actionY,aw,24,names[i],i==0);hit(names[i].toLowerCase(Locale.ROOT),bx,actionY,aw,24);}
  int listY=actionY-23;int shown=0;for(var entry:VisualSettings.savedThemes.entrySet()){if(shown++>=2)break;int bx=right+12+(shown-1)*(Math.max(68,(rw-28)/2+6));String label=entry.getKey();if(font.width(label)>80)label=label.substring(0,Math.min(label.length(),11));g.drawString(font,"SAVED  "+label,bx,listY,0xFF8293A7,false);hit("profile:"+entry.getKey(),bx,listY-3,90,17);}
 }
 private float themeValue(String p){var t=VisualSettings.theme;return switch(p){case "opacity"->t.opacity;case "frost"->t.frost;case "radius"->t.radius;case "glow"->t.glow;case "animation"->t.animation;case "spacing"->t.spacing;case "scale"->t.scale;case "border"->t.border;case "icon"->t.iconScale;default->t.shadow;};}
 private float themeMin(String p){return switch(p){case "radius"->2;case "animation"->.08f;case "spacing"->.7f;case "scale"->.75f;case "border"->0;case "icon"->.7f;default->0;};}
 private float themeMax(String p){return switch(p){case "radius"->26;case "animation"->1;case "spacing"->1.5f;case "scale"->1.25f;case "border"->3;case "icon"->1.4f;default->1;};}
 private void hudPage(GuiGraphics g,int x,int y,int w,int h){
  int top=y+103;g.drawString(font,"INFORMATION LAYER",x+24,top,0xFFBFCBDA,false);g.drawString(font,"Independent visibility and position controls.",x+24,top+14,0xFF8494A9,false);
  String[] sub={"Client frame rate","Server latency","World coordinates","Estimated server tick rate","Horizontal facing","W / A / S / D input state","Equipped armor value"},icons={"motion","ping","coords","tps","compass","keys","armor"};
  int cols=w>600?2:1,gap=Math.max(6,Math.round(10*VisualSettings.theme.spacing)),cardH=Math.round(43*VisualSettings.theme.scale),rowStep=Math.round(50*VisualSettings.theme.spacing),cw=(w-60-(cols-1)*gap)/cols;for(int i=0;i<7;i++){int bx=x+22+(i%cols)*(cw+gap),by=top+34+(i/cols)*rowStep;surface(g,bx,by,cw,cardH,false);icon(g,icons[i],bx+9,by+8,26,VisualSettings.hudVisible[i]?VisualSettings.theme.accent:0xFF728196);g.drawString(font,VisualSettings.WIDGET_NAMES[i].toUpperCase(Locale.ROOT),bx+45,by+8,0xFFF0F5FA,false);g.drawString(font,sub[i],bx+45,by+22,0xFF8C9BAD,false);toggle(g,bx+cw-39,by+(cardH-16)/2,29,16,VisualSettings.hudVisible[i]);hit("hud:"+i,bx,by,cw,cardH);}
  int by=y+h-84;action(g,x+22,by,134,27,"EDIT IN WORLD",true);hit("hud-edit",x+22,by,134,27);action(g,x+164,by,134,27,"RESET POSITIONS",false);hit("hud-reset",x+164,by,134,27);g.drawString(font,"F8 opens the draggable editor; the HUD stays informational only.",x+22,by+37,0xFF8998AB,false);
 }
 private void viewPage(GuiGraphics g,int x,int y,int w,int h){
  int top=y+103;g.drawString(font,"FIRST-PERSON STUDIO",x+24,top,0xFFBFCBDA,false);g.drawString(font,"Cosmetic hand placement and forward / backward swing.",x+24,top+14,0xFF8494A9,false);
  int bx=x+22,by=top+34,bw=w-44,bh=h-144;surface(g,bx,by,bw,bh,false);tab(g,bx+12,by+10,108,24,"MAIN HAND",!offhand);hit("hand:main",bx+12,by+10,108,24);tab(g,bx+126,by+10,108,24,"OFFHAND",offhand);hit("hand:off",bx+126,by+10,108,24);
  String[] props={"x","y","z","pitch","yaw","roll","scale","travel","speed"},labels={"HORIZONTAL","VERTICAL","DEPTH","PITCH","YAW","ROLL","SCALE","FORWARD TRAVEL","SWING SPEED"};
  float[] mins={-1,-1,-1,-90,-90,-90,.5f,0,.25f},maxs={1,1,1,90,90,90,1.8f,.3f,3};
  int gap=Math.max(6,Math.round(12*VisualSettings.theme.spacing)),cw=(bw-26-gap*2)/3;for(int i=0;i<9;i++){int cx=bx+13+(i%3)*(cw+gap),cy=by+47+(i/3)*45;float v=viewValue(props[i]);slider(g,"view:"+props[i]+":"+mins[i]+":"+maxs[i],labels[i],cx,cy,cw,v,mins[i],maxs[i]);}
  int fy=by+bh-34;toggle(g,bx+14,fy,31,18,VisualSettings.slowSwing);g.drawString(font,"SLOW SWING",bx+52,fy+5,0xFFD9E3EF,false);hit("slow-swing",bx+12,fy-2,136,24);action(g,bx+bw-114,fy-3,100,23,"RESET HAND",false);hit("view-reset",bx+bw-114,fy-3,100,23);
 }
 private float viewValue(String p){return switch(p){case "x"->offhand?VisualSettings.viewmodelOffX:VisualSettings.viewmodelMainX;case "y"->offhand?VisualSettings.viewmodelOffY:VisualSettings.viewmodelMainY;case "z"->offhand?VisualSettings.viewmodelOffZ:VisualSettings.viewmodelMainZ;case "pitch"->offhand?VisualSettings.viewmodelOffPitch:VisualSettings.viewmodelMainPitch;case "yaw"->offhand?VisualSettings.viewmodelOffYaw:VisualSettings.viewmodelMainYaw;case "roll"->offhand?VisualSettings.viewmodelOffRoll:VisualSettings.viewmodelMainRoll;case "scale"->offhand?VisualSettings.viewmodelOffScale:VisualSettings.viewmodelMainScale;case "travel"->VisualSettings.swingTravel;default->VisualSettings.swingSpeed;};}
 private void setView(String p,float v){switch(p){case "x"->{if(offhand)VisualSettings.viewmodelOffX=v;else VisualSettings.viewmodelMainX=v;}case "y"->{if(offhand)VisualSettings.viewmodelOffY=v;else VisualSettings.viewmodelMainY=v;}case "z"->{if(offhand)VisualSettings.viewmodelOffZ=v;else VisualSettings.viewmodelMainZ=v;}case "pitch"->{if(offhand)VisualSettings.viewmodelOffPitch=v;else VisualSettings.viewmodelMainPitch=v;}case "yaw"->{if(offhand)VisualSettings.viewmodelOffYaw=v;else VisualSettings.viewmodelMainYaw=v;}case "roll"->{if(offhand)VisualSettings.viewmodelOffRoll=v;else VisualSettings.viewmodelMainRoll=v;}case "scale"->{if(offhand)VisualSettings.viewmodelOffScale=v;else VisualSettings.viewmodelMainScale=v;}case "travel"->VisualSettings.swingTravel=v;case "speed"->VisualSettings.swingSpeed=v;}}
 private void motionPage(GuiGraphics g,int x,int y,int w,int h){
  int top=y+112;g.drawString(font,"MOTION & ATMOSPHERE",x+24,top,0xFFBFCBDA,false);g.drawString(font,"Make Apex feel expressive or calm and minimal.",x+24,top+14,0xFF8494A9,false);
  String[] titles={"REDUCE MOTION","ANIMATED BACKDROP","MENU VIGNETTE"},desc={"Disable hover scaling and ease animations.","Show the subtle moving backdrop lines.","Add a soft shade around the screen edge."};boolean[] states={VisualSettings.reduceMotion,VisualSettings.animatedBackdrop,VisualSettings.menuVignette};
  for(int i=0;i<3;i++){int by=top+39+i*64;surface(g,x+22,by,w-44,53,false);g.drawString(font,titles[i],x+38,by+11,0xFFF0F5FA,false);g.drawString(font,desc[i],x+38,by+27,0xFF90A0B3,false);toggle(g,x+w-83,by+17,37,18,states[i]);hit("motion:"+i,x+22,by,w-44,53);}
  action(g,x+22,top+239,130,27,"RESET DEFAULTS",false);hit("motion-reset",x+22,top+239,130,27);
  g.drawString(font,"Frost / sheen is a visual surface treatment; no unsupported blur shader is enabled.",x+22,top+280,0xFF8392A6,false);
 }
 private void slider(GuiGraphics g,String action,String label,int x,int y,int w,float value,float min,float max){
  g.drawString(font,label,x,y,0xFFBBC7D5,false);String s=String.format(Locale.ROOT,"%.2f",value);g.drawString(font,s,x+w-font.width(s),y,VisualSettings.theme.accent,false);
  int yy=y+16;g.fill(x,yy,x+w,yy+3,0xFF2B394D);int f=(int)(w*Math.max(0,Math.min(1,(value-min)/(max-min))));g.fill(x,yy,x+f,yy+3,VisualSettings.theme.accent);rounded(g,x+Math.max(0,Math.min(w-7,f-3)),yy-2,7,7,4,0xFFF4F8FC);hit(action,x-2,y-3,w+4,25);
 }
 private void previewButton(GuiGraphics g,int x,int y,int w,int h,String s,boolean primary){int c=primary?alpha(VisualSettings.theme.accent,205):0x5A35445B;rounded(g,x,y,w,h,Math.round(VisualSettings.theme.radius*.5f),c);outline(g,x,y,w,h,Math.round(VisualSettings.theme.radius*.5f),alpha(0xFFFFFFFF,primary?100:48));g.drawString(font,s,x+(w-font.width(s))/2,y+10,primary?0xFF101923:0xFFE6EEF7,false);}
 private void action(GuiGraphics g,int x,int y,int w,int h,String s,boolean primary){rounded(g,x,y,w,h,7,primary?alpha(VisualSettings.theme.accent,50):0x372B384A);outline(g,x,y,w,h,7,alpha(primary?VisualSettings.theme.accent:0xFFB5C4D5,primary?175:65));String label=s;while(font.width(label)>w-8&&label.length()>3)label=label.substring(0,label.length()-1);g.drawString(font,label,x+(w-font.width(label))/2,y+(h-8)/2,primary?0xFFF2F9FF:0xFFC5D0DF,false);}
 private void toggle(GuiGraphics g,int x,int y,int w,int h,boolean on){rounded(g,x,y,w,h,h/2,on?alpha(VisualSettings.theme.accent,210):0xFF39485C);rounded(g,on?x+w-h+2:x+2,y+2,h-4,h-4,(h-4)/2,0xFFF3F7FB);}
 private void tab(GuiGraphics g,int x,int y,int w,int h,String s,boolean on){rounded(g,x,y,w,h,6,on?alpha(VisualSettings.theme.accent,48):0x331B2739);if(on)outline(g,x,y,w,h,6,alpha(VisualSettings.theme.accent,170));g.drawString(font,s,x+(w-font.width(s))/2,y+8,on?0xFFF6FAFF:0xFF9CABBD,false);}
 private void surface(GuiGraphics g,int x,int y,int w,int h,boolean main){
  var t=VisualSettings.theme;int r=Math.round(t.radius*t.scale);rounded(g,x+2,y+3,w,h,r,alpha(0xFF000000,(int)(t.shadow*100)));rounded(g,x,y,w,h,r,alpha(t.surface,(int)(t.opacity*255)));if(t.gradient){int bands=Math.max(2,Math.min(12,h/8));for(int i=0;i<bands;i++){float p=i/(float)(bands-1);int c=mixColor(t.accent,t.secondary,p);int y1=y+2+i*(h-4)/bands,y2=y+2+(i+1)*(h-4)/bands;g.fill(x+2,y1,x+w-2,Math.max(y1+1,y2),alpha(c,16));}}
  switch(t.style){
   case "Liquid Glass"->{rounded(g,x+2,y+1,w-4,Math.max(2,h/3),Math.max(2,r-2),alpha(0xFFFFFFFF,(int)(t.frost*25)));g.fill(x+r,y+1,x+w-r,y+2,alpha(0xFFFFFFFF,(int)(t.frost*125)));g.fill(x+r,y+h-2,x+w-r,y+h-1,alpha(t.accent,(int)(t.glow*90)));}
   case "Glassmorphism","Frosted Glass UI"->{rounded(g,x+4,y+4,w-8,h-8,Math.max(1,r-3),alpha(t.secondary,(int)(t.frost*16)));outline(g,x,y,w,h,r,alpha(0xFFE3F4FF,95));}
   case "Neumorphism"->{g.fill(x+r,y+2,x+w-r,y+3,0x38FFFFFF);g.fill(x+r,y+h-3,x+w-r,y+h-2,0x60000000);}
   case "Skeuomorphism"->{rounded(g,x+2,y+2,w-4,Math.max(4,h/4),Math.max(2,r-2),0x22FFFFFF);g.fill(x+2,y+h-3,x+w-2,y+h-2,0x65000000);}
   case "Flat Design"->g.fill(x,y,x+w,y+3,t.accent);
   case "Material Design"->{g.fill(x,y,x+3,y+h,alpha(t.accent,220));g.fill(x+5,y+1,x+w-5,y+2,0x28FFFFFF);}
   case "Claymorphism"->{rounded(g,x+2,y+2,w-4,Math.max(4,h/5),r,0x24FFFFFF);outline(g,x,y,w,h,r,alpha(t.secondary,100));}
   case "Aurora UI"->{g.fill(x+r,y+1,x+w-r,y+3,alpha(t.accent,130));g.fill(x+2,y+h/2,x+w-2,y+h/2+1,alpha(t.secondary,55));}
   case "Holographic UI"->{outline(g,x+1,y+1,w-2,h-2,r,alpha(t.accent,190));g.fill(x+5,y+5,x+w-5,y+6,alpha(t.secondary,145));g.fill(x+5,y+h-6,x+w-5,y+h-5,alpha(t.accent,110));}
   default->{}
  }
  if(t.border>0)outline(g,x,y,w,h,r,alpha(t.accent,(int)Math.min(220,t.border*50+t.glow*55)));if(main&&t.glow>0)g.fill(x+12,y+1,x+w-12,y+2,alpha(t.accent,(int)(t.glow*90)));
 }
 private int mixColor(int a,int b,float p){int red=Math.round(((a>>16)&255)*(1-p)+((b>>16)&255)*p),green=Math.round(((a>>8)&255)*(1-p)+((b>>8)&255)*p),blue=Math.round((a&255)*(1-p)+(b&255)*p);return 0xFF000000|(red<<16)|(green<<8)|blue;}
 private void icon(GuiGraphics g,String type,int x,int y,int s,int c){
  int scaled=Math.max(12,Math.round(s*VisualSettings.theme.iconScale));x+=(s-scaled)/2;y+=(s-scaled)/2;s=scaled;int cx=x+s/2,cy=y+s/2;switch(type){
   case "palette"->{outline(g,x+3,y+3,s-6,s-6,5,c);g.fill(x+8,y+8,x+13,y+13,c);g.fill(x+16,y+8,x+21,y+13,VisualSettings.theme.secondary);g.fill(x+8,y+17,x+13,y+22,0xFFEAF0F7);}
   case "hud","motion"->{outline(g,x+3,y+5,s-6,s-10,4,c);for(int i=0;i<3;i++)g.fill(x+8+i*7,y+19-i*4,x+12+i*7,y+24,c);}
   case "hand"->{line(g,x+8,y+25,x+8,y+14,c,2);line(g,x+8,y+16,x+14,y+16,c,2);line(g,x+14,y+16,x+14,y+7,c,2);line(g,x+14,y+7,x+18,y+7,c,2);line(g,x+18,y+7,x+18,y+16,c,2);line(g,x+18,y+16,x+24,y+12,c,2);line(g,x+24,y+12,x+27,y+16,c,2);line(g,x+27,y+16,x+22,y+26,c,2);}
   case "ping","tps"->{for(int i=0;i<4;i++)g.fill(x+5+i*6,y+s-5-i*5,x+9+i*6,y+s-4,c);}
   case "coords"->{line(g,cx,y+4,cx,y+s-4,c,2);line(g,x+4,cy,x+s-4,cy,c,2);outline(g,cx-5,cy-5,10,10,5,c);}
   case "compass"->{outline(g,x+4,y+4,s-8,s-8,s/2,c);line(g,cx,y+7,x+12,y+22,c,2);line(g,x+12,y+22,x+23,y+11,VisualSettings.theme.secondary,2);}
   case "keys"->{for(int r=0;r<2;r++)for(int col=0;col<3;col++)outline(g,x+4+col*9,y+8+r*10,7,7,2,c);}
   case "armor"->{line(g,cx,y+4,x+s-5,y+9,c,2);line(g,x+s-5,y+9,x+s-8,y+s-7,c,2);line(g,x+s-8,y+s-7,cx,y+s-3,c,2);line(g,cx,y+s-3,x+7,y+s-7,c,2);line(g,x+7,y+s-7,x+5,y+9,c,2);line(g,x+5,y+9,cx,y+4,c,2);}
   default->apexMark(g,x+3,y+3,s-6,c);
  }
 }
 private void apexMark(GuiGraphics g,int x,int y,int s,int c){line(g,x+2,y+s-2,x+s/2,y+2,c,3);line(g,x+s/2,y+2,x+s-2,y+s-2,c,3);line(g,x+s/4,y+s*2/3,x+s*3/4,y+s*2/3,c,2);}
 private void line(GuiGraphics g,int x1,int y1,int x2,int y2,int c,int t){int n=Math.max(Math.abs(x2-x1),Math.abs(y2-y1)),r=Math.max(1,t);if(n==0){g.fill(x1,y1,x1+r,y1+r,c);return;}for(int i=0;i<=n;i++){int a=x1+(x2-x1)*i/n,b=y1+(y2-y1)*i/n;g.fill(a-r/2,b-r/2,a-r/2+r,b-r/2+r,c);}}
 private void rounded(GuiGraphics g,int x,int y,int w,int h,int r,int c){if(w<=0||h<=0)return;r=Math.max(0,Math.min(r,Math.min(w,h)/2));for(int row=0;row<h;row++){int e=Math.min(row,h-1-row),in=e<r?(int)Math.ceil(r-Math.sqrt(Math.max(0,r*r-(r-e)*(r-e)))):0;if(w-in*2>0)g.fill(x+in,y+row,x+w-in,y+row+1,c);}}
 private void outline(GuiGraphics g,int x,int y,int w,int h,int r,int c){if(w<=0||h<=0)return;g.fill(x+r,y,x+w-r,y+1,c);g.fill(x+r,y+h-1,x+w-r,y+h,c);g.fill(x,y+r,x+1,y+h-r,c);g.fill(x+w-1,y+r,x+w,y+h-r,c);}
 private int alpha(int c,int a){return(Math.max(0,Math.min(255,a))<<24)|(c&0xffffff);}
 private void hit(String a,int x,int y,int w,int h){hits.add(new Hit(a,x,y,w,h));}
 private boolean inside(double mx,double my,int x,int y,int w,int h){return mx>=x&&my>=y&&mx<x+w&&my<y+h&&w>0&&h>0;}
 private String shortName(String s){return switch(s){case "Liquid Glass"->"LIQUID";case "Glassmorphism"->"GLASS";case "Neumorphism"->"NEUMORPH";case "Skeuomorphism"->"SKEUO";case "Flat Design"->"FLAT";case "Material Design"->"MATERIAL";case "Claymorphism"->"CLAY";case "Aurora UI"->"AURORA";case "Holographic UI"->"HOLO";default->"FROST";};}
 private void activate(String a){
  if(a.startsWith("page:")){page=Integer.parseInt(a.substring(5));renaming=false;return;}
  if(a.startsWith("home:")){page=Integer.parseInt(a.substring(5))+1;return;}
  if(a.equals("close")){onClose();return;}
  if(a.startsWith("preset:")){int i=Integer.parseInt(a.substring(7));VisualSettings.applyPreset(i);status="APPLIED  /  "+VisualSettings.PRESETS[i].toUpperCase(Locale.ROOT);}
  else if(a.startsWith("swatch:"))VisualSettings.theme.accent=SWATCH[Integer.parseInt(a.substring(7))];
  else if(a.equals("gradient"))VisualSettings.theme.gradient=!VisualSettings.theme.gradient;
  else if(a.startsWith("hud:")){int i=Integer.parseInt(a.substring(4));VisualSettings.hudVisible[i]=!VisualSettings.hudVisible[i];}
  else if(a.equals("hud-edit")){Minecraft c=Minecraft.getInstance();c.setScreen(null);ApexHud.toggleEditMode(c);}
  else if(a.equals("hud-reset")){for(int i=0;i<7;i++){VisualSettings.hudX[i]=12;VisualSettings.hudY[i]=12+i*25;}}
  else if(a.equals("hand:main"))offhand=false;
  else if(a.equals("hand:off"))offhand=true;
  else if(a.equals("slow-swing"))VisualSettings.slowSwing=!VisualSettings.slowSwing;
  else if(a.equals("view-reset")){if(offhand){VisualSettings.viewmodelOffX=VisualSettings.viewmodelOffY=VisualSettings.viewmodelOffZ=VisualSettings.viewmodelOffPitch=VisualSettings.viewmodelOffYaw=VisualSettings.viewmodelOffRoll=0;VisualSettings.viewmodelOffScale=1;}else{VisualSettings.viewmodelMainX=VisualSettings.viewmodelMainY=VisualSettings.viewmodelMainZ=VisualSettings.viewmodelMainPitch=VisualSettings.viewmodelMainYaw=VisualSettings.viewmodelMainRoll=0;VisualSettings.viewmodelMainScale=1;}VisualSettings.swingTravel=.16f;VisualSettings.swingSpeed=1;VisualSettings.slowSwing=false;}
  else if(a.startsWith("motion:")){int i=Integer.parseInt(a.substring(7));if(i==0)VisualSettings.reduceMotion=!VisualSettings.reduceMotion;if(i==1)VisualSettings.animatedBackdrop=!VisualSettings.animatedBackdrop;if(i==2)VisualSettings.menuVignette=!VisualSettings.menuVignette;}
  else if(a.equals("motion-reset")){VisualSettings.reduceMotion=false;VisualSettings.animatedBackdrop=true;VisualSettings.menuVignette=true;}
  else if(a.equals("save")){String n=safeName(VisualSettings.theme.name);VisualSettings.theme.name=n;VisualSettings.savedThemes.put(n,VisualSettings.theme.copy());status="THEME SAVED / "+n.toUpperCase(Locale.ROOT);}
  else if(a.equals("duplicate")){var t=VisualSettings.theme.copy();t.name=safeName(t.name+" Copy");VisualSettings.theme=t;VisualSettings.savedThemes.put(t.name,t.copy());status="THEME DUPLICATED";}
  else if(a.equals("rename")){renaming=true;nameBuffer=VisualSettings.theme.name;status="TYPE A NAME AND PRESS ENTER";}
  else if(a.equals("export")){Minecraft.getInstance().keyboardHandler.setClipboard(GSON.toJson(VisualSettings.theme));status="THEME JSON COPIED TO CLIPBOARD";}
  else if(a.equals("import")){try{var t=GSON.fromJson(Minecraft.getInstance().keyboardHandler.getClipboard(),VisualSettings.Theme.class);if(t==null)throw new IllegalArgumentException();VisualSettings.theme=t;status="THEME IMPORTED";}catch(Exception e){status="IMPORT FAILED / INVALID THEME JSON";}}
  else if(a.equals("reset")){int index=0;for(int i=0;i<10;i++)if(VisualSettings.PRESETS[i].equals(VisualSettings.theme.style))index=i;VisualSettings.applyPreset(index);status="PRESET RESTORED";}
  else if(a.startsWith("profile:")){var t=VisualSettings.savedThemes.get(a.substring(8));if(t!=null){VisualSettings.theme=t.copy();status="PROFILE LOADED";}}
  ClientConfig.save();
 }
 private String safeName(String s){String n=s==null?"Custom Theme":s.trim().replaceAll("[\\r\\n\\t]"," ");if(n.isBlank())n="Custom Theme";return n.length()>24?n.substring(0,24):n;}
 private void sliderChange(String action,double mx){
  Hit h=null;for(Hit v:hits)if(v.action.equals(action)){h=v;break;}if(h==null)return;
  float p=(float)Math.max(0,Math.min(1,(mx-h.x)/(double)Math.max(1,h.w)));
  if(action.startsWith("theme:")){String prop=action.substring(6);float val=themeMin(prop)+p*(themeMax(prop)-themeMin(prop));switch(prop){case "opacity"->VisualSettings.theme.opacity=val;case "frost"->VisualSettings.theme.frost=val;case "radius"->VisualSettings.theme.radius=val;case "glow"->VisualSettings.theme.glow=val;case "animation"->VisualSettings.theme.animation=val;case "spacing"->VisualSettings.theme.spacing=val;case "scale"->VisualSettings.theme.scale=val;case "border"->VisualSettings.theme.border=val;case "icon"->VisualSettings.theme.iconScale=val;case "shadow"->VisualSettings.theme.shadow=val;}}
  else if(action.startsWith("view:")){String[] a=action.split(":");setView(a[1],Float.parseFloat(a[2])+p*(Float.parseFloat(a[3])-Float.parseFloat(a[2])));}
 }
 @Override public boolean mouseClicked(MouseButtonEvent event,boolean doubleClick){
  double mx=event.x(),my=event.y();if(event.button()!=GLFW.GLFW_MOUSE_BUTTON_LEFT)return super.mouseClicked(event,doubleClick);
  for(int i=hits.size()-1;i>=0;i--){Hit h=hits.get(i);if(!inside(mx,my,h.x,h.y,h.w,h.h))continue;if(h.action.startsWith("theme:")||h.action.startsWith("view:")){activeSlider=h.action;sliderChange(activeSlider,mx);}else activate(h.action);return true;}
  if(renaming){renaming=false;commitName();return true;}return true;
 }
 @Override public boolean mouseDragged(MouseButtonEvent event,double deltaX,double deltaY){
  if(activeSlider!=null&&event.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT){sliderChange(activeSlider,event.x()+deltaX);return true;}
  return super.mouseDragged(event,deltaX,deltaY);
 }
 @Override public boolean mouseReleased(MouseButtonEvent event){
  if(activeSlider!=null&&event.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT){activeSlider=null;ClientConfig.save();return true;}
  return super.mouseReleased(event);
 }
 @Override public boolean keyPressed(KeyEvent event){
  int key=event.key();
  if(renaming){if(key==GLFW.GLFW_KEY_ENTER||key==GLFW.GLFW_KEY_KP_ENTER){renaming=false;commitName();return true;}if(key==GLFW.GLFW_KEY_BACKSPACE&&!nameBuffer.isEmpty()){nameBuffer=nameBuffer.substring(0,nameBuffer.length()-1);return true;}if(key==GLFW.GLFW_KEY_ESCAPE){renaming=false;return true;}}
  if(key==GLFW.GLFW_KEY_ESCAPE){onClose();return true;}return super.keyPressed(event);
 }
 @Override public boolean charTyped(CharacterEvent event){
  int codePoint=event.codepoint();if(renaming&&Character.isValidCodePoint(codePoint)&&!Character.isISOControl(codePoint)&&nameBuffer.length()<24){nameBuffer+=new String(Character.toChars(codePoint));return true;}
  return super.charTyped(event);
 }
 private void commitName(){VisualSettings.theme.name=safeName(nameBuffer);ClientConfig.save();status="PROFILE RENAMED";}
 @Override public void onClose(){ClientConfig.save();Minecraft.getInstance().setScreen(null);}
}
