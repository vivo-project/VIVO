package edu.cornell.mannlib.vivo.orcid.export;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.cornell.mannlib.vitro.webapp.config.ConfigurationProperties;
import edu.cornell.mannlib.vitro.webapp.controller.api.sparqlquery.InvalidQueryTypeException;
import edu.cornell.mannlib.vitro.webapp.controller.api.sparqlquery.SparqlQueryApiExecutor;
import edu.cornell.mannlib.vitro.webapp.rdfservice.RDFService;
import edu.cornell.mannlib.vitro.webapp.rdfservice.RDFServiceException;
import edu.cornell.mannlib.vitro.webapp.utils.http.AcceptHeaderParsingException;
import edu.cornell.mannlib.vitro.webapp.utils.http.NotAcceptableException;
import edu.cornell.mannlib.vivo.orcid.export.converter.EducationConverter;
import edu.cornell.mannlib.vivo.orcid.export.converter.EmploymentConverter;
import edu.cornell.mannlib.vivo.orcid.export.converter.LanguageSupport;
import edu.cornell.mannlib.vivo.orcid.export.converter.OrcidConverter;
import edu.cornell.mannlib.vivo.orcid.export.converter.WorkConverter;
import edu.cornell.mannlib.vivo.orcid.export.model.common.Address;
import edu.cornell.mannlib.vivo.orcid.export.model.common.BaseEntityDTO;
import edu.cornell.mannlib.vivo.orcid.export.model.common.Organization;
import edu.cornell.mannlib.vivo.orcid.export.model.involvement.InvolvementDTO;
import edu.cornell.mannlib.vivo.orcid.export.model.work.WorkDTO;
import edu.cornell.mannlib.vivo.orcid.util.OrcidExternalOperationsUtil;
import edu.cornell.mannlib.vivo.orcid.util.OrcidInternalOperationsUtil;
import edu.cornell.mannlib.vivo.orcid.util.OrcidTokenRevokedException;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

public class OrcidExportDataLoader {

    private static final Log log = LogFactory.getLog(OrcidExportDataLoader.class);

    private final RDFService rdfService;

    private final int BATCH_SIZE = 10;

    private final int MAX_RETRIES = 1;

    private final String preferredLanguage;


    public OrcidExportDataLoader(RDFService rdfService) {
        this(rdfService, ConfigurationProperties.getInstance()
            .getProperty("orcid.export.preferredLanguage", LanguageSupport.DEFAULT_LANGUAGE));
    }

    public OrcidExportDataLoader(RDFService rdfService, String preferredLanguage) {
        this.rdfService = rdfService;
        this.preferredLanguage = preferredLanguage;
    }

    public static String getSparqlQueryResponse(SparqlQueryApiExecutor core) throws IOException, RDFServiceException {
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        core.executeAndFormat(outputStream);

        String sparqlResponse = outputStream.toString("UTF-8");

        outputStream.close();

        return sparqlResponse;
    }

    public static List<Map<String, String>> parseBindings(String jsonResponse) throws IOException {
        ObjectMapper objectMapper = new ObjectMapper();
        JsonNode rootNode = objectMapper.readTree(jsonResponse);

        JsonNode bindingsNode = rootNode.path("results").path("bindings");

        List<Map<String, String>> recordsList = new ArrayList<>();

        for (JsonNode bindingNode : bindingsNode) {
            Map<String, String> recordMap = new HashMap<>();

            Iterator<Map.Entry<String, JsonNode>> fieldsIterator = bindingNode.fields();
            while (fieldsIterator.hasNext()) {
                Map.Entry<String, JsonNode> field = fieldsIterator.next();

                String fieldName = field.getKey();
                String fieldValue = field.getValue().path("value").asText();

                recordMap.put(fieldName, fieldValue);

                String language = field.getValue().path("xml:lang").asText("");
                if (!language.isEmpty()) {
                    recordMap.put(fieldName + LanguageSupport.LANG_SUFFIX, language);
                }
            }

            recordsList.add(recordMap);
        }

        return recordsList;
    }

