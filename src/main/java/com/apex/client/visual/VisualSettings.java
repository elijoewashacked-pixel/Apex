package com.apex.client.visual;

import java.util.LinkedHashMap;
import java.util.Map;

/** Presentation settings only. No gameplay modules are represented here. */
public final class VisualSettings {
    public static final String[] PRESETS={"Liquid Glass","Glassmorphism","Neumorphism","Skeuomorphism","Flat Design","Material Design","Claymorphism","Aurora UI","Holographic UI","Frosted Glass UI"};
    public static final String[] WIDGET_NAMES={"FPS","Ping","Coordinates","Server TPS","Direction","Keystrokes","Armor"};
    public static final int HUD_WIDGET_COUNT=WIDGET_NAMES.length;
    public static Theme theme=Theme.preset(0);
    public static final Map<String,Theme> savedThemes=new LinkedHashMap<>();
    public static boolean[] hudVisible={true,true,true,false,true,false,false};
    public static int[] hudX={12,12,12,12,12,110,110},hudY={12,34,56,78,100,12,64};

    /** Per-widget HUD presentation. A zero colour means inherit the theme. */
    public static boolean[] hudBackground={false,false,false,false,false,false,false};
    public static boolean[] hudDynamicColor={false,false,false,false,false,false,false};
    public static boolean[] hudFade={true,true,true,true,true,true,true};
    public static int[] hudColor={0,0,0,0,0,0,0};

    public static float viewmodelMainX,viewmodelMainY,viewmodelMainZ,viewmodelMainPitch,viewmodelMainYaw,viewmodelMainRoll;
    public static float viewmodelOffX,viewmodelOffY,viewmodelOffZ,viewmodelOffPitch,viewmodelOffYaw,viewmodelOffRoll;
    public static float viewmodelMainScale=1,viewmodelOffScale=1,swingSpeed=1,swingTravel=.16f;
    public static boolean slowSwing,reduceMotion,animatedBackdrop=true,menuVignette=true;

    private VisualSettings(){}
    public static void applyPreset(int i){theme=Theme.preset(Math.max(0,Math.min(PRESETS.length-1,i)));}
    public static float clamp(float v,float min,float max,float fallback){return Float.isFinite(v)?Math.max(min,Math.min(max,v)):fallback;}

    public static void sanitize(){
        if(theme==null)theme=Theme.preset(0);
        theme.opacity=clamp(theme.opacity,.25f,.98f,.82f);theme.frost=clamp(theme.frost,0,1,.55f);theme.radius=clamp(theme.radius,2,26,14);
        theme.border=clamp(theme.border,0,3,1);theme.glow=clamp(theme.glow,0,1,.4f);theme.animation=clamp(theme.animation,.08f,1,.32f);
        theme.spacing=clamp(theme.spacing,.7f,1.5f,1);theme.scale=clamp(theme.scale,.75f,1.25f,1);theme.iconScale=clamp(theme.iconScale,.7f,1.4f,1);theme.shadow=clamp(theme.shadow,0,1,.55f);
        if(theme.name==null||theme.name.isBlank())theme.name=theme.style==null?"Custom":theme.style;
        if(theme.style==null||theme.style.isBlank())theme.style=PRESETS[0];
        for(int i=0;i<HUD_WIDGET_COUNT;i++){
            hudX[i]=Math.max(0,Math.min(16384,hudX[i]));hudY[i]=Math.max(0,Math.min(16384,hudY[i]));
            if(hudColor[i]!=0)hudColor[i]=0xFF000000|(hudColor[i]&0xFFFFFF);
        }
        viewmodelMainX=clamp(viewmodelMainX,-1.5f,1.5f,0);viewmodelMainY=clamp(viewmodelMainY,-1.5f,1.5f,0);viewmodelMainZ=clamp(viewmodelMainZ,-1.5f,1.5f,0);
        viewmodelMainPitch=clamp(viewmodelMainPitch,-180,180,0);viewmodelMainYaw=clamp(viewmodelMainYaw,-180,180,0);viewmodelMainRoll=clamp(viewmodelMainRoll,-180,180,0);viewmodelMainScale=clamp(viewmodelMainScale,.5f,2,1);
        viewmodelOffX=clamp(viewmodelOffX,-1.5f,1.5f,0);viewmodelOffY=clamp(viewmodelOffY,-1.5f,1.5f,0);viewmodelOffZ=clamp(viewmodelOffZ,-1.5f,1.5f,0);
        viewmodelOffPitch=clamp(viewmodelOffPitch,-180,180,0);viewmodelOffYaw=clamp(viewmodelOffYaw,-180,180,0);viewmodelOffRoll=clamp(viewmodelOffRoll,-180,180,0);viewmodelOffScale=clamp(viewmodelOffScale,.5f,2,1);
        swingSpeed=clamp(swingSpeed,.25f,3,1);swingTravel=clamp(swingTravel,0,.30f,.16f);
    }

