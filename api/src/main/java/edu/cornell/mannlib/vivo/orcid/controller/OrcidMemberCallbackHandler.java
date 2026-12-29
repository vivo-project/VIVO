package edu.cornell.mannlib.vivo.orcid.controller;

import static edu.cornell.mannlib.vivo.orcid.controller.OrcidConfirmationState.Progress.GOT_PROFILE;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import javax.servlet.http.HttpServletResponse;

import edu.cornell.mannlib.orcidclient.OrcidClientException;
import edu.cornell.mannlib.orcidclient.context.OrcidClientContext;
import edu.cornell.mannlib.vitro.webapp.controller.VitroRequest;
import edu.cornell.mannlib.vivo.orcid.util.OrcidInternalOperationsUtil;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

public class OrcidMemberCallbackHandler extends OrcidAbstractHandler {

    private static final Log log = LogFactory
        .getLog(OrcidMemberCallbackHandler.class);

    // ORCID revokes all tokens of a code that is used again. Do not send a used code to ORCID.
    private static final long USED_CODE_RETENTION_MILLIS = 10 * 60 * 1000L;

    private static final Map<String, Long> USED_AUTHORIZATION_CODES = new ConcurrentHashMap<>();

    private final HttpServletResponse httpServletResponse;


    public OrcidMemberCallbackHandler(VitroRequest vreq, HttpServletResponse resp) {
        super(vreq);
        this.httpServletResponse = resp;
    }

    public void exec() throws OrcidClientException, IOException {
        String authorizationCode = vreq.getParameter("code");
        String error = vreq.getParameter("error");

        if (error != null) {
            throw new OrcidClientException("An error occurred:" + error);
        }

        if (authorizationCode == null || authorizationCode.trim().isEmpty()) {
            throw new OrcidClientException("Missing authorization code.");
        }

        Object profileUriAttribute = vreq.getSession().getAttribute("profileUri");
        if (profileUriAttribute == null) {
            throw new OrcidClientException("No profile is associated with the ORCID callback. The session may have "
                + "expired, or the callback host differs from the host the user started from.");
        }
        String individualUri = profileUriAttribute.toString();

        if (!markCodeAsUsed(authorizationCode)) {
            log.warn("Ignoring repeated ORCID callback for " + individualUri + ", authorization code was already "
                + "used.");
            redirectToProfile(individualUri);
            return;
        }

        OrcidTokenExchange tokenExchanger = new OrcidTokenExchange(
            occ.getSetting(OrcidClientContext.Setting.CLIENT_ID),
            occ.getSetting(OrcidClientContext.Setting.CLIENT_SECRET),
            occ.getSetting(OrcidClientContext.Setting.API_ENVIRONMENT).equals("sandbox")
        );

        OrcidTokenExchange.OrcidTokenResponse tokenResponse;
        try {
            tokenResponse = tokenExchanger.exchangeCodeForToken(authorizationCode);
        } catch (IOException e) {
            throw new OrcidClientException("Exchanging the ORCID authorization code for " + individualUri
                + " failed.", e);
        }

        OrcidInternalOperationsUtil.updateOrcidIdForUser(individualUri, tokenResponse.getOrcid());
        OrcidInternalOperationsUtil.updateOrcidCredentialsForUser(individualUri, tokenResponse.getAccessToken(),
            tokenResponse.getRefreshToken(), tokenResponse.getExpiresIn());
        OrcidInternalOperationsUtil.setAllowPushStatusForIndividual(individualUri, true);

        try {
            state.progress(GOT_PROFILE, manager.createReadPublicBioAction().execute(tokenResponse.getOrcid()));
            recordConfirmation();
        } catch (OrcidClientException | RuntimeException e) {
            log.warn("Connected ORCID account " + tokenResponse.getOrcid() + " for " + individualUri
                + ", but reading the public ORCID profile failed.", e);
        }

        redirectToProfile(individualUri);
    }

    private static boolean markCodeAsUsed(String authorizationCode) {
        return markCodeAsUsed(authorizationCode, System.currentTimeMillis());
    }

    static boolean markCodeAsUsed(String authorizationCode, long now) {
        USED_AUTHORIZATION_CODES.entrySet().removeIf(entry -> now - entry.getValue() > USED_CODE_RETENTION_MILLIS);
        return USED_AUTHORIZATION_CODES.putIfAbsent(authorizationCode, now) == null;
    }

    private void redirectToProfile(String individualUri) throws IOException {
        httpServletResponse.sendRedirect(
            occ.getSetting(OrcidClientContext.Setting.WEBAPP_BASE_URL) + "individual?uri=" + individualUri);
    }
}
