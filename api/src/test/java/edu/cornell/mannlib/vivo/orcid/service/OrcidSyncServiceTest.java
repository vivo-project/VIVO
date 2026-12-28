package edu.cornell.mannlib.vivo.orcid.service;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import edu.cornell.mannlib.vivo.orcid.OrcidIdDataGetter;
import edu.cornell.mannlib.vivo.orcid.OrcidTestEnvironment;
import edu.cornell.mannlib.vivo.orcid.controller.OrcidTokenExchange;
import edu.cornell.mannlib.vivo.orcid.export.ExportResult;
import edu.cornell.mannlib.vivo.orcid.export.ExportSet;
import edu.cornell.mannlib.vivo.orcid.export.OrcidExportDataLoader;
import edu.cornell.mannlib.vivo.orcid.util.OrcidInternalOperationsUtil;
import edu.cornell.mannlib.vivo.orcid.util.OrcidTokenRevokedException;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.ResourceFactory;
import org.apache.jena.rdf.model.Statement;
import org.junit.Before;
import org.junit.Test;

public class OrcidSyncServiceTest {

    private static final String PERSON = "http://example.org/individual/person1";

    private static final String ORCID_ID = "0000-0001-2345-6789";

    private OrcidTestEnvironment env;

    private RecordingLoader loader;

    private FakeTokenExchange tokenExchange;

    private OrcidSyncService syncService;

    @Before
    public void setUp() {
        env = OrcidTestEnvironment.install();
        OrcidInternalOperationsUtil.updateOrcidIdForUser(PERSON, ORCID_ID);
        OrcidInternalOperationsUtil.updateOrcidCredentialsForUser(PERSON, "old-access", "refresh-1", 3600);
        OrcidInternalOperationsUtil.setAllowPushStatusForIndividual(PERSON, true);

        loader = new RecordingLoader();
        tokenExchange = new FakeTokenExchange();
        syncService = new OrcidSyncService(loader, tokenExchange, true);
    }

    @Test
    public void validTokenExportsAllSetsWithoutRefreshing() {
        sync();

        assertEquals(Arrays.asList("EDUCATION:old-access", "EMPLOYMENTS:old-access", "WORKS:old-access"),
            loader.calls);
        assertEquals(0, tokenExchange.refreshCalls);
    }

    @Test
    public void rejectedTokenIsRefreshedAndSyncResumesWithFailedSet() {
        loader.rejectedTokens.add("old-access");
        tokenExchange.response = tokenResponse("new-access", "refresh-2");

        sync();

        assertEquals(Arrays.asList("EDUCATION:old-access", "EDUCATION:new-access", "EMPLOYMENTS:new-access",
            "WORKS:new-access"), loader.calls);
        assertEquals("refresh-1", tokenExchange.lastRefreshToken);
        assertEquals("new-access", storedSecret(OrcidInternalOperationsUtil.ACCESS_TOKEN_PROPERTY));
        assertEquals("refresh-2", storedSecret(OrcidInternalOperationsUtil.REFRESH_TOKEN_PROPERTY));
        assertTrue(OrcidInternalOperationsUtil.getAllowPushStatusForIndividual(PERSON));
    }

    @Test
    public void rejectionInLaterSetDoesNotRepeatCompletedSets() {
        loader.rejectedCalls.add("WORKS:old-access");
        tokenExchange.response = tokenResponse("new-access", "refresh-2");

        sync();

        assertEquals(Arrays.asList("EDUCATION:old-access", "EMPLOYMENTS:old-access", "WORKS:old-access",
            "WORKS:new-access"), loader.calls);
    }

    @Test
    public void rejectedRefreshTokenRemovesCredentials() {
        loader.rejectedTokens.add("old-access");
        tokenExchange.failure = new OrcidTokenExchange.TokenRejectedException(
            "Token exchange failed: 400 - {\"error\":\"invalid_grant\"}");

        sync();

        assertEquals(Arrays.asList("EDUCATION:old-access"), loader.calls);
        assertCredentialsRemoved();
    }

    @Test
    public void unreachableOrcidKeepsCredentialsForNextAttempt() {
        loader.rejectedTokens.add("old-access");
        tokenExchange.failure = new IOException("Read timed out");

        sync();

        assertEquals(Arrays.asList("EDUCATION:old-access"), loader.calls);
        assertEquals("old-access", storedSecret(OrcidInternalOperationsUtil.ACCESS_TOKEN_PROPERTY));
        assertEquals("refresh-1", storedSecret(OrcidInternalOperationsUtil.REFRESH_TOKEN_PROPERTY));
        assertTrue(OrcidInternalOperationsUtil.getAllowPushStatusForIndividual(PERSON));
    }

    @Test
    public void refreshedTokenAlsoRejectedRemovesCredentialsWithoutLooping() {
        loader.rejectedTokens.add("old-access");
        loader.rejectedTokens.add("new-access");
        tokenExchange.response = tokenResponse("new-access", "refresh-2");

        sync();

        assertEquals(Arrays.asList("EDUCATION:old-access", "EDUCATION:new-access"), loader.calls);
        assertEquals(1, tokenExchange.refreshCalls);
        assertCredentialsRemoved();
    }

