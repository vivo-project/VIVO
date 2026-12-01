/* $This file is distributed under the terms of the license in /doc/license.txt$ */

package org.vivoweb.webapp.createandlink;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import org.apache.commons.lang3.StringUtils;

import edu.cornell.mannlib.vitro.webapp.config.ConfigurationProperties;
import org.vivoweb.webapp.createandlink.crossref.CrossrefCreateAndLinkResourceProvider;
import org.vivoweb.webapp.createandlink.pubmed.PubMedCreateAndLinkResourceProvider;

public final class CreateAndLinkResourceProviderRegistry {

    private static final String PROVIDER_DOI = "doi";
    private static final String PROVIDER_PMID = "pmid";

    private static final Map<String, CreateAndLinkResourceProvider> providers = new HashMap<>();
    private static boolean providersRegistered = false;

    private CreateAndLinkResourceProviderRegistry() {
    }

    public static synchronized Set<String> getEnabledProviders(ConfigurationProperties props) {
        if (!providersRegistered) {
            registerProviders(props);
        }

        return providers.keySet();
    }

    public static synchronized void registerProviders(ConfigurationProperties props) {
        if (!providersRegistered) {
            String provStr = props.getProperty("createAndLink.providers", "doi, pmid");
            if (!StringUtils.isEmpty(provStr)) {
                String[] provArr = provStr.split("[,]");
                for (String provId : provArr) {
                    if (PROVIDER_DOI.equalsIgnoreCase(provId.trim())) {
                        providers.put(PROVIDER_DOI, new CrossrefCreateAndLinkResourceProvider());
                    } else if (PROVIDER_PMID.equalsIgnoreCase(provId.trim())) {
                        providers.put(PROVIDER_PMID, new PubMedCreateAndLinkResourceProvider());
                    }
                }
            }

            providersRegistered = true;
        }
    }

    public static synchronized CreateAndLinkResourceProvider getProvider(String providerId) {
        return providers.get(providerId);
    }
}
