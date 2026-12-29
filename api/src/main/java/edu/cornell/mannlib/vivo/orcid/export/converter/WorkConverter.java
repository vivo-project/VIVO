package edu.cornell.mannlib.vivo.orcid.export.converter;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.cornell.mannlib.vivo.orcid.export.OrcidExportDataLoader;
import edu.cornell.mannlib.vivo.orcid.export.OrcidExportException;
import edu.cornell.mannlib.vivo.orcid.export.OrcidExportQueries;
import edu.cornell.mannlib.vivo.orcid.export.model.common.ContentValue;
import edu.cornell.mannlib.vivo.orcid.export.model.common.ExternalId;
import edu.cornell.mannlib.vivo.orcid.export.model.common.ExternalIds;
import edu.cornell.mannlib.vivo.orcid.export.model.work.Contributor;
import edu.cornell.mannlib.vivo.orcid.export.model.work.ContributorAttributes;
import edu.cornell.mannlib.vivo.orcid.export.model.work.ContributorOrcid;
import edu.cornell.mannlib.vivo.orcid.export.model.work.Contributors;
import edu.cornell.mannlib.vivo.orcid.export.model.work.Title;
import edu.cornell.mannlib.vivo.orcid.export.model.work.WorkDTO;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

public class WorkConverter implements OrcidConverter<WorkDTO> {

    private static final Log log = LogFactory.getLog(WorkConverter.class);

    private static final String AUTHORSHIP = "http://vivoweb.org/ontology/core#Authorship";

    private static final String EDITORSHIP = "http://vivoweb.org/ontology/core#Editorship";

    private static final String TYPE_SEPARATOR = "; ";

    private static final Map<String, String> WORK_TYPE_MAPPING = loadWorkTypeMappings();

    private static final String TYPE_VALUES_BLOCK = buildTypeValuesBlock();

    private final String preferredLanguage;

    private Map<String, List<Contributor>> contributorsByResource = Collections.emptyMap();


    public WorkConverter(String preferredLanguage) {
        this.preferredLanguage = preferredLanguage;
    }

    private static void addIfPresent(Set<String> values, String value) {
        if (value != null && !value.trim().isEmpty()) {
            values.add(value);
        }
    }

    private static String getWorkType(Map<String, String> record) {
        Set<String> types = Arrays.stream(record.getOrDefault("matchingTypes", "").split(TYPE_SEPARATOR))
            .filter(s -> !s.trim().isEmpty())
            .collect(Collectors.toSet());

        for (Map.Entry<String, String> entry : WORK_TYPE_MAPPING.entrySet()) {
            if (types.contains(entry.getKey())) {
                return entry.getValue();
            }
        }

        return "other";
    }

    private static String buildTypeValuesBlock() {
        StringBuilder values = new StringBuilder("VALUES ?type {");

        for (String typeUri : WORK_TYPE_MAPPING.keySet()) {
            values.append(" <").append(typeUri).append(">");
        }

        return values.append(" }").toString();
    }

    private static Map<String, String> loadWorkTypeMappings() {
        try (InputStream is = WorkConverter.class
            .getClassLoader()
            .getResourceAsStream("json/work-type-mapping.json")
        ) {
            if (is == null) {
                throw new RuntimeException("Mapping file not found");
            }

            ObjectMapper mapper = new ObjectMapper();

            return mapper.readValue(
                is,
                new TypeReference<LinkedHashMap<String, String>>() {
                }
            );
        } catch (Exception e) {
            throw new RuntimeException("Failed to load work type mappings", e);
        }
    }

    @Override
    public String getEndpoint() {
        return "work";
    }

    @Override
    public String buildDetailQuery(String valuesBlock) {
        return String.format(OrcidExportQueries.loadQuery("find_all_works.sparql"), valuesBlock,
            TYPE_VALUES_BLOCK);
    }

    @Override
    public void loadBatchData(String valuesBlock, OrcidExportDataLoader dataLoader) throws OrcidExportException {
        String queryString =
            String.format(OrcidExportQueries.loadQuery("find_work_contributors.sparql"), valuesBlock);

        contributorsByResource = buildContributors(dataLoader.runSparqlQuery(queryString));
    }

