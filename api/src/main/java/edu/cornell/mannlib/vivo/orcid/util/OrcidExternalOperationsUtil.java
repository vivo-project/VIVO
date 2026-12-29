package edu.cornell.mannlib.vivo.orcid.util;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.stream.Collectors;

import javax.annotation.Nullable;

import com.fasterxml.jackson.databind.ObjectMapper;
import edu.cornell.mannlib.vivo.orcid.export.model.common.BaseEntityDTO;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

public class OrcidExternalOperationsUtil {

    public static final int CONNECT_TIMEOUT_MILLIS = 10_000;

    public static final int READ_TIMEOUT_MILLIS = 30_000;

    private static final Log log = LogFactory.getLog(OrcidExternalOperationsUtil.class);

    @Nullable
    public static String pushToOrcid(String orcidId, String endpoint, Object dto, String accessToken,
                                     boolean alreadyPushed, String resourceUri, boolean sandboxed) throws IOException {
        return pushToOrcid(sandboxed ? "https://api.sandbox.orcid.org/v3.0" : "https://api.orcid.org/v3.0",
            orcidId, endpoint, dto, accessToken, alreadyPushed, resourceUri);
    }

    @Nullable
    static String pushToOrcid(String apiBaseUrl, String orcidId, String endpoint, Object dto, String accessToken,
                              boolean alreadyPushed, String resourceUri) throws IOException {
        String url = String.format("%s/%s/%s",
            apiBaseUrl,
            orcidId
                .replace("http://orcid.org/", "")
                .replace("https://orcid.org/", ""),
            endpoint
        );

        String updateCode = null;
        if (alreadyPushed) {
            updateCode = OrcidInternalOperationsUtil.readOrcidUpdateCode(resourceUri);
            ((BaseEntityDTO) dto).setPutCode(Integer.parseInt(updateCode));
            url += "/" + updateCode;
        }

        String decryptedAccessToken = OrcidInternalOperationsUtil.decryptSecret(accessToken);
        if (decryptedAccessToken == null) {
            throw new OrcidTokenRevokedException("Stored ORCID access token is missing or cannot be decrypted.");
        }

        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();

        try {
            connection.setConnectTimeout(CONNECT_TIMEOUT_MILLIS);
            connection.setReadTimeout(READ_TIMEOUT_MILLIS);
            connection.setRequestMethod(alreadyPushed ? "PUT" : "POST");
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("Authorization", "Bearer " + decryptedAccessToken);
            connection.setDoOutput(true);

            String requestBody = convertToJson(dto);

            try (OutputStream os = connection.getOutputStream()) {
                byte[] input = requestBody.getBytes(StandardCharsets.UTF_8);
                os.write(input, 0, input.length);
            }

            int responseCode = connection.getResponseCode();

            if (responseCode == HttpURLConnection.HTTP_CREATED || responseCode == HttpURLConnection.HTTP_OK) {
                String location = connection.getHeaderField("Location");
                String putCode = location == null ? updateCode : location.substring(location.lastIndexOf('/') + 1);
                log.debug((alreadyPushed ? "Updated " : "Created ") + resourceUri + " in ORCID " + endpoint
                    + ", put-code " + putCode + ".");
                return putCode;
            } else {
                try (InputStream es = connection.getErrorStream();
                     BufferedReader reader = new BufferedReader(new InputStreamReader(es))) {
                    String errorResponse = reader.lines().collect(Collectors.joining());
                    log.warn("ORCID API request failed: " + responseCode + " - " + errorResponse);
                    if (responseCode == HttpURLConnection.HTTP_UNAUTHORIZED) {
                        throw new OrcidTokenRevokedException(
                            "ORCID rejected the access token: " + responseCode + " - " + errorResponse);
                    }
                    if (responseCode == HttpURLConnection.HTTP_NOT_FOUND && alreadyPushed) {
                        OrcidInternalOperationsUtil.setPushed(resourceUri, false);
                        return "RETRY";
                    }
                }
            }
        } finally {
            connection.disconnect();
        }

        return null;
    }

    private static String convertToJson(Object dto) throws IOException {
        ObjectMapper mapper = new ObjectMapper();
        return mapper.writeValueAsString(dto);
    }
}
