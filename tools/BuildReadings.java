import java.io.*;
import java.nio.*;
import java.util.*;
import com.atilika.kuromoji.dict.*;
import com.atilika.kuromoji.trie.DoubleArrayTrie;
import com.atilika.kuromoji.util.SimpleResourceResolver;

/**
 * Repack Kuromoji IPADIC 0.9.0 as a read-only sorted pronunciation index.
 * java -cp "out/kana/*" tools/BuildReadings.java app/assets/readings/ja.bin
 * Keep the jar's META-INF/NOTICE.md and LICENSE.md alongside the generated file.
 */
class BuildReadings {
    public static void main(String[] args)throws Exception{
        var resolver=new SimpleResourceResolver(com.atilika.kuromoji.ipadic.Tokenizer.class);
        var trie=DoubleArrayTrie.newInstance(resolver);
        var dict=TokenInfoDictionary.newInstance(resolver);
        var costs=ConnectionCosts.newInstance(resolver);
        var base=trie.getBaseBuffer();
        var parent=trie.getCheckBuffer();
        var tail=trie.getTailBuffer();
        var entries=new TreeMap<String,Integer>();
        int tailBase=100000000;
        boolean compact=base.get(0)!=0; // Confirm addressing with the public lookup.
        for(int i=1;i<base.limit();i++){
            if(base.get(i)<=0)continue;
            if(base.get(i)<tailBase && !(base.get(i)+1<parent.limit() && parent.get(base.get(i)+1)==i)
                    && !(i+base.get(i)+1<parent.limit() && parent.get(i+base.get(i)+1)==i))continue;
            StringBuilder word=new StringBuilder();
            int at=i;
            while(at!=0 && word.length()<=128){
                int p=parent.get(at);
                if(p<0 || p==at)break;
                word.append((char)(at-(p==0?1:base.get(p))-(compact?0:p)));
                at=p;
            }
            word.reverse();
            if(base.get(i)>=tailBase){
                for(int t=base.get(i)-tailBase;tail.get(t)!=1;t++)word.append(tail.get(t));
            }
            if(trie.lookup(word.toString())==i)entries.put(word.toString(),i);
        }
        System.out.println("words="+entries.size()+" compact="+compact);
        if(entries.size()<250000 || !entries.containsKey("花火"))throw new IOException("Incomplete trie");
        ByteArrayOutputStream buf=new ByteArrayOutputStream();
        DataOutputStream data=new DataOutputStream(buf);
        int[] index=new int[entries.size()+1];
        int count=0,states=0;
        for(var e:entries.entrySet()){
            String word=e.getKey();
            int[] ids=dict.lookupWordIds(e.getValue());
            if(ids.length==0 || word.length()>127 || ids.length>255)throw new IOException(word);
            index[count++]=buf.size();
            data.writeByte(word.length());data.writeChars(word);
            data.writeByte(ids.length);
            for(int id:ids){
                String[] f=dict.getAllFeaturesArray(id);
                String yomi=f[8].equals("*")?f[7]:f[8];
                int left=dict.getLeftId(id),right=dict.getRightId(id);
                states=Math.max(states,Math.max(left,right)+1);
                data.writeShort(left);data.writeShort(right);data.writeShort(dict.getWordCost(id));
                boolean attach=f[0].equals("助動詞") || f[1].equals("接尾") || f[0].equals("助詞") && f[1].equals("接続助詞");
                if(yomi.length()>127)throw new IOException(word);
                data.writeByte(yomi.length() | (attach?128:0));data.writeChars(yomi);
            }
        }
        index[count]=buf.size();
        try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(args[0])))){
            out.writeInt(0x4a503031);out.writeInt(states);out.writeInt(count);out.writeInt(buf.size());
            for(int pos:index)out.writeInt(pos);
            buf.writeTo(out);
            for(int a=0;a<states;a++)for(int b=0;b<states;b++)out.writeShort(costs.get(a,b));
        }
        System.out.println("states="+states+" bytes="+buf.size());
    }
}
