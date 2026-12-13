package app.clipstudio.mobile;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Suggests a clip title and hashtags from a transcript, on the device and without a language model. */
final class Suggest {
    record Suggestion(String title, List<String> tags) {}

    private static final List<String> STOP = Arrays.asList(
        "the", "and", "that", "this", "with", "have", "has", "had", "from", "your", "about", "just", "like",
        "what", "when", "they", "them", "then", "there", "here", "very", "really", "gonna", "wanna", "know",
        "think", "going", "one", "two", "you", "are", "was", "were", "been", "for", "but", "not", "all",
        "can", "how", "why", "who", "its", "our", "out", "get", "got", "did", "does", "doing", "said", "say",
        "says", "will", "would", "could", "should", "also", "because", "into", "over", "than", "some", "any",
        "more", "most", "much", "many", "yeah", "yes", "okay", "right", "well", "now", "new", "old", "first",
        "last", "next", "even", "still", "only", "other", "same", "such", "these", "those", "being", "his",
        "her", "him", "she", "he", "we", "us", "my", "me", "of", "to", "in", "on", "at", "by", "is", "it",
        "as", "be", "or", "if", "no", "so", "up", "do", "go", "am", "off", "too", "put", "way", "thing");

    static Suggestion of(List<Highlight.Word> words) {
        Map<String, Integer> counts = new HashMap<>();
        Map<String, String> shown = new HashMap<>();
        for (Highlight.Word word : words) {
            if (word == null || word.text() == null) continue;
            for (String raw : word.text().split("[^\\p{L}\\p{N}']+")) {
                String clean = raw.replace("'", "");
                if (clean.length() < 3 || clean.length() > 20 || onlyDigits(clean)) continue;
                String key = clean.toLowerCase(Locale.ROOT);
                if (STOP.contains(key)) continue;
                counts.merge(key, 1, Integer::sum);
                shown.putIfAbsent(key, clean);
            }
        }
        List<Map.Entry<String, Integer>> ranked = new ArrayList<>(counts.entrySet());
        ranked.sort((a, b) -> {
            int byCount = b.getValue().compareTo(a.getValue());
            return byCount != 0 ? byCount : b.getKey().length() - a.getKey().length();
        });
        List<String> tags = new ArrayList<>(), keywords = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : ranked) {
            if (keywords.size() < 2) keywords.add(shown.get(entry.getKey()));
            String tag = "#" + entry.getKey().replaceAll("[^\\p{L}\\p{N}]", "");
            if (tag.length() > 1 && tag.length() <= 21 && !tags.contains(tag)) tags.add(tag);
            if (tags.size() == 4) break;
        }
        if (!tags.contains("#shorts")) tags.add("#shorts");
        if (tags.size() > 5) tags = new ArrayList<>(tags.subList(0, 5));
        String title;
        if (keywords.isEmpty()) title = "My clip";
        else if (keywords.size() == 1) title = capitalize(keywords.get(0)) + " moment";
        else title = capitalize(keywords.get(0)) + " and " + capitalize(keywords.get(1));
        if (title.length() > 45) title = title.substring(0, 45).trim();
        return new Suggestion(title, tags);
    }

    /** Hashtags as one line, ready to paste under a post. */
    static String hashtags(Suggestion suggestion) {
        return String.join(" ", suggestion.tags());
    }

    private static boolean onlyDigits(String value) {
        for (int i = 0; i < value.length(); i++) if (!Character.isDigit(value.charAt(i))) return false;
        return true;
    }

    private static String capitalize(String word) {
        if (word.isEmpty()) return word;
        return word.substring(0, 1).toUpperCase(Locale.ROOT) + word.substring(1);
    }
}
