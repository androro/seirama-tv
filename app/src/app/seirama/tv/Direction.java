package app.seirama.tv;

/** Remote icons for navigation hints. Back reuses the left-facing chevron. */
enum Direction {
    RIGHT(0), DOWN(90), LEFT(180), UP(270), OK(0);
    final int degrees;
    Direction(int degrees){this.degrees=degrees;}

    static Direction of(char c){
        switch(c){
            case '‹': case '←': case '◀': case '<': return LEFT;
            case '›': case '→': case '▶': case '>': return RIGHT;
            case '↑': case '▲': return UP;
            case '↓': case '▼': return DOWN;
            default:return null;
        }
    }

    private static boolean word(char c){return Character.isLetterOrDigit(c) || c=='_';}
    private static boolean token(String text,int i,String key){
        int end=i+key.length();
        return (i==0 || !word(text.charAt(i-1))) && text.startsWith(key,i)
                && (end==text.length() || !word(text.charAt(end)));
    }
    static Direction at(String text,int i){
        char c=text.charAt(i);
        if(c=='O' && token(text,i,"OK"))return OK;
        if((c=='K' && token(text,i,"Kembali")) || (c=='B' && token(text,i,"Back")))return LEFT;
        return of(c);
    }
    // Called only after at() matched a key.
    static int length(char start){
        return start=='O'?2:start=='K'?7:start=='B'?4:1;
    }

    // Keep the circles round. For a crowded hint, reserve their slots before fitting the text.
    static float slot(float em,float room,int count){
        if(count==0)return 0;
        return Math.min(em*1.36f,room/count);
    }
}
