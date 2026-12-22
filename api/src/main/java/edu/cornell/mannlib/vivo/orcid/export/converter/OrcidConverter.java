package edu.cornell.mannlib.vivo.orcid.export.converter;

import java.util.Map;

import edu.cornell.mannlib.vivo.orcid.export.OrcidExportDataLoader;
import edu.cornell.mannlib.vivo.orcid.export.OrcidExportException;
import edu.cornell.mannlib.vivo.orcid.export.model.common.BaseEntityDTO;

// Create a new instance for each export run because instances keep batch data.
public interface OrcidConverter<T extends BaseEntityDTO> {

    String getEndpoint();

    String buildDetailQuery(String valuesBlock);

    default void loadBatchData(String valuesBlock, OrcidExportDataLoader dataLoader) throws OrcidExportException {
    }

    T toOrcidModel(Map<String, String> record, OrcidExportDataLoader dataLoader) throws OrcidExportException;
}
