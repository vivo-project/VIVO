package edu.cornell.mannlib.vivo.orcid.export.converter;

import java.util.Locale;
import java.util.regex.Pattern;

public final class LanguageSupport {

    public static final String LANG_SUFFIX = "@lang";

    public static final String DEFAULT_LANGUAGE = "en";

    private static final Pattern ISO_639_1 = Pattern.compile("^[a-z]{2}$");


    private LanguageSupport() {
    }

    public static int languageRank(String languageTag, String preferredLanguage) {
        if (languageTag == null || languageTag.isEmpty()) {
            return 1;
        }

        return languageMatches(languageTag, preferredLanguage) ? 0 : 2;
    }

    public static boolean languageMatches(String languageTag, String languageRange) {
        if (languageTag == null || languageRange == null || languageRange.isEmpty()) {
            return false;
        }

        String tag = languageTag.toLowerCase(Locale.ROOT);
        String range = languageRange.toLowerCase(Locale.ROOT);

        return tag.equals(range) || tag.startsWith(range + "-");
    }

    public static boolean isBetterValue(String candidateValue, String candidateLanguage, String currentValue,
                                        String currentLanguage, String preferredLanguage) {
        int candidateRank = languageRank(candidateLanguage, preferredLanguage);
        int currentRank = languageRank(currentLanguage, preferredLanguage);

        if (candidateRank != currentRank) {
            return candidateRank < currentRank;
        }

        // Use the value to break ties so that the same data always gives the same output.
        return candidateValue.compareTo(currentValue) < 0;
    }

    public static String toOrcidLanguageCode(String languageTag) {
        if (languageTag == null || languageTag.isEmpty()) {
            return null;
        }

        String primary = languageTag.split("-", 2)[0].toLowerCase(Locale.ROOT);

        return ISO_639_1.matcher(primary).matches() ? primary : null;
    }
}