    @Override
    public WorkDTO toOrcidModel(Map<String, String> record, OrcidExportDataLoader dataLoader)
        throws OrcidExportException {
        WorkDTO dto = new WorkDTO();

        if (record.containsKey("resourceLabel")) {
            dto.setTitle(new Title(new ContentValue(record.get("resourceLabel")), null));
            dto.setLanguageCode(
                LanguageSupport.toOrcidLanguageCode(record.get("resourceLabel" + LanguageSupport.LANG_SUFFIX)));
        }

        if (record.containsKey("journalLabel")) {
            dto.setJournalTitle(new ContentValue(record.get("journalLabel")));
        }

        if (record.containsKey("bookTitle")) {
            dto.setJournalTitle(new ContentValue(record.get("bookTitle")));
        }

        if (record.containsKey("abstract")) {
            dto.setShortDescription(record.get("abstract"));
        }

        if (record.containsKey("publicationDate")) {
            dto.setPublicationDate(
                DateConverter.toDateDTO(record.get("publicationDate"), record.get("publicationDatePrecision")));
        }

        if (record.containsKey("urlValue")) {
            dto.setUrl(new ContentValue(record.get("urlValue")));
        }

        List<Contributor> contributors = contributorsByResource.get(record.get("resource"));
        if (contributors != null && !contributors.isEmpty()) {
            dto.setContributors(new Contributors(contributors));
        }

        if (record.containsKey("performance")) {
            dto.setType("artistic-performance");
        } else if (record.containsKey("magazine")) {
            dto.setType("magazine-article");
        } else if (record.containsKey("newspaper")) {
            dto.setType("newspaper-article");
        } else {
            dto.setType(getWorkType(record));
        }

        ExternalIds externalIds = new ExternalIds();
        externalIds.setExternalId(new ArrayList<>());

        externalIds.getExternalId().add(
            new ExternalId(
                "source-work-id",
                record.get("resource"),
                new ContentValue(record.get("resource")),
                "self")
        );

        if (record.containsKey("doi")) {
            externalIds.getExternalId().add(
                new ExternalId(
                    "doi",
                    record.get("doi"),
                    new ContentValue("https://doi.org/" + record.get("doi")),
                    "self")
            );
        }

        if (record.containsKey("pmid")) {
            externalIds.getExternalId().add(
                new ExternalId(
                    "pmid",
                    record.get("pmid"),
                    new ContentValue("https://pubmed.ncbi.nlm.nih.gov/" + record.get("pmid")),
                    "self")
            );
        }

        if (record.containsKey("issn") || record.containsKey("eissn")) {
            String issn = record.getOrDefault("eissn", null);
            if (issn == null) {
                issn = record.get("issn");
            }

            externalIds.getExternalId().add(
                new ExternalId(
                    "issn",
                    issn,
                    new ContentValue("https://portal.issn.org/resource/ISSN/" + issn),
                    "self")
            );
        }

        if (record.containsKey("isbn10") || record.containsKey("isbn13")) {
            String isbn = record.getOrDefault("isbn10", null);
            if (isbn == null) {
                isbn = record.get("isbn13");
            }

            externalIds.getExternalId().add(
                new ExternalId(
                    "isbn",
                    isbn,
                    new ContentValue("https://www.worldcat.org/isbn/" + isbn),
                    "self")
            );
        }

        dto.setExternalIds(externalIds);

        return dto;
    }

