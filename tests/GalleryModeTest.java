package app.seirama.tv;
import static app.seirama.tv.GalleryMode.*;

public final class GalleryModeTest {
    public static void main(String[] args){
        assert MaterialPalette.OPTIONS[0].length==5;
        assert MaterialPalette.OPTIONS[0][4].equals("Gallery");
        assert MaterialPalette.valid(0,4)==4 && MaterialPalette.valid(0,5)==2;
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
