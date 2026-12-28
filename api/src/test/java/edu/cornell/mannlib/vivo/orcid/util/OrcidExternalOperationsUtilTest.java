package edu.cornell.mannlib.vivo.orcid.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.IOException;
import java.util.Collections;
import java.util.Map;

import edu.cornell.mannlib.vivo.orcid.OrcidTestEnvironment;
import edu.cornell.mannlib.vivo.orcid.OrcidTestEnvironment.CannedResponse;
import edu.cornell.mannlib.vivo.orcid.OrcidTestEnvironment.FakeOrcidServer;
import edu.cornell.mannlib.vivo.orcid.OrcidTestEnvironment.RecordedRequest;
import edu.cornell.mannlib.vivo.orcid.export.model.common.BaseEntityDTO;
import org.junit.Before;
import org.junit.Test;

public class OrcidExternalOperationsUtilTest {

    private static final String ORCID_ID = "https://orcid.org/0000-0001-2345-6789";

    private static final String RESOURCE = "http://example.org/individual/work1";

    private static final Map<String, String> DTO = Collections.singletonMap("title", "A work");

    private String encryptedToken;

    @Before
    public void setUp() {
        OrcidTestEnvironment.install();
        encryptedToken = OrcidInternalOperationsUtil.encryptSecret("access-token");
    }

    @Test
    public void createdRecordReturnsPutCodeFromLocation() throws IOException {
        try (FakeOrcidServer orcid = new FakeOrcidServer(request ->
            CannedResponse.created("https://api.sandbox.orcid.org/v3.0/0000-0001-2345-6789/work/12345"))) {

            String putCode = push(orcid, false);

            assertEquals("12345", putCode);
            RecordedRequest request = orcid.requests().get(0);
            assertEquals("POST", request.method);
            assertEquals("/0000-0001-2345-6789/work", request.path);
            assertEquals("Bearer access-token", request.authorization);
            assertEquals("{\"title\":\"A work\"}", request.body);
        }
    }

    @Test
    public void unauthorizedResponseThrowsTokenRevoked() throws IOException {
        try (FakeOrcidServer orcid = new FakeOrcidServer(request -> CannedResponse.of(401,
            "{\"error\":\"invalid_token\",\"error_description\":\"Invalid access token: access-token\"}"))) {

            push(orcid, false);
            fail("Expected OrcidTokenRevokedException");
        } catch (OrcidTokenRevokedException e) {
            assertTrue(e.getMessage(), e.getMessage().contains("invalid_token"));
        }
    }

    @Test
    public void undecryptableTokenIsNotSentToOrcid() throws IOException {
        try (FakeOrcidServer orcid = new FakeOrcidServer(request -> CannedResponse.created("/work/1"))) {
            try {
                OrcidExternalOperationsUtil.pushToOrcid(orcid.baseUrl(), ORCID_ID, "work", DTO, "not-encrypted",
                    false, RESOURCE);
                fail("Expected OrcidTokenRevokedException");
            } catch (OrcidTokenRevokedException e) {
                assertTrue(orcid.requests().isEmpty());
            }
        }
    }

    @Test
    public void otherErrorsAreNotTreatedAsRevokedToken() throws IOException {
        try (FakeOrcidServer orcid = new FakeOrcidServer(request ->
            CannedResponse.of(409, "{\"user-message\":\"Duplicate\"}"))) {

            assertNull(push(orcid, false));
        }
    }

    @Test
    public void successfulUpdateReturnsExistingPutCode() throws IOException {
        OrcidInternalOperationsUtil.markAsPushed(RESOURCE, "777");

        try (FakeOrcidServer orcid = new FakeOrcidServer(request -> CannedResponse.of(200, "{}"))) {
            String result = OrcidExternalOperationsUtil.pushToOrcid(orcid.baseUrl(), ORCID_ID, "work",
                new BaseEntityDTO(), encryptedToken, true, RESOURCE);

            assertEquals("777", result);
            assertEquals("PUT", orcid.requests().get(0).method);
        }
    }

    @Test
    public void updateOfRecordDeletedInOrcidAsksForRetryAsNewRecord() throws IOException {
        OrcidInternalOperationsUtil.markAsPushed(RESOURCE, "777");

        try (FakeOrcidServer orcid = new FakeOrcidServer(request -> CannedResponse.of(404, "{}"))) {
            String result = OrcidExternalOperationsUtil.pushToOrcid(orcid.baseUrl(), ORCID_ID, "work",
                new BaseEntityDTO(), encryptedToken, true, RESOURCE);

            assertEquals("RETRY", result);
            RecordedRequest request = orcid.requests().get(0);
            assertEquals("PUT", request.method);
            assertEquals("/0000-0001-2345-6789/work/777", request.path);
            assertTrue(request.body, request.body.contains("\"put-code\":777"));
            assertFalse(OrcidInternalOperationsUtil.wasResourcePushedInPast(RESOURCE));
        }
    }

    private String push(FakeOrcidServer orcid, boolean alreadyPushed) throws IOException {
        return OrcidExternalOperationsUtil.pushToOrcid(orcid.baseUrl(), ORCID_ID, "work", DTO, encryptedToken,
            alreadyPushed, RESOURCE);
    }
}
