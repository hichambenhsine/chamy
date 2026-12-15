package io.github.hichambenhsine.chamy.cli.ui;

import org.jline.utils.AttributedStringBuilder;
import org.jline.utils.AttributedStyle;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class UiTextUtils {

    private UiTextUtils() {
    }

    public static String sanitizeSingleLine(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        StringBuilder sb = null;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\r' || c == '\n' || c == '\t' || Character.isISOControl(c)) {
                if (sb == null) {
                    sb = new StringBuilder(text.length());
                    sb.append(text, 0, i);
                }
                sb.append(' ');
            } else if (sb != null) {
                sb.append(c);
            }
        }
        return (sb != null) ? sb.toString() : text;
    }

    public static String clipText(String text, int maxLen) {
        if (text == null) {
            return "";
        }
        if (maxLen <= 0) {
            return "";
        }
        if (text.length() <= maxLen) {
            return text;
        }
        if (maxLen <= 3) {
            return text.substring(0, maxLen);
        }
        return text.substring(0, maxLen - 3) + "...";
    }

    public static String compactPath(Path path, int maxLen) {
        if (path == null) {
            return ".";
        }
        String raw = path.toString();
        if (raw.length() <= maxLen) {
            return raw;
        }
        if (maxLen <= 4) {
            return raw.substring(Math.max(0, raw.length() - maxLen));
        }
        return "..." + raw.substring(raw.length() - (maxLen - 3));
    }

    public static String[] extractQueryTerms(String query) {
        if (query == null || query.isBlank()) {
            return new String[0];
        }
        String[] rawTerms = query.trim().toLowerCase(Locale.ROOT).split("\\s+");
        List<String> terms = new ArrayList<>(rawTerms.length);
        for (String term : rawTerms) {
            if (!term.isEmpty()) {
                terms.add(term);
            }
        }
        return terms.toArray(new String[0]);
    }

    public static void appendHighlightedText(AttributedStringBuilder target,
                                             String text,
                                             String[] lowerTerms,
                                             AttributedStyle baseStyle,
                                             AttributedStyle highlightStyle) {
        if (text == null || text.isEmpty()) {
            return;
        }
        if (lowerTerms == null || lowerTerms.length == 0) {
            target.style(baseStyle).append(text);
            return;
        }

        boolean[] matched = new boolean[text.length()];
        for (String term : lowerTerms) {
            int termLen = term.length();
            if (termLen == 0 || termLen > text.length()) {
                continue;
            }
            int maxStart = text.length() - termLen;
            for (int i = 0; i <= maxStart; i++) {
                if (text.regionMatches(true, i, term, 0, termLen)) {
                    for (int j = i; j < i + termLen; j++) {
                        matched[j] = true;
                    }
                }
            }
        }

        int spanStart = 0;
        boolean currentMatch = matched[0];
        for (int i = 1; i < text.length(); i++) {
            if (matched[i] != currentMatch) {
                target.style(currentMatch ? highlightStyle : baseStyle)
                        .append(text, spanStart, i);
                spanStart = i;
                currentMatch = matched[i];
            }
        }
        target.style(currentMatch ? highlightStyle : baseStyle)
                .append(text, spanStart, text.length());
    }
}