    private static void putValue(Map<String, String> record, String key, String value, String language) {
        record.put(key, value);

        if (language != null) {
            record.put(key + LanguageSupport.LANG_SUFFIX, language);
        } else {
            record.remove(key + LanguageSupport.LANG_SUFFIX);
        }
    }

    public ExportResult exportSetForIndividual(String individualUri, ExportSet exportSet, String orcidId,
                                               String accessToken, boolean sandboxed)
        throws OrcidTokenRevokedException {
        OrcidConverter<? extends BaseEntityDTO> converter = createConverter(exportSet);
        ExportResult result = new ExportResult();

        List<String> resourceUris;
        try {
            resourceUris = findResourceUris(individualUri, exportSet);
        } catch (OrcidExportException e) {
            log.error("Unable to find " + exportSet + " resources for " + individualUri + ", skipping export.", e);
            return result;
        }

        for (int offset = 0; offset < resourceUris.size(); offset += BATCH_SIZE) {
            List<String> batch = resourceUris.subList(offset, Math.min(offset + BATCH_SIZE, resourceUris.size()));

            List<Map<String, String>> records;
            try {
                records = loadRecords(converter, batch);
            } catch (OrcidExportException e) {
                log.error("Unable to load " + exportSet + " batch " + batch + " for " + individualUri +
                    ", skipping batch.", e);
                result.recordFailed(batch.size());
                continue;
            }

            for (Map<String, String> record : records) {
                exportRecord(record, converter, orcidId, accessToken, sandboxed, result);
            }
        }

        return result;
    }

    List<Map<String, String>> loadRecords(OrcidConverter<? extends BaseEntityDTO> converter, List<String> batch)
        throws OrcidExportException {
        String valuesBlock = buildValuesBlock(batch);

        converter.loadBatchData(valuesBlock, this);

        return mergeRecordsByResource(runSparqlQuery(converter.buildDetailQuery(valuesBlock)), batch);
    }

    private void exportRecord(Map<String, String> record, OrcidConverter<? extends BaseEntityDTO> converter,
                              String orcidId, String accessToken, boolean sandboxed, ExportResult result)
        throws OrcidTokenRevokedException {
        String resourceUri = record.get("resource");

        BaseEntityDTO dto;
        try {
            dto = converter.toOrcidModel(record, this);
        } catch (OrcidExportException e) {
            log.error("Unable to convert " + resourceUri + " to ORCID " + converter.getEndpoint() +
                ", skipping it.", e);
            result.recordFailed(1);
            return;
        }

        if (!isRecordValid(dto)) {
            log.debug("Not pushing " + resourceUri + ", record is missing data required by ORCID.");
            result.recordSkipped();
            return;
        }

        boolean alreadyPushed = OrcidInternalOperationsUtil.wasResourcePushedInPast(resourceUri);
        boolean isRetryScenario = alreadyPushed;
        boolean tryPush = true;
        int retries = 0;
        boolean pushed = false;

        try {
            while (tryPush && retries <= MAX_RETRIES) {
                String updateCode =
                    OrcidExternalOperationsUtil.pushToOrcid(orcidId, converter.getEndpoint(), dto, accessToken,
                        alreadyPushed, resourceUri, sandboxed);

                if (!alreadyPushed && updateCode != null) {
                    OrcidInternalOperationsUtil.markAsPushed(resourceUri, updateCode);
                    pushed = true;
                    tryPush = false;
                } else if (isRetryScenario && updateCode != null && updateCode.equals("RETRY")) {
                    alreadyPushed = false;
                    isRetryScenario = false;
                    dto.setPutCode(null);
                    retries++;
                } else {
                    pushed = updateCode != null && !updateCode.equals("RETRY");
                    tryPush = false;
                }
            }
        } catch (OrcidTokenRevokedException e) {
            throw e;
        } catch (Exception e) {
            log.error("Unable to push " + resourceUri + " to ORCID " + converter.getEndpoint() + ".", e);
        }

        if (pushed) {
            result.recordPushed();
        } else {
            result.recordFailed(1);
        }
    }

