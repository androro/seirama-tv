package app.seirama.tv;

import java.net.*;
import java.util.*;
import org.json.*;

/** Only bitmap search results from Commons. No HTML viewer, arbitrary URLs or follow-up geocoding. */
final class AmbientSource {
    static final String[] CATEGORIES=Labels.options(new String[]{Labels.key("Mix"),Labels.key("Indonesia"),Labels.key("Japan"),Labels.key("Mountains"),Labels.key("Beaches"),Labels.key("Forests"),Labels.key("Cities"),Labels.key("Night sky"),Labels.key("Architecture"),Labels.key("launcher|Sunset")});
    static final String[] TOPICS={"landscapes","Indonesia","Japan","mountains","beaches","forests","cityscapes","the Milky Way","architecture","sunsets"};
    static final int[] MINUTES={1,5,10,15};
    static final int[] SECONDS={30,60,120,0};
    static final String[] MUSIC=Labels.options(new String[]{Labels.key("Artist photos"),Labels.key("Landscapes"),Labels.key("Blurred cover"),Labels.key("Mix")});
    static final String ID_GOV="https://commons.wikimedia.org/wiki/Template:PD-IDGov";
    static boolean framed(int width,int height){return width<1.3f*height;}
    static float inset(int width,int height,int w,int h){return (width-height*(float)w/h)*.5f;}
    static boolean artistSize(double w,double h){
        return Math.max(w,h)>=1280 && Math.min(w,h)>=720 && w/h>=.42 && w/h<=2.35;
    }
    static final String ROOT="https://commons.wikimedia.org/wiki/";
    static String selfoss(){return Labels.tr("Martin Falbisoner • Selfoss, Iceland");}
    static long next(long now,boolean music,boolean rotate,int seconds,int minutes){
        if(music && rotate)return seconds==0?Long.MAX_VALUE:now+seconds*1000L;
        return now+minutes*60000L;
    }
    // Music metadata may request an artist, but only a missing background or an
    // outgoing artist needs an immediate fallback. Rotation runs on its own clock.
    static boolean needsScenery(boolean hasFrame,boolean showingArtist,boolean keepArtist){
        return !hasFrame || showingArtist && !keepArtist;
    }
    static long landscapeDeadline(long now,int minutes,boolean initialPlaceholder){
        return now+(initialPlaceholder?2200L:minutes*60000L);
    }
    static String info(){return selfoss()+"\nSelfoss July 2014.JPG\n"+ROOT+"File:Selfoss_July_2014.JPG\nCC BY-SA 4.0\nhttps://creativecommons.org/licenses/by-sa/4.0/";}
    // First column is also the disk-cache key across equivalent spellings.
    private static final String[][] SPELLINGS={
        {"BTS","방탄소년단"},{"Hearts2Hearts","하츠투하츠"},{"NewJeans","뉴진스"},
        {"BLACKPINK","블랙핑크"},{"TWICE","트와이스"},{"aespa","에스파"},{"IVE","아이브"},
        {"LE SSERAFIM","르세라핌"},{"Stray Kids","스트레이 키즈"},
        {"Red Velvet","레드벨벳"},{"NMIXX","엔믹스"},{"ITZY","있지"},{"ILLIT","아일릿"},
        {"Fujii Kaze","藤井風"},{"Kenshi Yonezu","米津玄師"},{"Hikaru Utada","宇多田ヒカル"}
    };
    static boolean valid(String a){
        return a.matches("[\\p{L}\\p{M}\\p{N} ._&'’()!+\\-]{2,75}") && a.matches(".*\\p{L}.*");
    }
    static String[] names(String value){
        String[] empty={""};
        if(value==null || value.length()>120 || value.matches("(?s).*\\p{Cntrl}.*"))return empty;
        String a=value.split("(?i)\\s+(?:feat\\.?|ft\\.?|featuring)\\s+|;|, ",2)[0].trim();
        if(!valid(a))return empty;
        a=a.replaceFirst("(?iu)^(BTS|방탄소년단)(\\s*\\((?:방탄소년단|BTS)\\))?\\s+(?:&|x)\\s+.+$","$1")
            .replaceFirst("(?i)^Hearts\\s*2\\s*Hearts(?=\\s*\\(|$)","Hearts2Hearts");
        String other="";
        int i=a.indexOf('(');
        if(i>0 && a.endsWith(")")){
            String left=a.substring(0,i).trim(),right=a.substring(i+1,a.length()-1).trim();
            if(valid(left) && valid(right) && left.matches(".*\\p{IsLatin}.*")!=right.matches(".*\\p{IsLatin}.*")){
                a=left;other=right;
            }
        }
        for(String[] pair:SPELLINGS)
            if(a.equalsIgnoreCase(pair[0]) || a.equals(pair[1]))return pair.clone();
        if(other.isEmpty())return new String[]{a};
        return a.matches(".*\\p{IsLatin}.*")?new String[]{a,other}:new String[]{other,a};
    }
    static String artist(String value){return names(value)[0];}
    static boolean wantsArtist(int mode,boolean music,boolean online,boolean consent,String name,boolean showingArtist){
        return music && online && consent && !name.isEmpty() && (mode==0 || mode==3 && !showingArtist);
    }
    static boolean wantsBlur(int mode,boolean music,boolean hasCover){
        return mode==2 && music && hasCover;
    }
    static int topic(int chosen,boolean adaptTime,boolean adaptWeather,int hour,int code,int random){
        if(chosen>0 && chosen<TOPICS.length)return chosen;
        if(adaptWeather && code>=45 && code<=99)return code>=71 && code<=77?3:5;
        if(adaptTime && (hour>=20 || hour<5))return random%2==0?7:6;
        if(adaptTime && hour>=16 && hour<20)return 9;
        if(adaptTime && hour>=5 && hour<8)return 3;
        return Math.floorMod(random,TOPICS.length);
    }
    static String url(String artist,int topic,int width)throws Exception{
        return url(artist,topic,width,false);
    }
    static String url(String artist,int topic,int width,boolean music)throws Exception{
        if((width!=1280 && width!=1920) || (!artist.isEmpty() && !valid(artist)) || topic<0 || topic>=TOPICS.length)throw new IllegalArgumentException();
        String search=artist.isEmpty()?"incategory:\"Featured pictures of "+TOPICS[topic]+"\"":
            "intitle:\""+artist+"\"";
        // Unqualified BTS results are dominated by transit and aircraft registrations.
        if(!music && artist.equals("BTS"))search+=" \"Seoul\"";
        if(music && !artist.isEmpty())search+=" \"music\"";
        return "https://commons.wikimedia.org/w/api.php?action=query&format=json&formatversion=2&generator=search"+
            "&gsrnamespace=6&gsrlimit=36&prop=imageinfo&iiprop=url%7Csize%7Cextmetadata&iiurlwidth="+width+
            "&iiextmetadatafilter=Categories"+(artist.isEmpty()?"":"%7CImageDescription%7CLicense")+"%7CArtist%7CAttribution%7CLicenseShortName%7CLicenseUrl%7CCity%7CState%7CCountry%7CRestrictions"+
            "&gsrsearch="+URLEncoder.encode(search+" filetype:bitmap","UTF-8");
    }
    private static String field(JSONObject m,String name){
        JSONObject item=m.optJSONObject(name);
        if(item==null)return "";
        return item.optString("value","").replaceAll("<[^>]{0,2048}>","").replace("&amp;","&")
            .replace("&quot;","\"").replace("&#039;","'").replace("&nbsp;"," ").replaceAll("[\\p{Cc}\\p{Cf}]"," ")
            .replaceAll("\\s+"," ").trim();
    }
    static boolean image(String url){
        try{
            URI u=new URI(url);
            return "https".equals(u.getScheme()) && ("thumb.wikimedia.org".equals(u.getRawAuthority()) ||
                "upload.wikimedia.org".equals(u.getRawAuthority())) && u.getPath().startsWith("/wikipedia/commons/thumb/")
                && !u.getPath().contains("..") && u.getPath().matches("(?i).*\\.(jpg|jpeg|png)$");
        }catch(Exception ex){return false;}
    }
    static final class Photo {
        final String title,author,where,license,terms,page,url,performer;
        final int nature,source;
        String identity="",country="";
        int members;
        int rules;
        boolean namedMusic;
        final boolean regional;
        final long id;
        Photo(int source,String artist,String image)throws Exception{
            this(new JSONObject().put("source",source).put("performer",artist).put("url",image));
        }
        Photo(JSONObject o)throws Exception{
            identity=o.optString("identity","");
            country=o.optString("country","");members=o.optInt("members",0);
            rules=o.optInt("rules",0);
            source=o.optInt("source",ArtistSources.WIKI);
            if(source!=ArtistSources.WIKI){
                regional=false;
                performer=o.getString("performer");url=o.getString("url");
                if(!ArtistSources.image(source,url) || performer.isEmpty() || !performer.equals(artist(performer)))
                    throw new IllegalArgumentException();
                id=ArtistSources.id(url);nature=-1;author=ArtistSources.LABEL[source];where=performer;
                title=Labels.tr("Artist photos");page=url;license=Labels.tr("Images belong to their respective rights holders.");
                terms=source==ArtistSources.FAN?"https://fanart.tv/":"https://www.theaudiodb.com/docs_terms_of_use.php";
                return;
            }
            regional=o.optBoolean("regional",false);
            performer=o.optString("performer","");nature=o.optInt("nature",-1);
            id=o.getLong("id");title=o.getString("title");author=o.getString("author");where=o.getString("where");
            license=o.getString("license");terms=o.getString("terms");page=o.getString("page");url=o.getString("url");
            boolean government=regional && !performer.isEmpty() && license.equals("PD-IDGov") && terms.equals(ID_GOV);
            if(id<=0 || !image(url) || author.isEmpty() || author.length()>220 || !page.startsWith(ROOT+"File:")
                    || !government && (!terms.matches("https://creativecommons[.]org/(licenses/by(-sa)?/[1-4][.][05]|publicdomain/zero/1[.]0)/?")
                    || !license.matches("CC (BY(-SA)? [1-4][.][05]|0)|CC0( 1.0)?")))throw new IllegalArgumentException();
        }
        JSONObject json()throws Exception{
            return new JSONObject().put("country",country).put("members",members).put("rules",rules).put("identity",identity).put("source",source).put("title",title).put("author",author).put("where",where).put("license",license)
                .put("terms",terms).put("page",page).put("url",url).put("id",id)
                .put("performer",performer).put("regional",regional).put("nature",nature);
        }
        String credit(){return author+(where.isEmpty()?"":" • "+where);}
        String info(){return credit()+"\n"+title+"\n"+page+"\n"+license+"\n"+terms;}
    }
    static List<Photo> parse(String raw,String artist)throws Exception{
        return parse(raw,names(artist));
    }
    static List<Photo> parse(String raw,String[] spellings)throws Exception{
        return parse(raw,spellings,true);
    }
    static List<Photo> parse(String raw,String[] spellings,boolean local)throws Exception{
        String artist=spellings[0];
        List<Photo> list=new ArrayList<>();
        JSONObject response=new JSONObject(raw);
        if(response.has("error"))throw new java.io.IOException("Commons query unavailable");
        JSONObject query=response.optJSONObject("query");
        JSONArray pages=query==null?null:query.optJSONArray("pages");
        if(pages==null)return list;
        for(int i=0;i<pages.length();i++)try{
            JSONObject p=pages.getJSONObject(i),o=p.getJSONArray("imageinfo").getJSONObject(0);
            String title=p.getString("title").replaceFirst("^File:","").replace('_',' ');
            String lower=title.toLowerCase(Locale.ROOT);
            if(!lower.matches(".*\\.(jpg|jpeg|png)") || lower.matches(".*\\b(nude|naked|nsfw|nudes|porn|logo|poster|collage|composite|signature|autograph|map|flag|diagram|screenshot)\\b.*"))continue;
            if(!artist.isEmpty() && !ArtistEvidence.title(lower,spellings))continue;
            double w=o.getDouble("width"),h=o.getDouble("height");
            if(artist.isEmpty()?w<1920 || h<1080 || w/h<1.3 || w/h>2.35:!artistSize(w,h))continue;
            JSONObject m=o.getJSONObject("extmetadata");
            if(!field(m,"Restrictions").isEmpty())continue;
            String tags=field(m,"Categories").toLowerCase(Locale.ROOT);
            if(tags.matches(".*(nudity|nude |nsfw|pornography|graphic violence|dead bodies|aircraft registrations).*"))continue;
            String license=field(m,"LicenseShortName"),terms=field(m,"LicenseUrl");
            boolean regional=false,namedMusic=false;
            if(!artist.isEmpty()){
                if(tags.contains("license review needed") || tags.contains("audiences in") ||
                        tags.contains("concert crowds") || lower.matches(".*\\b(fandom|fans|audience|billboard ad|rehearsal venue)\\b.*"))continue;
                String description=local?field(m,"ImageDescription").toLowerCase(Locale.ROOT):"";
                if(description.length()>4096)description=description.substring(0,4096);
                boolean named=ArtistEvidence.category(tags,spellings);
                if(!named && ArtistEvidence.conflicting(tags,spellings))continue;
                boolean music=(tags+" "+lower).matches(".*(concert|music|musician|singer|vocalist|stage|performing|festival|band|tour |album|k-pop|performances|rapper|live at|guitar|idol|songwriter|in concert|fan[ -]?meeting|golden dis[ck] awards|mnet|showcase|콘서트|공연|가수|음악|팬미팅|ライブ|歌手).*");
                // Require a name in the title AND independent artist evidence. In particular,
                // "rumah sakit" also means hospital, so a matching filename is not enough.
                boolean described=ArtistEvidence.caption(description,spellings);
                boolean context=(tags+" "+lower+" "+description).matches(".*\\b(penyanyi|penulis lagu|grup musik|pemusik|bernyanyi|panggung|vokalis|konser|musisi|tampil di|lineup|music groups?|bands?)\\b.*");
                namedMusic=named && (music || context);
                if(!named || !music){
                    if(!local || !context || !(named || described && music))continue;
                    regional=true;
                }
                if(local && license.equals("Public domain") && field(m,"License").equals("pd") &&
                        Arrays.asList(tags.split("[|]")).contains("pd indonesian government") &&
                        terms.isEmpty() && named && (music || context)){
                    license="PD-IDGov";terms=ID_GOV;regional=true;
                }
            }
            String author=field(m,"Attribution");
            if(author.isEmpty())author=field(m,"Artist");
            if(author.matches("(?i)(unknown( author)?|own work|anonymous)"))continue;
            List<String> place=new ArrayList<>();
            for(String k:new String[]{"City","State","Country"}){
                String s=field(m,k);
                if(!s.isEmpty() && s.length()<60 && !place.contains(s))place.add(s);
            }
            if(place.isEmpty() && tags.contains("featured pictures of indonesia"))place.add("Indonesia");
            if(place.isEmpty() && tags.contains("featured pictures of japan"))place.add(Labels.tr("Japan"));
            list.add(new Photo(new JSONObject().put("id",p.getLong("pageid")).put("title",title).put("performer",artist)
                .put("author",author).put("where",String.join(", ",place)).put("license",license).put("regional",regional)
                .put("terms",terms).put("page",o.getString("descriptionurl")).put("url",o.getString("thumburl"))));
            Photo accepted=list.get(list.size()-1);
            accepted.namedMusic=namedMusic;
        }catch(Exception invalid){ /* Skip a single incomplete or unsuitable result. */ }
        return list;
    }
}
