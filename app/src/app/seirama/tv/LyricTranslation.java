package app.seirama.tv;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.regex.Pattern;
import org.json.*;

/** Translate only the displayed lyric text. Keep original UTF-16 offsets and timings intact. */
final class LyricTranslation {
    interface Client { String post(String source,String text)throws Exception; }
    static final class Result {
        final String[] lines,backing;
        final String status;
        Result(String[] lines,String status){this(lines,status,null);}
        Result(String[] lines,String status,String[] backing){
            this.lines=lines;this.status=status;this.backing=backing;
        }
        String original(int i){return lines==null?null:lines[i];}
        String harmony(int i){return backing==null?null:backing[i];}
    }
    private static String localLabel(){return Labels.tr("Indonesian / regional · skipped");}
    private static String errorLabel(){return Labels.tr("Translation unavailable");}
    private static final Pattern LETTER=Pattern.compile("\\p{L}");
    private static final Pattern META=Pattern.compile("(?i).*https?://.*|\\[[^\\]]+\\]|(?:lyrics by|translated by|lirik oleh|www\\.).*");
    private static final int MAX_BATCH=2800;
    private static final long WEEK=7*86400000L;
    private final LyricLanguage language;
    private final File dir;
    private final Client client;
    LyricTranslation(LyricLanguage language,File dir,Client client){
        this.language=language;this.dir=dir;this.client=client;
    }
    static String google(String source,String text)throws IOException{
        URL url=new URL("https://translate.googleapis.com/translate_a/single?client=gtx&sl="+source+"&tl=id&dt=t&dj=1");
        HttpURLConnection con=(HttpURLConnection)url.openConnection();
        try{
            con.setConnectTimeout(5000);con.setReadTimeout(8000);
            con.setInstanceFollowRedirects(false);con.setUseCaches(false);
            con.setRequestMethod("POST");con.setDoOutput(true);
            con.setRequestProperty("User-Agent","SeiramaTV/1.0");
            con.setRequestProperty("Content-Type","application/x-www-form-urlencoded; charset=UTF-8");
            byte[] body=("q="+URLEncoder.encode(text,"UTF-8")).getBytes(StandardCharsets.UTF_8);
            con.setFixedLengthStreamingMode(body.length);
            try(OutputStream out=con.getOutputStream()){out.write(body);}
            int status=con.getResponseCode();
            if(status!=200)throw new IOException("HTTP "+status);
            try(InputStream in=con.getInputStream()){
                ByteArrayOutputStream data=new ByteArrayOutputStream();
                byte[] buf=new byte[8192];
                for(int n;(n=in.read(buf))!=-1;){
                    if(data.size()+n>524288)throw new IOException("Oversize");
                    data.write(buf,0,n);
                }
                return data.toString("UTF-8");
            }
        }finally{con.disconnect();}
    }
    // Translate only displayed backing vocals. Preserve the existing lead cache, language decision
    // and line indices even if the second request fails or the provider merges lines.
    Result withBacking(WidgetText.Song song,String mode,Result lead,BooleanSupplier live){
        if("skip".equals(mode) || localLabel().equals(lead.status) || errorLabel().equals(lead.status)
                || song.rows.isEmpty() || !live.getAsBoolean())return lead;
        List<String> voices=new ArrayList<>();
        for(Karaoke.Row row:song.rows)if(!row.backing.isEmpty())voices.add(row.backing);
        if(voices.isEmpty())return lead;
        Result extra=run(voices,mode,live);
        if(extra.lines==null || !live.getAsBoolean())return lead;
        String[] mapped=new String[song.lines.size()];
        int j=0;
        for(int i=0;i<song.rows.size();i++){
            if(!song.rows.get(i).backing.isEmpty())mapped[i]=extra.lines[j++];
        }
        return new Result(lead.lines,lead.lines==null?extra.status:lead.status,mapped);
    }
    static String inline(String text,String translation){
        if(text.isEmpty() || translation==null || translation.trim().isEmpty()
                || text.equalsIgnoreCase(translation.trim()))return text;
        return text+"  •  "+translation.trim();
    }
    Result run(List<String> lines,String mode,BooleanSupplier live){
        if("skip".equals(mode))return new Result(null,localLabel());
        if(lines.isEmpty() || lines.size()>1500 || !live.getAsBoolean())return new Result(null,errorLabel());
        String[] keys=new String[lines.size()];
        Map<String,String> unique=new LinkedHashMap<>();
        int total=0;
        for(int i=0;i<keys.length;i++){
            String s=lines.get(i).trim().replace('\r',' ').replace('\n',' ');
            if(s.length()>MAX_BATCH || !LETTER.matcher(s).find() || META.matcher(s).matches())continue;
            keys[i]=s;
            if(!unique.containsKey(s)){
                total+=s.length()+1;
                if(total>20000)return new Result(null,Labels.tr("Lyrics too long"));
                unique.put(s,null);
            }
        }
        if(unique.isEmpty())return new Result(null,Labels.tr("No text"));
        boolean auto="auto".equals(mode);
        if(auto && language.local(unique.keySet()))return new Result(null,localLabel());
        StringBuilder content=new StringBuilder(mode);
        for(String key:keys)content.append('\n').append(key==null?"":key);
        String id=UUID.nameUUIDFromBytes(content.toString().getBytes(StandardCharsets.UTF_8)).toString();
        File file=new File(dir,id+".idn");
        String[] cached=read(file,keys.length);
        if(cached!=null){SmartCache.hit(file);return new Result(cached,Labels.tr("Indonesian · TV cache"));}
        List<String> originals=new ArrayList<>(unique.keySet());
        String source="auto";
        int start=0,requests=0,limit=MAX_BATCH;
        boolean complete=true;
        try{
            while(start<originals.size() && requests++<10 && live.getAsBoolean()){
                StringBuilder body=new StringBuilder();
                int end=start;
                while(end<originals.size() && (start==end || body.length()+originals.get(end).length()+1<=limit))
                    body.append(originals.get(end++)).append('\n');
                JSONObject json=new JSONObject(client.post(source,body.toString()));
                String code=json.optString("src","");
                if(auto && LyricLanguage.localCode(code))return new Result(null,localLabel());
                if(code.matches("[a-z]{2,3}(-[a-zA-Z]{2,8})?"))source=code;
                JSONArray parts=json.getJSONArray("sentences");
                StringBuilder translated=new StringBuilder();
                for(int i=0;i<parts.length();i++)translated.append(parts.getJSONObject(i).optString("trans",""));
                String[] group=translated.toString().trim().split("\\r?\\n",-1);
                if(group.length!=end-start){
                    // Never shift lines when a translator merges a pair. Retry with smaller groups.
                    if(end-start>1 && limit>700){limit/=2;continue;}
                    complete=false;
                }else for(int i=start;i<end;i++){
                    String value=group[i-start].trim(),original=originals.get(i);
                    if(!value.isEmpty() && !value.equalsIgnoreCase(original))unique.put(original,value);
                }
                start=end;
            }
        }catch(Exception ignored){complete=false;}
        if(!live.getAsBoolean())return new Result(null,errorLabel());
        String[] result=new String[keys.length];
        int count=0;
        for(int i=0;i<keys.length;i++)if((result[i]=unique.get(keys[i]))!=null)count++;
        if(count==0)return new Result(null,start==originals.size() && complete?Labels.tr("No new translations"):errorLabel());
        complete&=start==originals.size();
        if(complete)save(file,result);
        return new Result(result,complete?Labels.tr("Indonesian · Google Translate"):Labels.tr("Some lines available"));
    }
    private String[] read(File file,int length){
        long age=System.currentTimeMillis()-file.lastModified();
        if(age<0 || age>WEEK || file.length()>524288)return null;
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(file)))){
            if(in.readInt()!=length)return null;
            String[] values=new String[length];
            for(int i=0;i<length;i++){
                String s=in.readUTF();
                if(!s.isEmpty())values[i]=s;
            }
            return values;
        }catch(IOException ignored){return null;}
    }
    private void save(File file,String[] lines){
        File tmp=null;
        try{
            if(!dir.isDirectory() && !dir.mkdirs())return;
            tmp=File.createTempFile("idn",".tmp",dir);
            try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(tmp)))){
                out.writeInt(lines.length);
                for(String value:lines)out.writeUTF(value==null?"":value);
            }
            Files.move(tmp.toPath(),file.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            File[] files=dir.listFiles(f->f.getName().endsWith(".idn"));
            SmartCache.trim(files,System.currentTimeMillis(),4194304,64,WEEK,1,524288,SmartCache.enabled);
        }catch(IOException ignored){}finally{if(tmp!=null)tmp.delete();}
    }
}