    private List<String> findResourceUris(String individualUri, ExportSet exportSet) throws OrcidExportException {

        String queryString =
            String.format(OrcidExportQueries.loadQuery("find_export_set_resources.sparql"), individualUri,
                exportSet.name());

        List<String> resourceUris = new ArrayList<>();

        for (Map<String, String> binding : runSparqlQuery(queryString)) {
            String resourceUri = binding.get("resource");

            if (resourceUri != null && !resourceUri.isEmpty()) {
                resourceUris.add(resourceUri);
            }
        }

        return resourceUris;
    }

    private String buildValuesBlock(List<String> resourceUris) {
        StringBuilder values = new StringBuilder("VALUES ?resource {");

        for (String resourceUri : resourceUris) {
            values.append(" <").append(resourceUri).append(">");
        }

        return values.append(" }").toString();
    }

    private List<Map<String, String>> mergeRecordsByResource(List<Map<String, String>> bindings,
                                                             List<String> resourceUris) {
        Map<String, Map<String, String>> recordsByResource = new HashMap<>();

        for (Map<String, String> binding : bindings) {
            String resourceUri = binding.get("resource");
            if (resourceUri == null) {
                continue;
            }

            Map<String, String> record = recordsByResource.computeIfAbsent(resourceUri, uri -> new HashMap<>());

            for (Map.Entry<String, String> column : binding.entrySet()) {
                String key = column.getKey();
                if (key.endsWith(LanguageSupport.LANG_SUFFIX)) {
                    continue;
                }

                String langKey = key + LanguageSupport.LANG_SUFFIX;
                String language = binding.get(langKey);

                if (!record.containsKey(key)) {
                    putValue(record, key, column.getValue(), language);
                } else if ((language != null || record.containsKey(langKey)) &&
                    LanguageSupport.isBetterValue(column.getValue(), language, record.get(key), record.get(langKey),
                        preferredLanguage)) {
                    putValue(record, key, column.getValue(), language);
                }
            }
        }

        List<Map<String, String>> records = new ArrayList<>();

        for (String resourceUri : resourceUris) {
            Map<String, String> record = recordsByResource.get(resourceUri);

            if (record != null) {
                records.add(record);
            }
        }

        return records;
    }

    public List<Map<String, String>> runSparqlQuery(String queryString) throws OrcidExportException {
        try {
            SparqlQueryApiExecutor core =
                SparqlQueryApiExecutor.instance(rdfService, queryString, "application/sparql-results+json");

            String sparqlQueryResponse = getSparqlQueryResponse(core);

            return parseBindings(sparqlQueryResponse);
        } catch (InvalidQueryTypeException | NotAcceptableException | AcceptHeaderParsingException |
                 RDFServiceException | IOException e) {
            throw new OrcidExportException("SPARQL query failed: " + e.getMessage(), e);
        }
    }

    private OrcidConverter<? extends BaseEntityDTO> createConverter(ExportSet exportSet) {
        switch (exportSet) {
            case WORKS:
                return new WorkConverter(preferredLanguage);
            case EDUCATION:
                return new EducationConverter();
            case EMPLOYMENTS:
                return new EmploymentConverter();
            default:
                throw new IllegalArgumentException("Unsupported export set: " + exportSet);
        }
    }

    private boolean isRecordValid(BaseEntityDTO record) {
        if (record instanceof InvolvementDTO) {
            Organization org = ((InvolvementDTO) record).getOrganization();
            if (org == null) {
                return false;
            }

            Address adr = org.getAddress();
            if (adr == null) {
                return false;
            }

            if (!valueExists(adr.getCity()) || !valueExists(adr.getCountry())) {
                return false;
            }

            return org.getDisambiguatedOrganization() != null;
        } else if (record instanceof WorkDTO) {
            return ((WorkDTO) record).getExternalIds() != null &&
                ((WorkDTO) record).getExternalIds().getExternalId() != null &&
                !((WorkDTO) record).getExternalIds().getExternalId().isEmpty();
        }

        return true;
    }

    private boolean valueExists(String value) {
        return value != null && !value.trim().isEmpty();
    }
}
