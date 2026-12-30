package app.seirama.tv;

public final class DirectionTest {
    private static void check(boolean condition,String description){
        if(!condition)throw new AssertionError(description);
    }
    private static void rotation(int degrees,String symbols){
        for(int i=0;i<symbols.length();i++){
            char mark=symbols.charAt(i);
            check(Direction.of(mark).degrees==degrees,"Direction of "+mark);
        }
    }
    private static void keys(String hint,Direction... expected){
        int count=0;
        for(int i=0;i<hint.length();i++){
            Direction d=Direction.at(hint,i);
            if(d==null)continue;
            check(count<expected.length && expected[count]==d,"Key in "+hint);
            count++;
            i+=Direction.length(hint.charAt(i))-1;
        }
        check(count==expected.length,"Missing key in "+hint);
    }
    public static void main(String[] args){
        keys("OK   Bandingkan sumber       ‹   Tutup",Direction.OK,Direction.LEFT);
        keys("OK   Ringkasan       ‹   Tutup",Direction.OK,Direction.LEFT);
        keys("Tahan OK · Setelan cepat",Direction.OK);
        keys("OK simpan · Kembali batal",Direction.OK,Direction.LEFT);
        keys("OK: pilih. Back: keluar.",Direction.OK,Direction.LEFT);
        keys("↑ ↓  Pilih baris    OK  Lompat    ‹ ›  Kontrol",
                Direction.UP,Direction.DOWN,Direction.OK,Direction.LEFT,Direction.RIGHT);
        keys("TalkBack Kembalikan Backpack KOKO OK1 _OK OK_");
        check(Direction.length('O')==2 && Direction.length('K')==7 && Direction.length('B')==4,"Key lengths");
        rotation(0,"›→▶>");
        rotation(90,"↓▼");
        rotation(180,"‹←◀<");
        rotation(270,"↑▲");
        for(char c:"OK Kembali 01. / •".toCharArray())check(Direction.of(c)==null,"Plain text");
        check(Direction.slot(26,1700,0)==0,"Empty guide");
        for(int count=1;count<=6;count++){
            for(int width:new int[]{32,53,250,790,1700}){
                float slot=Direction.slot(28,width,count);
                check(slot>0 && slot*count<=width+.001f,"Bounded slots");
                if(width>=250)check(slot>28,"Readable direction");
            }
        }
        System.out.println("DirectionTest OK");
    }
}
