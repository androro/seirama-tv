package app.seirama.tv;

/** Keep the API 29 ICU entry point out of class loading on older TVs. */
final class ScriptReader {
    static String convert(String id,String input){
        if(android.os.Build.VERSION.SDK_INT<29)return "";
        try{return Api29.run(id,input);}catch(RuntimeException unavailable){return "";}
    }
    private static final class Api29 {
        private static final java.util.Map<String,android.icu.text.Transliterator> rules=new java.util.HashMap<>();
        static synchronized String run(String id,String input){
            android.icu.text.Transliterator rule=rules.get(id);
            if(rule==null){
                rule=android.icu.text.Transliterator.getInstance(id);
                rules.put(id,rule);
            }
            return rule.transliterate(input);
        }
    }
}