    @Test
    public void missingRefreshTokenRemovesCredentials() {
        env.integrationSettings.removeAll(person(),
            ResourceFactory.createProperty(OrcidInternalOperationsUtil.REFRESH_TOKEN_PROPERTY), null);
        loader.rejectedTokens.add("old-access");

        sync();

        assertEquals(0, tokenExchange.refreshCalls);
        assertCredentialsRemoved();
    }

    @Test
    public void undecryptableTokensRemoveCredentialsWithoutCallingOrcid() {
        env.integrationSettings.removeAll(person(),
            ResourceFactory.createProperty(OrcidInternalOperationsUtil.REFRESH_TOKEN_PROPERTY), null);
        env.integrationSettings.add(person(),
            ResourceFactory.createProperty(OrcidInternalOperationsUtil.REFRESH_TOKEN_PROPERTY),
            ResourceFactory.createTypedLiteral("encrypted-with-old-key"));

        syncService.syncOrcidIndividual(PERSON, "encrypted-with-old-key");

        assertEquals(Arrays.asList("EDUCATION:null"), loader.calls);
        assertEquals(0, tokenExchange.refreshCalls);
        assertCredentialsRemoved();
    }

    @Test
    public void expiredTokenIsRefreshedBeforeSync() {
        env.integrationSettings.removeAll(person(),
            ResourceFactory.createProperty(OrcidInternalOperationsUtil.TOKEN_CREATED_AT_PROPERTY), null);
        env.integrationSettings.add(person(),
            ResourceFactory.createProperty(OrcidInternalOperationsUtil.TOKEN_CREATED_AT_PROPERTY),
            ResourceFactory.createTypedLiteral(1L));
        tokenExchange.response = tokenResponse("new-access", "refresh-2");

        assertTrue(syncService.refreshTokenIfExpired(PERSON));
        assertEquals("new-access", storedSecret(OrcidInternalOperationsUtil.ACCESS_TOKEN_PROPERTY));
    }

    private void sync() {
        syncService.syncOrcidIndividual(PERSON, OrcidInternalOperationsUtil.encryptSecret("old-access"));
    }

    private void assertCredentialsRemoved() {
        assertFalse(OrcidInternalOperationsUtil.hasConfiguredPushCredentials(PERSON));
        assertFalse(OrcidInternalOperationsUtil.getAllowPushStatusForIndividual(PERSON));
        assertFalse(env.integrationSettings.contains(person(),
            ResourceFactory.createProperty(OrcidInternalOperationsUtil.REFRESH_TOKEN_PROPERTY), (RDFNode) null));
        assertTrue(env.abox.contains(person(), ResourceFactory.createProperty(OrcidIdDataGetter.ORCID_ID),
            (RDFNode) null));
    }

    private String storedSecret(String property) {
        Statement statement = env.integrationSettings.getProperty(person(),
            ResourceFactory.createProperty(property));
        return OrcidInternalOperationsUtil.decryptSecret(statement.getLiteral().getString());
    }

    private static Resource person() {
        return ResourceFactory.createResource(PERSON);
    }

    private static OrcidTokenExchange.OrcidTokenResponse tokenResponse(String accessToken, String refreshToken) {
        return new OrcidTokenExchange.OrcidTokenResponse(accessToken, refreshToken, "bearer",
            "/activities/update /person/update", 3600, ORCID_ID, "Test Person");
    }

    private static final class RecordingLoader extends OrcidExportDataLoader {

        final List<String> calls = new ArrayList<>();

        final Set<String> rejectedTokens = new HashSet<>();

        final Set<String> rejectedCalls = new HashSet<>();

        RecordingLoader() {
            super(null, "en");
        }

        @Override
        public ExportResult exportSetForIndividual(String individualUri, ExportSet exportSet, String orcidId,
                                                   String accessToken, boolean sandboxed)
            throws OrcidTokenRevokedException {
            String token = OrcidInternalOperationsUtil.decryptSecret(accessToken);
            String call = exportSet + ":" + token;
            calls.add(call);

            if (token == null || rejectedTokens.contains(token) || rejectedCalls.contains(call)) {
                throw new OrcidTokenRevokedException("401 - {\"error\":\"invalid_token\"}");
            }
            return new ExportResult();
        }
    }

    private static final class FakeTokenExchange extends OrcidTokenExchange {

        OrcidTokenResponse response;

        IOException failure;

        int refreshCalls;

        String lastRefreshToken;

        FakeTokenExchange() {
            super("client-id", "client-secret", true);
        }

        @Override
        public OrcidTokenResponse refreshToken(String refreshToken) throws IOException {
            refreshCalls++;
            lastRefreshToken = refreshToken;
            if (failure != null) {
                throw failure;
            }
            return response;
        }
    }
}
