package app.seirama.tv;

import java.util.*;

/** Shared with the Android-free models. Only UI labels belong here, never provider or user content. */
final class Labels {
    private static volatile Map<String,String> translations=Collections.emptyMap();
    static volatile Locale locale=Locale.US;
    private static final Map<String[],String[]> lists=new IdentityHashMap<>();

    static String language(String tag){
        if(tag==null)return "en";
        String code=tag.trim().toLowerCase(Locale.ROOT).split("[-_]",2)[0];
        return code.equals("in") || code.equals("id")?"id":"en";
    }
    static String key(String value){return value;}
    static String tr(String key){return value(key);}
    static String value(String key){
        String translated=translations.get(key);
        if(translated!=null)return translated;
        int bar=key.indexOf('|');
        return bar<0?key:key.substring(bar+1);
    }
    // Fixed option lists can be loaded before preferences or reused after an in-app language switch.
    static synchronized String[] options(String[] keys){
        String[] display=new String[keys.length];
        lists.put(keys,display);
        fill(keys,display);
        return display;
    }
    static String[][] options(String[][] rows){
        for(int i=0;i<rows.length;i++)rows[i]=options(rows[i]);
        return rows;
    }
    private static void fill(String[] keys,String[] display){
        for(int i=0;i<keys.length;i++)display[i]=value(keys[i]);
    }
    static synchronized void use(Map<String,String> catalogue,Locale active){
        translations=catalogue;
        for(Map.Entry<String[],String[]> e:lists.entrySet())fill(e.getKey(),e.getValue());
        locale=active;
    }
    private Labels(){}
}
