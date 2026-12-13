package app.clipstudio.mobile;

import android.icu.text.Transliterator;
import java.util.ArrayList;
import java.util.List;

final class Hinglish {
    static List<Highlight.Word> romanize(List<Highlight.Word> words) {
        Transliterator converter = Transliterator.getInstance("Devanagari-Latin; Latin-ASCII");
        List<Highlight.Word> result = new ArrayList<>();
        for (Highlight.Word word : words) result.add(new Highlight.Word(converter.transliterate(word.text()), word.startMs(), word.endMs()));
        return result;
    }
}
