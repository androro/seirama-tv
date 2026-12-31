package app.seirama.tv;
import static app.seirama.tv.GalleryMode.*;

public final class GalleryModeTest {
    public static void main(String[] args){
        assert MaterialPalette.OPTIONS[0].length==6 && MaterialPalette.OPTIONS[0][5].equals("Anime");
        assert MaterialPalette.OPTIONS[0][4].equals("Gallery");
        assert MaterialPalette.valid(0,4)==4 && MaterialPalette.valid(0,5)==5 && MaterialPalette.valid(0,6)==2;
        assert AnimeMode.key(IDLE).equals("animeIdle") && AnimeMode.key(GLASS).equals("animeGlass");
        assert AnimeMode.accent(0,123)==123;
        for(int p=1;p<=5;p++)assert AnimeMode.accent(p,123)==AnimeMode.COLORS[p-1];
        boolean[] choices={true,true,true,true,false,false,false,false};
        for(int h=0;h<24;h++){
            int period=h<5 || h>=19?3:h<11?0:h<16?1:2;
            assert AnimeMode.period(h)==period;
            assert AnimeMode.choose(0,period,true,-1,choices,h)==period;
            assert AnimeMode.choose(1,period,true,0,choices,h)==0;
            assert AnimeMode.choose(2,period,true,1,choices,h)==1;
            assert AnimeMode.choose(3,period,false,2,choices,h)==3;
        }
        choices[5]=true;
        assert AnimeMode.choose(1,1,true,0,choices,0)==5;
        assert AnimeMode.choose(0,1,true,1,choices,1)==5;
        assert AnimeMode.crop(.56f,true)<.3f && AnimeMode.crop(.56f,false)==.5f && AnimeMode.crop(1.78f,true)==.5f;
        assert AnimeMode.source(4)==AnimeMode.ONLINE;
        assert AnimeMode.downloads(4,0)==AnimeMode.WALL && AnimeMode.downloads(1,0)==AnimeMode.PEPPER;
        for(int providers=1;providers<=3;providers++){
            assert AnimeMode.downloads(1,providers)==providers;
            for(int offline:new int[]{0,2,3})assert AnimeMode.downloads(offline,providers)==0;
        }
        assert AnimeMode.selection(0,0)==AnimeMode.BOTH;
        assert AnimeMode.attribution("Yuumei",true).equals("Yuumei • Wallhaven");
        assert AnimeMode.attribution("David Revoy",false).equals("David Revoy • Pepper&Carrot");
        assert AnimeMode.key(CAPTION).equals("animeCaption") && CAPTION.equals("galleryCaption");
        assert AnimeMode.key(FILENAME).equals("animeFilename");
        assert showCredit(ALWAYS,Long.MAX_VALUE) && !showCredit(HIDDEN,0);
        assert showCredit(BRIEF,0) && showCredit(BRIEF,9999) && !showCredit(BRIEF,10000);
        assert displayName("content://drive/photos/abc.png").equals("abc.png");
        assert displayName("private:photo.jpg").equals("photo.jpg");
        assert displayName(null).isEmpty();
        for(int h=0;h<24;h++){
            int period=AnimeMode.period(h);
            for(int last=0;last<4;last++){
                int next=AnimeMode.choose(0,period,true,last,choices,h);
                assert next>=0 && next!=last;
            }
        }
        assert !legacyFollow(true,ARTISTS,FOLLOW) && legacyFollow(false,ARTISTS,FOLLOW);
        assert !legacyFollow(false,CACHE,FOLLOW) && !legacyFollow(false,ARTISTS,FAVORITE);
        for(String key:new String[]{AnimeMode.TIME,AnimeMode.GROUP,AnimeMode.SOURCE,AnimeMode.FILES,AnimeMode.PROVIDERS,Wallhaven.CATEGORY}){
            assert AnimeMode.artKey(false,key).equals(key);
            assert !AnimeMode.artKey(true,key).equals(key);
        }
        assert AnimeMode.artKey(true,Wallhaven.CATEGORY).equals("saverAnimeWallCategory");
        assert AnimeMode.artKey(true,AnimeMode.FILES).equals("saverAnimeUris");
        assert !AnimeMode.key(FOLLOW_MUSIC).equals(FOLLOW_MUSIC);
        assert !AnimeMode.key(SEARCH).equals(SEARCH) && !AnimeMode.key(PAUSE).equals(PAUSE);
        assert remainingPause(50,50,30000)==30000;
        assert remainingPause(30049,50,30000)==1 && remainingPause(30050,50,30000)==0;
        assert remainingPause(60000,5000,30000)==0 && remainingPause(500,100,0)==Long.MAX_VALUE;
        for(int flags=0;flags<32;flags++){
            boolean enabled=(flags&1)!=0,allow=(flags&2)!=0,preview=(flags&4)!=0,visible=(flags&8)!=0,paused=(flags&16)!=0;
            assert GalleryArtists.maySearch(enabled,allow,preview,visible,paused)==(enabled && allow && !preview && visible && !paused);
        }
        assert AnimeMode.WALLHAVEN==4 && AnimeMode.SOURCES==5;
        java.util.Set<String> ids=new java.util.HashSet<>();
        long bytes=0;
        for(Wallhaven.Art art:Wallhaven.ART){
            assert ids.add(art.id) && art.id.matches("[a-z0-9]{6}");
            assert art.url.startsWith("https://w.wallhaven.cc/full/"+art.id.substring(0,2)+"/wallhaven-"+art.id+".");
            assert art.hash.matches("[A-F0-9]{64}") && art.size>0 && art.size<=6000000;
            assert Wallhaven.find(art.id)==art && Wallhaven.credits().contains(art.label());
            assert !art.matches(0,java.util.Collections.singleton(art.id));
            bytes+=art.size;
        }
        assert ids.size()==16 && bytes+AnimeLibrary.RESERVE<=Wallhaven.LIMIT && Wallhaven.TTL==2592000000L;
        for(int cat=0;cat<Wallhaven.CATEGORIES;cat++){
            assert Wallhaven.order(cat,ids,"",1,true).isEmpty();
            for(int h=0;h<4;h++){
                java.util.List<Wallhaven.Art> ordered=Wallhaven.order(cat,java.util.Collections.emptySet(),"",h,true);
                assert ordered.size()>=2;
                for(Wallhaven.Art art:ordered){
                    assert art.matches(cat,java.util.Collections.emptySet());
                    if(art.period==h)assert ordered.get(0).period==h;
                }
                String first=ordered.get(0).id;
                assert !Wallhaven.order(cat,java.util.Collections.emptySet(),first,h,true).get(0).id.equals(first);
                assert Wallhaven.order(cat,java.util.Collections.singleton(first),"",h,false).size()==ordered.size()-1;
            }
        }
        assert AnimeLibrary.REMOTE.length==4 && AnimeLibrary.HASH.length==4;
        for(String digest:AnimeLibrary.HASH)assert digest.matches("[A-F0-9]{64}");
        assert ThemeDesign.from(4)==ThemeDesign.GALLERY && MaterialPalette.DEFAULTS[0]==2;
        assert cache(CACHE) && !local(CACHE) && !cache(LOCAL) && local(LOCAL);
        assert cache(MIX) && local(MIX) && !cache(FIXED) && local(FIXED);
        assert !local(ONLINE) && cache(ONLINE);
        assert CACHE==0 && LOCAL==1 && MIX==2 && FIXED==3 && ONLINE==4 && ARTISTS==5;
        assert cache(ARTISTS) && !local(ARTISTS) && artists(ARTISTS) && artists(MIX);
        assert !artists(CACHE) && !artists(ONLINE) && !artists(LOCAL) && !artists(FIXED);
        assert valid(SOURCE,5,SOURCES)==ARTISTS && valid(SOURCE,6,SOURCES)==CACHE;
        assert follows(ARTISTS,FOLLOW) && !follows(ARTISTS,RANDOM) && !follows(ARTISTS,FAVORITE);
        assert !follows(MIX,FOLLOW) && !follows(CACHE,FOLLOW);
        assert GalleryArtists.accent(true,1,2,3)==3;
        assert GalleryArtists.accent(true,1,2,0)==2;
        assert GalleryArtists.accent(false,1,2,3)==1;
        assert landscape(0,"") && !landscape(2,"Artist") && !landscape(-1,"");
        assert SECONDS[0]==15 && SECONDS[3]==0 && MINUTES[0]==10 && DIM[0]==38;
        assert valid(EXPLORE,-1,2)==WALLPAPER && valid(EXPLORE,2,2)==WALLPAPER;
        assert valid(EXPLORE,POSTER,2)==POSTER;
        PosterFocus focus=new PosterFocus();
        assert focus.waitMs("a",0)==500 && focus.waitMs("a",499)==1;
        assert focus.waitMs("b",499)==500 && focus.waitMs("b",500)==499;
        assert focus.waitMs("b",999)==0 && focus.waitMs("b",1200)==0;
        assert focus.waitMs(null,1250)==500 && focus.waitMs(null,1750)==0;
        focus.waitMs("a",1800);focus.clear();
        assert focus.waitMs("a",2300)==500;
        assert AlbumField.fraction(0,PosterFocus.FADE)==0 && AlbumField.fraction(250,PosterFocus.FADE)==.5f;
        assert AlbumField.fraction(500,PosterFocus.FADE)==1;
        assert valid(SOURCE,-1,5)==CACHE && valid(SOURCE,5,5)==CACHE;
        assert valid(IDLE,-1,4)==0 && valid(SHADE,-1,3)==0;
        int fit=valid(FIT,-1,3);
        assert fit==ArtistBlend.FILL && valid(FIT,3,3)==fit;
        assert valid(FIT,ArtistBlend.BLENDED,3)==ArtistBlend.BLENDED;
        assert valid(FIT,ArtistBlend.CLASSIC,3)==ArtistBlend.CLASSIC;
        assert valid(FIT,ArtistBlend.FILL,3)==ArtistBlend.FILL;
        for(int width:new int[]{720,1080,1440,1920,2560})assert !ArtistBlend.needsFrame(fit,width,1080);
        assert ArtistBlend.needsFrame(ArtistBlend.BLENDED,1440,1080);
        assert ArtistBlend.needsFrame(ArtistBlend.CLASSIC,720,1080);
        assert next(0,-1,true,.9)==0 && next(1,0,true,.2)==0;
        for(int n=2;n<=100;n++)for(int last=0;last<n;last++){
            for(int s=0;s<10;s++){
                int i=next(n,last,true,s/10.);
                assert i>=0 && i<n && i!=last;
            }
            assert next(n,last,false,.5)==(last+1)%n;
        }
        for(int flags=0;flags<16;flags++){
            assert eligible((flags&1)!=0,(flags&2)!=0,(flags&4)!=0,(flags&8)!=0)==(flags==3);
        }
        assert x(980)>1200 && Math.abs(x(1810)-1810)<1 && y(330)>450 && y(706)<790;
        assert x(1001)>x(980) && x(1421)<x(1810) && y(587)<y(608);
        assert x(1019)>x(980) && y(368+202)<y(608);
        System.out.println("Gallery: fifth theme, geometry, sources, shuffle and Panorama gates OK");
    }
}
