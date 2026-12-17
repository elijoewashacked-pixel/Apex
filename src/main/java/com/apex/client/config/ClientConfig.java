package com.apex.client.config;

import com.apex.client.visual.VisualSettings;
import com.google.gson.*;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;
import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** Local configuration for visual preferences and named theme profiles only. */
public final class ClientConfig {
    private static final Gson GSON=new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE=FabricLoader.getInstance().getConfigDir().resolve("apex-client.json");
    private static final Type THEME_MAP=new TypeToken<LinkedHashMap<String,VisualSettings.Theme>>(){}.getType();
    private ClientConfig(){}
    public static void save(){
        try{
            VisualSettings.sanitize();Files.createDirectories(FILE.getParent());JsonObject r=new JsonObject();
            r.add("theme",GSON.toJsonTree(VisualSettings.theme));r.add("savedThemes",GSON.toJsonTree(VisualSettings.savedThemes));
            r.add("hudVisible",GSON.toJsonTree(VisualSettings.hudVisible));r.add("hudX",GSON.toJsonTree(VisualSettings.hudX));r.add("hudY",GSON.toJsonTree(VisualSettings.hudY));
            r.add("hudBackground",GSON.toJsonTree(VisualSettings.hudBackground));
            r.add("hudDynamicColor",GSON.toJsonTree(VisualSettings.hudDynamicColor));
            r.add("hudFade",GSON.toJsonTree(VisualSettings.hudFade));
            r.add("hudColor",GSON.toJsonTree(VisualSettings.hudColor));
            String[] f={"viewmodelMainX","viewmodelMainY","viewmodelMainZ","viewmodelMainPitch","viewmodelMainYaw","viewmodelMainRoll","viewmodelMainScale","viewmodelOffX","viewmodelOffY","viewmodelOffZ","viewmodelOffPitch","viewmodelOffYaw","viewmodelOffRoll","viewmodelOffScale","swingSpeed","swingTravel"};
            float[] v={VisualSettings.viewmodelMainX,VisualSettings.viewmodelMainY,VisualSettings.viewmodelMainZ,VisualSettings.viewmodelMainPitch,VisualSettings.viewmodelMainYaw,VisualSettings.viewmodelMainRoll,VisualSettings.viewmodelMainScale,VisualSettings.viewmodelOffX,VisualSettings.viewmodelOffY,VisualSettings.viewmodelOffZ,VisualSettings.viewmodelOffPitch,VisualSettings.viewmodelOffYaw,VisualSettings.viewmodelOffRoll,VisualSettings.viewmodelOffScale,VisualSettings.swingSpeed,VisualSettings.swingTravel};
            for(int i=0;i<f.length;i++)r.addProperty(f[i],v[i]);
            r.addProperty("slowSwing",VisualSettings.slowSwing);r.addProperty("reduceMotion",VisualSettings.reduceMotion);r.addProperty("animatedBackdrop",VisualSettings.animatedBackdrop);r.addProperty("menuVignette",VisualSettings.menuVignette);
            Path tmp=FILE.resolveSibling(FILE.getFileName()+".tmp");Files.writeString(tmp,GSON.toJson(r));
            try{Files.move(tmp,FILE,java.nio.file.StandardCopyOption.REPLACE_EXISTING,java.nio.file.StandardCopyOption.ATOMIC_MOVE);}catch(IOException ignored){Files.move(tmp,FILE,java.nio.file.StandardCopyOption.REPLACE_EXISTING);}
        }catch(Exception ignored){}
    }
    public static void load(){
        if(!Files.exists(FILE)){VisualSettings.sanitize();save();return;}
        try{
            JsonObject r=JsonParser.parseString(Files.readString(FILE)).getAsJsonObject();
            if(r.has("theme")&&r.get("theme").isJsonObject()){VisualSettings.Theme t=GSON.fromJson(r.get("theme"),VisualSettings.Theme.class);if(t!=null)VisualSettings.theme=t;}
            if(r.has("savedThemes")){Map<String,VisualSettings.Theme> m=GSON.fromJson(r.get("savedThemes"),THEME_MAP);if(m!=null){VisualSettings.savedThemes.clear();VisualSettings.savedThemes.putAll(m);}}
            readBooleans(r.get("hudVisible"),VisualSettings.hudVisible);readInts(r.get("hudX"),VisualSettings.hudX);readInts(r.get("hudY"),VisualSettings.hudY);
            readBooleans(r.get("hudBackground"),VisualSettings.hudBackground);
            readBooleans(r.get("hudDynamicColor"),VisualSettings.hudDynamicColor);
            readBooleans(r.get("hudFade"),VisualSettings.hudFade);
            readInts(r.get("hudColor"),VisualSettings.hudColor);
            if(!r.has("hudVisible")){
                String[] keys={"hudShowFps","hudShowPing","hudShowCoordinates","hudShowTps","hudShowDirection","hudShowKeystrokes","hudShowArmor"};
                boolean[] defaults={true,true,true,false,true,false,false};
                for(int i=0;i<keys.length;i++)VisualSettings.hudVisible[i]=bool(r,keys[i],defaults[i]);
            }
            if(r.has("hudWidgetX")&&r.get("hudWidgetX").isJsonArray()){
                JsonArray ox=r.getAsJsonArray("hudWidgetX"),oy=r.has("hudWidgetY")&&r.get("hudWidgetY").isJsonArray()?r.getAsJsonArray("hudWidgetY"):new JsonArray();
                for(int i=0;i<VisualSettings.HUD_WIDGET_COUNT;i++){int n=i+1;if(ox.size()>n)VisualSettings.hudX[i]=ox.get(n).getAsInt();if(oy.size()>n)VisualSettings.hudY[i]=oy.get(n).getAsInt();}
            }
            String[] fields={"viewmodelMainX","viewmodelMainY","viewmodelMainZ","viewmodelMainPitch","viewmodelMainYaw","viewmodelMainRoll","viewmodelMainScale","viewmodelOffX","viewmodelOffY","viewmodelOffZ","viewmodelOffPitch","viewmodelOffYaw","viewmodelOffRoll","viewmodelOffScale","swingSpeed","swingTravel"};
            float[] defaults={0,0,0,0,0,0,1,0,0,0,0,0,0,1,1,.16f};
            float[] values=new float[fields.length];for(int i=0;i<fields.length;i++)values[i]=number(r,fields[i],i==14?number(r,"viewmodelSwingSpeed",defaults[i]):defaults[i]);
            VisualSettings.viewmodelMainX=values[0];VisualSettings.viewmodelMainY=values[1];VisualSettings.viewmodelMainZ=values[2];VisualSettings.viewmodelMainPitch=values[3];VisualSettings.viewmodelMainYaw=values[4];VisualSettings.viewmodelMainRoll=values[5];VisualSettings.viewmodelMainScale=values[6];
            VisualSettings.viewmodelOffX=values[7];VisualSettings.viewmodelOffY=values[8];VisualSettings.viewmodelOffZ=values[9];VisualSettings.viewmodelOffPitch=values[10];VisualSettings.viewmodelOffYaw=values[11];VisualSettings.viewmodelOffRoll=values[12];VisualSettings.viewmodelOffScale=values[13];VisualSettings.swingSpeed=values[14];VisualSettings.swingTravel=values[15];
            VisualSettings.slowSwing=bool(r,"slowSwing",bool(r,"viewmodelSlowSwing",false));VisualSettings.reduceMotion=bool(r,"reduceMotion",false);VisualSettings.animatedBackdrop=bool(r,"animatedBackdrop",true);VisualSettings.menuVignette=bool(r,"menuVignette",true);
            VisualSettings.sanitize();
        }catch(Exception ignored){}
    }
    private static void readBooleans(JsonElement e,boolean[] a){if(e==null||!e.isJsonArray())return;for(int i=0;i<Math.min(a.length,e.getAsJsonArray().size());i++)try{a[i]=e.getAsJsonArray().get(i).getAsBoolean();}catch(Exception ignored){}}
    private static void readInts(JsonElement e,int[] a){if(e==null||!e.isJsonArray())return;for(int i=0;i<Math.min(a.length,e.getAsJsonArray().size());i++)try{a[i]=e.getAsJsonArray().get(i).getAsInt();}catch(Exception ignored){}}
    private static float number(JsonObject r,String k,float d){try{return r.has(k)?r.get(k).getAsFloat():d;}catch(Exception e){return d;}}
    private static boolean bool(JsonObject r,String k,boolean d){try{return r.has(k)?r.get(k).getAsBoolean():d;}catch(Exception e){return d;}}
}
