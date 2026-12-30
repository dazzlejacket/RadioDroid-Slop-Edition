/*
 * Ported from radiodroid-desktop commit 94c7edc (GPL-3.0), where this
 * shared HTML-to-visible-text helper was introduced for radio and archive
 * metadata.
 */
package net.programmierecke.radiodroid2.utils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns the small pieces of HTML that radio and archive interfaces publish
 * into the text a listener expects to read. It decodes entities without
 * changing the words of a title and never guesses at missing information.
 */
public final class HtmlText {
    private HtmlText() {
    }

    /** A decimal or hexadecimal numeric entity of HTML. */
    private static final Pattern NUMERIC_ENTITY = Pattern.compile("&#(x[0-9A-Fa-f]+|[0-9]+);");
    private static final Pattern HTML_TAG = Pattern.compile("<[^>]*>");
    private static final Pattern WHITESPACE = Pattern.compile("\s+");

    /** Clears the entities and the tags out of a piece of HTML. */
    @NonNull
    public static String text(@Nullable String html) {
        if (html == null) {
            return "";
        }
        String tagged = HTML_TAG.matcher(html).replaceAll(" ");
        StringBuffer decodedNumeric = new StringBuffer();
        Matcher numeric = NUMERIC_ENTITY.matcher(tagged);
        while (numeric.find()) {
            String entity = numeric.group(1);
            String replacement = numeric.group(0);
            try {
                int codePoint = entity.charAt(0) == 'x' || entity.charAt(0) == 'X'
                        ? Integer.parseInt(entity.substring(1), 16)
                        : Integer.parseInt(entity, 10);
                if (codePoint >= 0 && codePoint <= Character.MAX_CODE_POINT) {
                    replacement = new String(Character.toChars(codePoint));
                }
            } catch (IllegalArgumentException e) {
                // Keep an entity that is not a number HTML can mean.
            }
            numeric.appendReplacement(decodedNumeric, Matcher.quoteReplacement(replacement));
        }
        numeric.appendTail(decodedNumeric);
        String text = decodedNumeric.toString().replace("&amp;", "&")
                .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
                .replace("&#39;", "'").replace("&apos;", "'").replace("&nbsp;", " ")
                .replace("&mdash;", "—").replace("&ndash;", "–")
                .replace("&hellip;", "…")
                .replace("&lsquo;", "‘").replace("&rsquo;", "’")
                .replace("&ldquo;", "“").replace("&rdquo;", "”")
                .replace("&rarr;", "→").replace("&larr;", "←")
                .replace("&middot;", "·").replace("&bull;", "•")
                .replace("&times;", "×").replace("&deg;", "°")
                .replace("&copy;", "©").replace("&reg;", "®").replace("&trade;", "™")
                .replace("&eacute;", "é").replace("&egrave;", "è").replace("&ecirc;", "ê")
                .replace("&aacute;", "á").replace("&agrave;", "à").replace("&acirc;", "â").replace("&auml;", "ä")
                .replace("&iacute;", "í").replace("&igrave;", "ì").replace("&icirc;", "î").replace("&iuml;", "ï")
                .replace("&oacute;", "ó").replace("&ograve;", "ò").replace("&ocirc;", "ô").replace("&ouml;", "ö")
                .replace("&uacute;", "ú").replace("&ugrave;", "ù").replace("&ucirc;", "û").replace("&uuml;", "ü")
                .replace("&ntilde;", "ñ").replace("&ccedil;", "ç")
                .replace("&Eacute;", "É").replace("&Aacute;", "Á").replace("&Oacute;", "Ó").replace("&Ntilde;", "Ñ");
        return WHITESPACE.matcher(text).replaceAll(" ").trim();
    }
}
