package edu.cornell.mannlib.vivo.orcid.controller;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.IOException;

import edu.cornell.mannlib.vivo.orcid.OrcidTestEnvironment.CannedResponse;
import edu.cornell.mannlib.vivo.orcid.OrcidTestEnvironment.FakeOrcidServer;
import edu.cornell.mannlib.vivo.orcid.OrcidTestEnvironment.RecordedRequest;
import org.junit.Test;

public class OrcidTokenExchangeTest {

    private static final String TOKEN_RESPONSE = "{\"access_token\":\"new-access\",\"token_type\":\"bearer\","
        + "\"refresh_token\":\"new-refresh\",\"expires_in\":631138518,\"scope\":\"/activities/update /person/update\","
        + "\"name\":\"Test Person\",\"orcid\":\"0000-0001-2345-6789\"}";

    @Test
    public void refreshSendsRefreshGrantAndParsesResponse() throws IOException {
        try (FakeOrcidServer orcid = new FakeOrcidServer(request -> CannedResponse.of(200, TOKEN_RESPONSE))) {

            OrcidTokenExchange.OrcidTokenResponse response = exchange(orcid).refreshToken("old-refresh");

            assertEquals("new-access", response.getAccessToken());
            assertEquals("new-refresh", response.getRefreshToken());
            assertEquals(631138518, response.getExpiresIn());
            assertEquals("0000-0001-2345-6789", response.getOrcid());

            RecordedRequest request = orcid.requests().get(0);
            assertEquals("POST", request.method);
            assertEquals("/oauth/token", request.path);
            assertEquals("application/x-www-form-urlencoded", request.contentType);
            assertEquals("client_id=client-id&client_secret=client-secret&grant_type=refresh_token"
                + "&refresh_token=old-refresh", request.body);
        }
    }

    @Test
    public void reusedAuthorizationCodeIsReportedAsRejectedToken() throws IOException {
        try (FakeOrcidServer orcid = new FakeOrcidServer(request -> CannedResponse.of(401,
            "{\"error_description\":\"Reused authorization code: ZI77vm\",\"error\":\"invalid_grant\"}"))) {

            exchange(orcid).exchangeCodeForToken("ZI77vm");
            fail("Expected TokenRejectedException");
        } catch (OrcidTokenExchange.TokenRejectedException e) {
            assertTrue(e.getMessage(), e.getMessage().contains("Reused authorization code"));
        }
    }

    @Test
    public void serverErrorIsNotReportedAsRejectedToken() throws IOException {
        try (FakeOrcidServer orcid = new FakeOrcidServer(request -> CannedResponse.of(503, "{}"))) {

            exchange(orcid).refreshToken("old-refresh");
            fail("Expected IOException");
        } catch (IOException e) {
            assertFalse(e instanceof OrcidTokenExchange.TokenRejectedException);
            assertTrue(e.getMessage(), e.getMessage().contains("503"));
        }
    }

    private static OrcidTokenExchange exchange(FakeOrcidServer orcid) {
        return new OrcidTokenExchange("client-id", "client-secret", orcid.baseUrl() + "/oauth/token");
    }
}
