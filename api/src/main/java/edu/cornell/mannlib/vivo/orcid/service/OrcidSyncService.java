package edu.cornell.mannlib.vivo.orcid.service;

import java.io.IOException;

import edu.cornell.mannlib.vitro.webapp.modelaccess.ContextModelAccess;
import edu.cornell.mannlib.vitro.webapp.modelaccess.ModelAccess;
import edu.cornell.mannlib.vitro.webapp.modelaccess.ModelNames;
import edu.cornell.mannlib.vitro.webapp.rdfservice.RDFService;
import edu.cornell.mannlib.vivo.orcid.controller.OrcidTokenExchange;
import edu.cornell.mannlib.vivo.orcid.export.ExportSet;
import edu.cornell.mannlib.vivo.orcid.export.OrcidExportDataLoader;
import edu.cornell.mannlib.vivo.orcid.util.OrcidInternalOperationsUtil;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.apache.jena.ontology.OntModel;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.ResourceFactory;
import org.apache.jena.rdf.model.Statement;

public class OrcidSyncService {

    private static final Log log = LogFactory.getLog(OrcidSyncService.class);

    private final String clientId;

    private final String clientPassword;

    private final boolean sandboxed;

    private final OrcidExportDataLoader orcidExportDataLoader;


    public OrcidSyncService(String clientId, String clientPassword, String environment, RDFService rdfService) {
        this.clientId = clientId;
        this.clientPassword = clientPassword;
        this.sandboxed = "sandbox".equals(environment);
        this.orcidExportDataLoader = new OrcidExportDataLoader(rdfService);
    }

    public void syncOrcidIndividual(String individual, String accessToken) {
        log.info("SYNCING: " + individual);

        String orcidId = OrcidInternalOperationsUtil.readOrcidIdForUser((individual));
        if (orcidId == null) {
            return; // should never happen
        }

        orcidExportDataLoader.exportSetForIndividual(individual, ExportSet.EDUCATION, orcidId, accessToken,
            sandboxed);
        orcidExportDataLoader.exportSetForIndividual(individual, ExportSet.EMPLOYMENTS, orcidId,
            accessToken, sandboxed);
        orcidExportDataLoader.exportSetForIndividual(individual, ExportSet.WORKS, orcidId, accessToken,
            sandboxed);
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

        Statement refreshToken = model.getProperty(individual,
            ResourceFactory.createProperty(OrcidInternalOperationsUtil.REFRESH_TOKEN_PROPERTY));
        if (refreshToken == null || !refreshToken.getObject().isLiteral()) {
            log.warn("ORCID access token for " + individualUri + " has expired and no refresh token is stored. "
                + "Removing stored credentials.");
            OrcidInternalOperationsUtil.removeOrcidCredentialsForUser(individualUri);
            return false;
        }

        return refreshToken(individualUri, refreshToken.getLiteral().getString());
    }

    private boolean refreshToken(String individualUri, String encryptedRefreshToken) {
        OrcidTokenExchange tokenExchanger = new OrcidTokenExchange(clientId, clientPassword, sandboxed);

        try {
            OrcidTokenExchange.OrcidTokenResponse tokenResponse =
                tokenExchanger.refreshToken(OrcidInternalOperationsUtil.decryptSecret(encryptedRefreshToken));

            OrcidInternalOperationsUtil.updateOrcidCredentialsForUser(
                individualUri,
                tokenResponse.getAccessToken(),
                tokenResponse.getRefreshToken(),
                tokenResponse.getExpiresIn()
            );
            log.info("Refreshed expired ORCID access token for " + individualUri);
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
