package edu.cornell.mannlib.vivo.orcid.export;

import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import edu.cornell.mannlib.vitro.webapp.rdfservice.impl.jena.model.RDFServiceModel;
import edu.cornell.mannlib.vivo.orcid.export.converter.OrcidConverter;
import edu.cornell.mannlib.vivo.orcid.export.model.common.BaseEntityDTO;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;

final class OrcidExportTestSupport {

    static final String EX = "http://example.org/individual/";

    private OrcidExportTestSupport() {
    }

    static OrcidExportDataLoader loaderFor(String fixture) throws IOException {
        Model model = ModelFactory.createDefaultModel();

        try (InputStream in = OrcidExportTestSupport.class.getResourceAsStream(fixture)) {
            if (in == null) {
                throw new IOException("Fixture not found: " + fixture);
            }
            model.read(in, null, "TTL");
        }

        return new OrcidExportDataLoader(new RDFServiceModel(model), "en");
    }

    static <T extends BaseEntityDTO> T convertSingle(OrcidExportDataLoader loader, OrcidConverter<T> converter,
                                                     String resourceUri) throws OrcidExportException {
        List<Map<String, String>> records = loader.loadRecords(converter, Collections.singletonList(resourceUri));

        if (records.size() != 1) {
            throw new AssertionError("Expected one record for " + resourceUri + ", got " + records.size());
        }

        return converter.toOrcidModel(records.get(0), loader);
    }
}
