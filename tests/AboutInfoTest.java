package app.seirama.tv;

public final class AboutInfoTest {
    public static void main(String[] args){
        assert AboutInfo.url(AboutInfo.UPSTREAM).equals("https://github.com/simbasjungles/free-my-tv");
        for(String bad:new String[]{null,"","owner","../project","user/repo?token=value","a/b/c","a/b#x","https://other.site"})
            assert AboutInfo.url(bad).isEmpty();
        for(String name:new String[]{AboutInfo.UPSTREAM,"androro/seirama-tv","a".repeat(39)+"/"+"q".repeat(100)}){
            String link=AboutInfo.url(name);
            assert link.equals("https://github.com/"+name);
            boolean[][] qr=Qr.encode(link);
            assert qr.length<=57 && qr[0][0] && qr[0][qr.length-1] && qr[qr.length-1][0];
        }
        assert AboutInfo.SOCIABUZZ.equals("https://sociabuzz.com/androro/tribe");
        assert AboutInfo.publicLink(AboutInfo.SOCIABUZZ);
        assert Qr.encode(AboutInfo.SOCIABUZZ).length<=57;
        assert AboutInfo.QR_RECIPIENT.equals("LuminVer") && AboutInfo.POSTER_RECIPIENT.equals("LuminVer - Art");
        assert AboutInfo.profile(AboutInfo.CREATOR).equals("https://github.com/androro");
        assert AboutInfo.profile("a/b").isEmpty() && AboutInfo.issues("").isEmpty();
        assert AboutInfo.issues("androro/seirama-tv").equals("https://github.com/androro/seirama-tv/issues/new");
        for(String link:new String[]{"",null,"http://host/path","https://host/path?secret=x","javascript:test","https://a/"+"x".repeat(200)})
            assert !AboutInfo.publicLink(link);
        for(String link:new String[]{AboutInfo.profile("androro"),AboutInfo.issues("androro/seirama-tv"),
                AboutInfo.url(AboutInfo.UPSTREAM),"https://github.com/"+"a".repeat(39)+"/"+"r".repeat(100)+"/graphs/contributors"}){
            assert AboutInfo.publicLink(link);
            assert Qr.encode(link).length<=57;
        }
        assert AboutInfo.build("0.5.4",false).equals("Debug");
        assert AboutInfo.build("0.5.4-beta1",true).equals("Beta");
        assert AboutInfo.build("0.5.4",true).equals("Release");
        String[] arm={"arm64-v8a","armeabi-v7a"};
        assert AboutInfo.architecture(arm,true).equals("ARM64-V8A");
        assert AboutInfo.architecture(arm,false).equals("ARMEABI-V7A");
        assert AboutInfo.architecture(new String[]{},false).equals("32-bit");
        String legal="A".repeat(5999)+"\ud83d\udcfa\n"+"VideoLAN\n".repeat(2000);
        String[] pages=AboutInfo.pages(legal);
        assert pages.length>2 && legal.equals(String.join("",pages));
        for(String page:pages)assert page.length()<=6000 && !Character.isLowSurrogate(page.charAt(0));
        assert AboutInfo.pages("MIT").length==1;
        AboutInfo.Taps taps=new AboutInfo.Taps();
        for(int i=0;i<6;i++)assert !taps.press(100*i);
        assert !taps.press(3000);
        taps.reset();
        for(int i=0;i<6;i++)assert !taps.press(4000+i*120);
        assert taps.press(4900);
        assert !taps.press(5000);
        System.out.println("About: public URLs, QR size, focus reset and seven presses OK");
    }
}