    private Map<String, List<Contributor>> buildContributors(List<Map<String, String>> rows) {
        Map<String, ContributorData> byRelationship = new LinkedHashMap<>();

        for (Map<String, String> row : rows) {
            String relationship = row.get("relationship");
            if (relationship == null || !row.containsKey("resource")) {
                continue;
            }

            ContributorData data = byRelationship.computeIfAbsent(relationship,
                key -> new ContributorData(row.get("resource"), relationship, row.get("author")));

            addIfPresent(data.roles, row.get("role"));
            addIfPresent(data.emails, row.get("authorEmail"));
            addIfPresent(data.orcidIds, row.get("orcidId"));
            addIfPresent(data.ranks, row.get("rank"));

            String name = row.get("authorName");
            String nameLanguage = row.get("authorName" + LanguageSupport.LANG_SUFFIX);
            if (name != null && !name.trim().isEmpty() &&
                (data.name == null ||
                    LanguageSupport.isBetterValue(name, nameLanguage, data.name, data.nameLanguage,
                        preferredLanguage))) {
                data.name = name;
                data.nameLanguage = nameLanguage;
            }
        }

        Map<String, List<ContributorData>> dataByResource = new HashMap<>();
        for (ContributorData data : byRelationship.values()) {
            if (data.name == null) {
                log.warn("Skipping contributor " + data.author + " of work " + data.resource +
                    " (relationship " + data.relationship + "): person has no label.");
                continue;
            }

            data.rank = resolveRank(data);
            dataByResource.computeIfAbsent(data.resource, key -> new ArrayList<>()).add(data);
        }

        Map<String, List<Contributor>> result = new HashMap<>();
        dataByResource.forEach((resource, contributorData) -> {
            contributorData.sort(Comparator
                .comparing((ContributorData data) -> data.rank, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(data -> data.name)
                .thenComparing(data -> data.relationship));

            result.put(resource, contributorData.stream().map(this::toContributor).collect(Collectors.toList()));
        });

        return result;
    }

    private Contributor toContributor(ContributorData data) {
        Contributor contributor = new Contributor();
        contributor.setCreditName(new ContentValue(data.name));

        if (!data.emails.isEmpty()) {
            contributor.setContributorEmail(data.emails.first());
        }

        if (data.orcidIds.size() == 1) {
            String orcidUri = data.orcidIds.first();
            contributor.setContributorOrcid(new ContributorOrcid(
                orcidUri.replaceFirst("^http://", "https://"),
                orcidUri
                    .replace("http://orcid.org/", "")
                    .replace("https://orcid.org/", ""),
                "orcid.org"
            ));
        } else if (data.orcidIds.size() > 1) {
            log.warn("Contributor " + data.author + " of work " + data.resource + " has multiple ORCID iDs " +
                data.orcidIds + ", exporting contributor without ORCID iD.");
        }

        contributor.setContributorAttributes(new ContributorAttributes(
            Integer.valueOf(1).equals(data.rank) ? "first" : "additional",
            resolveRole(data)
        ));

        return contributor;
    }

    private Integer resolveRank(ContributorData data) {
        TreeSet<Integer> ranks = new TreeSet<>();

        for (String rank : data.ranks) {
            try {
                ranks.add(Integer.parseInt(rank.trim()));
            } catch (NumberFormatException e) {
                log.warn("Ignoring non-numeric rank '" + rank + "' of relationship " + data.relationship +
                    " (work " + data.resource + ").");
            }
        }

        if (ranks.size() > 1) {
            log.warn("Relationship " + data.relationship + " (work " + data.resource + ") has multiple ranks " +
                ranks + ", using " + ranks.first() + ".");
        }

        return ranks.isEmpty() ? null : ranks.first();
    }

    private String resolveRole(ContributorData data) {
        if (data.roles.size() > 1) {
            log.warn("Relationship " + data.relationship + " (work " + data.resource + ") has multiple roles " +
                data.roles + ", using author.");
        }

        if (data.roles.contains(AUTHORSHIP)) {
            return "author";
        }

        if (data.roles.contains(EDITORSHIP)) {
            return "editor";
        }

        return null;
    }

    private static class ContributorData {

        private final String resource;

        private final String relationship;

        private final String author;

        private final TreeSet<String> roles = new TreeSet<>();

        private final TreeSet<String> emails = new TreeSet<>();

        private final TreeSet<String> orcidIds = new TreeSet<>();

        private final TreeSet<String> ranks = new TreeSet<>();

        private String name;

        private String nameLanguage;

        private Integer rank;


        private ContributorData(String resource, String relationship, String author) {
            this.resource = resource;
            this.relationship = relationship;
            this.author = author;
        }
    }
}
