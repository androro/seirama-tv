package app.seirama.tv;

import static app.seirama.tv.MaterialPalette.*;

public final class ThemeDesignTest {
    private static void check(boolean ok,String message){
        if(!ok)throw new AssertionError(message);
    }
    private static double linear(int c){
        double x=(c&255)/255.0;
        return x<=.04045?x/12.92:Math.pow((x+.055)/1.055,2.4);
    }
    private static double light(int c){
        return .2126*linear(c>>16)+.7152*linear(c>>8)+.0722*linear(c);
    }
    private static void readable(int bg,int fg){
        double a=light(bg)+.05,b=light(fg)+.05;
        check(Math.max(a/b,b/a)>=4.5,"Contrast "+Integer.toHexString(bg)+" / "+Integer.toHexString(fg));
    }
    private static void neoPalette(){
        NeoPalette day=NeoPalette.forNight(false),night=NeoPalette.forNight(true);
        check(day.card==0xFFFFFFFF && day.background==0xFFF5EEDB,"Paper and white cards");
        check(night.background==0xFF1A191F && night.text==0xFFFFF9E9,"Dark palette preserved");
        check(day.face(0xFFFFF9E9)==day.card && night.face(0xFFFFF9E9)==night.card,"Card roles");
        check(day.face(0xFFFFD633)==0xFFFFD633 && night.face(0xFFFFD633)==0xFFFFD633,"Focus yellow");
        for(NeoPalette p:NeoPalette.values()){
            readable(p.background,p.text);
            readable(p.background,p.muted);
            readable(p.background,p.alert);
            readable(p.stripe,p.text);
            readable(p.card,0xFF101013);
            readable(p.card,0xFF514D55);
        }
        for(ThemeDesign style:ThemeDesign.values()){
            check(NeoPalette.followsMode(style,false)==(style==ThemeDesign.NEO),"Separate theme palettes");
            check(!NeoPalette.followsMode(style,true),"Keep player dim");
        }
    }
    public static void main(String[] args){
        neoPalette();
        check(ThemeDesign.from(NEO)==ThemeDesign.NEO,"Neo preference");
        check(ThemeDesign.from(YOU)==ThemeDesign.YOU,"You preference");
        check(ThemeDesign.from(EXPRESSIVE)==ThemeDesign.EXPRESSIVE,"Expressive preference");
        check(ThemeDesign.from(valid(0,-1))==ThemeDesign.EXPRESSIVE,"Default style");
        for(int shape=0;shape<3;shape++){
            check(ThemeDesign.NEO.radius(shape)==6,"Legacy geometry");
            check(ThemeDesign.YOU.radius(shape)<ThemeDesign.EXPRESSIVE.radius(shape),"Distinct geometry");
        }
        for(ThemeDesign design:ThemeDesign.values()){
            for(boolean dark:new boolean[]{false,true})for(int seed:PALETTE){
                int a=design==ThemeDesign.NOTHING?MONO:tone(seed,1);
                int ink=0xFF101013,fg=text(a,dark),accent=primary(a,dark);
                int expected=design==ThemeDesign.NEO?ink:design==ThemeDesign.NOTHING?fg:accent;
                check(design.githubTint(false,ink,fg,accent)==expected,"GitHub theme color");
                check(design.githubTint(true,ink,fg,accent)==ink,"GitHub focus color");
                check(design.githubTint(false,ink,fg,accent)==expected,"GitHub color restored");
            }
            for(int mode=0;mode<3;mode++){
                Spring s=design.spring(mode,0);
                s.target=1;
                for(int frame=0;frame<120;frame++)s.step(1f/30);
                check(s.settled() && s.value==1,"Focus settles");
            }
            for(int seed:PALETTE)for(int strength=0;strength<3;strength++){
                int a=tone(seed,strength);
                int monitorSeed=design==ThemeDesign.NOTHING?MONO:a;
                readable(design.monitorBadge(monitorSeed,0xFF87DBEB),0xFF101013);
                for(boolean dark:new boolean[]{true,false}){
                    int tile=design.monitorTile(monitorSeed,dark);
                    int label=design.material?text(monitorSeed,dark):0xFF101013;
                    readable(tile,label);
                    readable(tile,mix(label,tile,.18f));
                    readable(tile,design.material?primary(monitorSeed,dark):label);
                }
                if(!design.material){
                    check(design.panel(0xFFFFD633,a)==0xFFFFD633,"Neo yellow");
                    check(design.panel(0xFF302D39,a)==0xFF302D39,"Neo lyrics");
                    continue;
                }
                readable(design.panel(0xFF302D39,a),a);
                readable(design.panel(0xFF302D39,a),0xFFFFF9E9);
                readable(design.panel(0xFFFFF9E9,a),0xFF101013);
                readable(design.panel(0xFFFFD633,a),0xFF101013);
                readable(design.emphasis(a),0xFFFFFFFF);
                readable(design.container(a),design.emphasis(a));
                readable(design.raised(a,true),text(a,true));
                readable(design.raised(a,false),text(a,false));
            }
        }
        System.out.println("ThemeDesignTest OK");
    }
}
