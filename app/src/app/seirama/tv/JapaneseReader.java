package app.seirama.tv;

import java.io.*;
import java.util.*;

/** Small Viterbi reader for the packed, sorted IPADIC data in assets/readings.
 * Costs and pronunciations come from the dictionary, see its NOTICE and LICENSE. */
final class JapaneseReader {
    private final int states;
    private final int[] index;
    private final byte[] words,matrix;
    JapaneseReader(InputStream source)throws IOException{
        DataInputStream in=new DataInputStream(new BufferedInputStream(source,32768));
        if(in.readInt()!=0x4a503031)throw new IOException("Unknown dictionary");
        states=in.readInt();
        int count=in.readInt(),bytes=in.readInt();
        if(states<=0 || states>2000 || count<=0 || count>500000 || bytes<=0 || bytes>16000000)
            throw new IOException("Dictionary size");
        index=new int[count+1];
        for(int i=0;i<=count;i++)index[i]=in.readInt();
        words=new byte[bytes];matrix=new byte[2*states*states];
        in.readFully(words);in.readFully(matrix);
    }
    private static int value(byte[] b,int p){
        return (b[p]&255)*256+(b[p+1]&255);
    }
    private int nextCost(int right,int left){
        return (short)value(matrix,2*(right*states+left));
    }
    private int compare(int entry,String s,int from,int length){
        int p=index[entry],size=words[p++]&255;
        for(int i=0;i<Math.min(length,size);i++,p+=2){
            int diff=value(words,p)-s.charAt(from+i);
            if(diff!=0)return diff;
        }
        return size-length;
    }
    static final class Step {
        Step previous;
        int cost,right,at,end,reading;
        Step(Step previous,int cost,int right,int at,int end,int reading){
            this.previous=previous;this.cost=cost;this.right=right;this.at=at;this.end=end;this.reading=reading;
        }
    }
    private void offer(List<Step> before,List<Step> after,int start,int end,int left,int right,int wordCost,int reading){
        int best=Integer.MAX_VALUE;
        Step back=null;
        for(Step prev:before){
            int cost=prev.cost+nextCost(prev.right,left)+wordCost;
            if(cost<best){best=cost;back=prev;}
        }
        for(Step known:after)if(known.right==right){
            if(best<known.cost){
                known.cost=best;known.previous=back;known.at=start;known.reading=reading;
            }
            return;
        }
        after.add(new Step(back,best,right,start,end,reading));
    }
    String kana(String s){
        int n=s.length();
        if(n==0 || n>2048)return s;
        List<List<Step>> paths=new ArrayList<>();
        for(int i=0;i<=n;i++)paths.add(new ArrayList<>());
        paths.get(0).add(new Step(null,0,0,0,0,-1));
        for(int at=0;at<n;at++){
            List<Step> before=paths.get(at);
            int first=0;
            boolean found=false;
            for(int length=1;at+length<=n && length<=64;length++){
                int hi=index.length-1;
                while(first<hi){
                    int mid=(first+hi)>>>1;
                    if(compare(mid,s,at,length)<0)first=mid+1;else hi=mid;
                }
                if(first>=index.length-1)break;
                int p=index[first],size=words[p++]&255;
                if(size<length)break;
                if(size!=length){
                    if(compare(first,s,at,length)!=size-length)break;
                    // A larger word may sort after this prefix without sharing it.
                    boolean prefix=true;
                    for(int k=0;k<length;k++)if(value(words,p+2*k)!=s.charAt(at+k)){prefix=false;break;}
                    if(!prefix)break;
                    continue;
                }
                if(compare(first,s,at,length)!=0)break;
                p+=2*size;
                int entries=words[p++]&255;
                for(int e=0;e<entries;e++){
                    offer(before,paths.get(at+length),at,at+length,value(words,p),value(words,p+2),
                            (short)value(words,p+4),p+6);
                    p+=7+2*(words[p+6]&127);
                }
                if(length==1)found=true;
                first++;
            }
            if(!found)offer(before,paths.get(at+1),at,at+1,0,0,15000,-1);
            if(katakana(s.charAt(at)) && (at==0 || !katakana(s.charAt(at-1)))){
                int end=at+1;
                while(end<n && katakana(s.charAt(end)))end++;
                if(end>at+1)offer(before,paths.get(end),at,end,0,0,12500,-1);
            }
        }
        List<Step> finish=new ArrayList<>();
        offer(paths.get(n),finish,n,n,0,0,0,-1);
        Deque<Step> sequence=new ArrayDeque<>();
        for(Step t=finish.get(0).previous;t!=null && t.previous!=null;t=t.previous)sequence.push(t);
        StringBuilder result=new StringBuilder();
        for(Step t:sequence){
            int p=t.reading;
            boolean attach=p>=0 && words[p]<0;
            if(result.length()>0 && !attach)result.append(' ');
            if(p<0)result.append(s,t.at,t.end);
            else{
                int size=words[p++]&127;
                for(int i=0;i<size;i++,p+=2)result.append((char)value(words,p));
            }
        }
        return result.toString();
    }
    private static boolean katakana(char c){return c>='ァ' && c<='ヺ' || c=='ー';}
}
