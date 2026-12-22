package edu.cornell.mannlib.vivo.orcid.export.converter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LanguageSupportTest {

    private static final String PREFERRED = "en";

    @Test
    public void preferredLanguageWinsOverUntaggedAndOther() {
        assertTrue(LanguageSupport.isBetterValue("Title", "en-US", "Naslov", null, PREFERRED));
        assertTrue(LanguageSupport.isBetterValue("Naslov", null, "Titel", "de", PREFERRED));
        assertFalse(LanguageSupport.isBetterValue("Titel", "de", "Title", "en", PREFERRED));
    }

    @Test
    public void tieIsBrokenByValue() {
        assertTrue(LanguageSupport.isBetterValue("A title", "en", "B title", "en", PREFERRED));
        assertFalse(LanguageSupport.isBetterValue("B title", "en", "A title", "en", PREFERRED));
    }

    @Test
    public void languageTagIsMappedToOrcidCode() {
        assertEquals("en", LanguageSupport.toOrcidLanguageCode("en-US"));
        assertEquals("sr", LanguageSupport.toOrcidLanguageCode("sr-Latn-RS"));
        assertNull(LanguageSupport.toOrcidLanguageCode("x-private"));
        assertNull(LanguageSupport.toOrcidLanguageCode(null));
    }
}
