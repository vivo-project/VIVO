package edu.cornell.mannlib.vivo.orcid.service;

import java.io.IOException;

import edu.cornell.mannlib.vitro.webapp.modelaccess.ContextModelAccess;
import edu.cornell.mannlib.vitro.webapp.modelaccess.ModelAccess;
import edu.cornell.mannlib.vitro.webapp.modelaccess.ModelNames;
import edu.cornell.mannlib.vitro.webapp.rdfservice.RDFService;
import edu.cornell.mannlib.vivo.orcid.controller.OrcidTokenExchange;
import edu.cornell.mannlib.vivo.orcid.export.ExportResult;
import edu.cornell.mannlib.vivo.orcid.export.ExportSet;
import edu.cornell.mannlib.vivo.orcid.export.OrcidExportDataLoader;
import edu.cornell.mannlib.vivo.orcid.util.OrcidInternalOperationsUtil;
import edu.cornell.mannlib.vivo.orcid.util.OrcidTokenRevokedException;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.apache.jena.ontology.OntModel;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.ResourceFactory;
import org.apache.jena.rdf.model.Statement;

public class OrcidSyncService {

    private static final Log log = LogFactory.getLog(OrcidSyncService.class);

    private final boolean sandboxed;

    private final OrcidExportDataLoader orcidExportDataLoader;

    private final OrcidTokenExchange tokenExchange;


    public OrcidSyncService(String clientId, String clientPassword, String environment, RDFService rdfService) {
        this(new OrcidExportDataLoader(rdfService),
            new OrcidTokenExchange(clientId, clientPassword, "sandbox".equals(environment)),
            "sandbox".equals(environment));
    }

    OrcidSyncService(OrcidExportDataLoader orcidExportDataLoader, OrcidTokenExchange tokenExchange,
                     boolean sandboxed) {
        this.orcidExportDataLoader = orcidExportDataLoader;
        this.tokenExchange = tokenExchange;
        this.sandboxed = sandboxed;
    }

    public void syncOrcidIndividual(String individual, String accessToken) {
        log.info("SYNCING: " + individual);

        String orcidId = OrcidInternalOperationsUtil.readOrcidIdForUser((individual));
        if (orcidId == null) {
            return;
        }

        ExportSet[] exportSets = {ExportSet.EDUCATION, ExportSet.EMPLOYMENTS, ExportSet.WORKS};
        boolean tokenRefreshed = false;
        int current = 0;

        while (current < exportSets.length) {
            try {
                ExportResult result = orcidExportDataLoader.exportSetForIndividual(individual,
                    exportSets[current], orcidId, accessToken, sandboxed);
                log.info("ORCID export of " + exportSets[current] + " for " + individual + ": " + result + ".");
                current++;
            } catch (OrcidTokenRevokedException e) {
                if (tokenRefreshed) {
                    log.warn("ORCID rejected a freshly refreshed access token for " + individual + ", aborting sync "
                        + "and removing stored credentials. The user has to reconnect their ORCID account. Reason: "
                        + e.getMessage());
                    OrcidInternalOperationsUtil.removeOrcidCredentialsForUser(individual);
                    return;
                }

                log.info("ORCID rejected the access token for " + individual + ", obtaining a new one with the "
                    + "refresh token. Reason: " + e.getMessage());
                if (!refreshStoredToken(individual)) {
                    log.warn("Aborting sync for " + individual + ": no valid ORCID access token could be obtained.");
                    return;
                }

                accessToken = readStoredAccessToken(individual);
                if (accessToken == null) {
                    log.warn("Aborting sync for " + individual + ": refreshed ORCID access token was not stored.");
                    return;
                }
                tokenRefreshed = true;
                // Push the failed set again. Records that are already pushed are sent as updates.
            }
        }
    }

    public boolean refreshTokenIfExpired(String individualUri) {
        OntModel model = getOntModel();
        Resource individual = model.getResource(individualUri);

        Statement createdAt = model.getProperty(individual,
            ResourceFactory.createProperty(OrcidInternalOperationsUtil.TOKEN_CREATED_AT_PROPERTY));
        Statement expiresIn = model.getProperty(individual,
            ResourceFactory.createProperty(OrcidInternalOperationsUtil.TOKEN_EXPIRES_IN_PROPERTY));

        if (createdAt == null || expiresIn == null ||
            !createdAt.getObject().isLiteral() || !expiresIn.getObject().isLiteral()) {
            return true;
        }

        if (!OrcidInternalOperationsUtil.shouldCleanup(createdAt.getLong(), expiresIn.getInt())) {
            return true;
        }

        return refreshStoredToken(individualUri);
    }

    private boolean refreshStoredToken(String individualUri) {
        OntModel model = getOntModel();
        Statement refreshToken = model.getProperty(model.getResource(individualUri),
            ResourceFactory.createProperty(OrcidInternalOperationsUtil.REFRESH_TOKEN_PROPERTY));

        if (refreshToken == null || !refreshToken.getObject().isLiteral()) {
            log.warn("ORCID access token for " + individualUri + " is no longer usable and no refresh token is "
                + "stored. Removing stored credentials.");
            OrcidInternalOperationsUtil.removeOrcidCredentialsForUser(individualUri);
            return false;
        }

        return refreshToken(individualUri, refreshToken.getLiteral().getString());
    }

    private String readStoredAccessToken(String individualUri) {
        OntModel model = getOntModel();
        Statement accessToken = model.getProperty(model.getResource(individualUri),
            ResourceFactory.createProperty(OrcidInternalOperationsUtil.ACCESS_TOKEN_PROPERTY));

        if (accessToken == null || !accessToken.getObject().isLiteral()) {
            return null;
        }

        return accessToken.getLiteral().getString();
    }

    private boolean refreshToken(String individualUri, String encryptedRefreshToken) {
        String refreshToken = OrcidInternalOperationsUtil.decryptSecret(encryptedRefreshToken);
        if (refreshToken == null) {
            log.warn("Stored ORCID refresh token for " + individualUri + " cannot be decrypted, removing stored "
                + "credentials. Check orcid.secrets.encryptionKey.");
            OrcidInternalOperationsUtil.removeOrcidCredentialsForUser(individualUri);
            return false;
        }

        try {
            OrcidTokenExchange.OrcidTokenResponse tokenResponse = tokenExchange.refreshToken(refreshToken);

            OrcidInternalOperationsUtil.updateOrcidCredentialsForUser(
                individualUri,
                tokenResponse.getAccessToken(),
                tokenResponse.getRefreshToken(),
                tokenResponse.getExpiresIn()
            );
            log.info("Refreshed ORCID access token for " + individualUri);
            return true;
        } catch (OrcidTokenExchange.TokenRejectedException e) {
            log.warn("ORCID rejected token refresh for " + individualUri + ", removing stored credentials. Reason: "
                + e.getMessage());
            OrcidInternalOperationsUtil.removeOrcidCredentialsForUser(individualUri);
            return false;
        } catch (IOException e) {
            log.warn("Refreshing of ORCID access token failed for " + individualUri + ", reason: " +
                e.getMessage());
            return false;
        }
    }

    private OntModel getOntModel() {
        ContextModelAccess cma = ModelAccess.getInstance();
        return cma.getOntModel(ModelNames.INTEGRATION_SETTINGS);
    }
}
