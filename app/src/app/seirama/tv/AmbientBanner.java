package app.seirama.tv;

/** Presentation depends on elapsed time since Ambient started, never on track changes. */
final class AmbientBanner {
    static final String[] MODES=Labels.options(new String[]{Labels.key("5 sec"),Labels.key("10 sec"),Labels.key("30 sec"),Labels.key("Always show"),Labels.key("Disabled")});
    static final int[] DURATIONS={5000,10000,30000,-1,0};
    static final int DEVICE_Y=93,NETWORK_Y=136,CREDIT_Y=179,ICON_RIGHT=1834,TEXT_RIGHT=1784;
    private static final int FADE=850,LIFT=450;
    private static float smooth(float x){
        float f=Math.max(0,Math.min(1,x));
        return f*f*(3-2*f);
    }
    static float opacity(int ms,long elapsed){
        return ms<0?1:ms==0?0:smooth((ms-elapsed)/(float)FADE);
    }
    static float creditY(int ms,long elapsed){
        if(ms<0)return CREDIT_Y;
        if(ms==0)return DEVICE_Y;
        // Move only after the network row has faded out.
        return CREDIT_Y-(CREDIT_Y-DEVICE_Y)*smooth((elapsed-ms)/(float)LIFT);
    }
    private static String clean(String s){
        return s==null?"":s.replaceAll("[\\p{Cc}\\p{Cf}\\p{Zl}\\p{Zp}]","").trim();
    }
    static String device(String value,String model){
        String name=clean(value);
        if(name.isEmpty() || name.equalsIgnoreCase("null"))name=clean(model);
        return name.isEmpty()?"Android TV":name;
    }
    static String network(String raw){
        String s=clean(raw);
        if(s.length()>=2 && s.startsWith("\"") && s.endsWith("\""))s=clean(s.substring(1,s.length()-1));
        return s.isEmpty() || s.equalsIgnoreCase("<unknown ssid>") || s.equalsIgnoreCase("0x")
            ?Labels.tr("Wi-Fi connected"):s;
    }
}
