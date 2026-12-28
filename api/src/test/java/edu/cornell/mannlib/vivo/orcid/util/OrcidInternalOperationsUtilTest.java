package edu.cornell.mannlib.vivo.orcid.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;

import edu.cornell.mannlib.vivo.orcid.OrcidTestEnvironment;
import org.junit.Before;
import org.junit.Test;
import stubs.edu.cornell.mannlib.vitro.webapp.config.ConfigurationPropertiesStub;

public class OrcidInternalOperationsUtilTest {

    private static final String OTHER_KEY = "ZmVkY2JhOTg3NjU0MzIxMGZlZGNiYTk4NzY1NDMyMTA=";

    @Before
    public void setUp() {
        OrcidTestEnvironment.install();
    }

    @Test
    public void encryptedSecretDecryptsToOriginal() {
        String encrypted = OrcidInternalOperationsUtil.encryptSecret("access-token");

        assertNotEquals("access-token", encrypted);
        assertEquals("access-token", OrcidInternalOperationsUtil.decryptSecret(encrypted));
    }

    @Test
    public void missingSecretDecryptsToNull() {
        assertNull(OrcidInternalOperationsUtil.decryptSecret(null));
    }

    @Test
    public void invalidBase64DecryptsToNull() {
        assertNull(OrcidInternalOperationsUtil.decryptSecret("not base64!"));
    }

    @Test
    public void wrongCiphertextLengthDecryptsToNull() {
        assertNull(OrcidInternalOperationsUtil.decryptSecret("YWJj"));
    }

    @Test
    public void secretEncryptedWithOtherKeyDecryptsToNull() {
        String encrypted = OrcidInternalOperationsUtil.encryptSecret("access-token");

        ConfigurationPropertiesStub changedKey = new ConfigurationPropertiesStub();
        changedKey.setProperty("orcid.secrets.encryptionKey", OTHER_KEY);
        changedKey.setBean(null);

        assertNull(OrcidInternalOperationsUtil.decryptSecret(encrypted));
    }
}
