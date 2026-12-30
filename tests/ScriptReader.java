package app.seirama.tv;

/** Desktop counterpart of the OS-provided ICU transforms, for tests only. */
final class ScriptReader {
    static String convert(String id,String input){
        return com.ibm.icu.text.Transliterator.getInstance(id).transliterate(input);
    }
}