    public static final class Theme {
        public String name="Liquid Glass",style="Liquid Glass";
        public int accent=0xFF69E4F4,secondary=0xFF9B7BFF,surface=0xFF101B2B,text=0xFFF3F7FC;
        public float opacity=.82f,frost=.55f,radius=14,border=1,glow=.42f,animation=.32f,spacing=1,scale=1,iconScale=1,shadow=.55f;
        public boolean gradient=true,glossy=true;
        public Theme copy(){Theme t=new Theme();t.name=name;t.style=style;t.accent=accent;t.secondary=secondary;t.surface=surface;t.text=text;t.opacity=opacity;t.frost=frost;t.radius=radius;t.border=border;t.glow=glow;t.animation=animation;t.spacing=spacing;t.scale=scale;t.iconScale=iconScale;t.shadow=shadow;t.gradient=gradient;t.glossy=glossy;return t;}
        public static Theme preset(int n){
            Theme t=new Theme();int i=Math.max(0,Math.min(PRESETS.length-1,n));t.name=PRESETS[i];t.style=PRESETS[i];
            switch(i){
                case 1->{t.accent=0xFF9C8CFF;t.secondary=0xFF6DE5DA;t.surface=0xFF182136;t.opacity=.66f;t.frost=.82f;t.radius=18;t.border=1.2f;t.glow=.35f;t.shadow=.42f;}
                case 2->{t.accent=0xFF8AC9D8;t.secondary=0xFFB9A8FF;t.surface=0xFF252C3A;t.opacity=.98f;t.frost=.12f;t.radius=17;t.border=.4f;t.glow=.12f;t.shadow=.82f;}
                case 3->{t.accent=0xFFFFC77A;t.secondary=0xFF89BDEB;t.surface=0xFF202A3A;t.opacity=.96f;t.frost=.2f;t.radius=8;t.border=1.8f;t.glow=.18f;t.shadow=.7f;}
                case 4->{t.accent=0xFF74D9EF;t.secondary=0xFFB4C8D8;t.surface=0xFF111A27;t.opacity=.98f;t.frost=0;t.radius=3;t.border=0;t.glow=0;t.shadow=0;t.gradient=false;t.glossy=false;}
                case 5->{t.accent=0xFF82A9FF;t.secondary=0xFFB2C8FF;t.surface=0xFF1C2535;t.opacity=.98f;t.frost=.1f;t.radius=12;t.border=.5f;t.glow=.14f;t.shadow=.68f;}
                case 6->{t.accent=0xFFFF9BCB;t.secondary=0xFF9E9BFF;t.surface=0xFF28263A;t.opacity=.96f;t.frost=.18f;t.radius=23;t.border=1;t.glow=.22f;t.shadow=.78f;}
                case 7->{t.accent=0xFF69F0C6;t.secondary=0xFF9F87FF;t.surface=0xFF111C2E;t.opacity=.79f;t.frost=.68f;t.radius=18;t.border=1;t.glow=.58f;t.shadow=.5f;}
                case 8->{t.accent=0xFF59E7FF;t.secondary=0xFFFF72CB;t.surface=0xFF10192D;t.opacity=.83f;t.frost=.48f;t.radius=12;t.border=1.6f;t.glow=.72f;t.shadow=.62f;}
                case 9->{t.accent=0xFF9EDBFF;t.secondary=0xFFBAA4FF;t.surface=0xFF1A2638;t.opacity=.74f;t.frost=.94f;t.radius=16;t.border=1.1f;t.glow=.22f;t.shadow=.46f;}
                default->{t.accent=0xFF69E4F4;t.secondary=0xFF9B7BFF;t.surface=0xFF101B2B;t.opacity=.82f;t.frost=.55f;t.radius=14;t.border=1;t.glow=.42f;t.shadow=.55f;}
            }return t;
        }
    }
}
