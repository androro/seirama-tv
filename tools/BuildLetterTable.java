import java.io.*;
import com.anyascii.AnyAscii;

// java -cp "out/kana/*" tools/BuildLetterTable.java app/assets/readings/letters.bin
// AnyAscii 0.3.3, see app/assets/readings/ANYASCII-LICENSE
class BuildLetterTable {
    public static void main(String[] args)throws IOException{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        DataOutputStream data=new DataOutputStream(bytes);
        int count=0;
        for(int cp=128;cp<=Character.MAX_CODE_POINT;cp++){
            if(!Character.isLetter(cp) || Character.UnicodeScript.of(cp)==Character.UnicodeScript.LATIN)continue;
            String value=AnyAscii.transliterate(cp);
            if(value.isEmpty() || value.length()>255)continue;
            data.writeInt(cp);data.writeByte(value.length());data.writeBytes(value);
            count++;
        }
        try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(args[0])))){
            out.writeInt(count);out.writeInt(bytes.size());bytes.writeTo(out);
        }
        System.out.println("Letter mappings: "+count);
    }
}
