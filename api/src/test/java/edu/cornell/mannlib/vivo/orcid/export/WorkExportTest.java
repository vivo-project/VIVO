package edu.cornell.mannlib.vivo.orcid.export;

import static edu.cornell.mannlib.vivo.orcid.export.OrcidExportTestSupport.EX;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import edu.cornell.mannlib.vivo.orcid.export.converter.WorkConverter;
import edu.cornell.mannlib.vivo.orcid.export.model.common.ExternalId;
import edu.cornell.mannlib.vivo.orcid.export.model.work.Contributor;
import edu.cornell.mannlib.vivo.orcid.export.model.work.WorkDTO;
import org.junit.Before;
import org.junit.Test;

public class WorkExportTest {

    private static final String WORK = EX + "work1";

    private WorkDTO work;

    @Before
    public void setUp() throws Exception {
        OrcidExportDataLoader loader = OrcidExportTestSupport.loaderFor("work.ttl");
        work = OrcidExportTestSupport.convertSingle(loader, new WorkConverter("en"), WORK);
    }

    @Test
    public void contributorsAreBuiltCorrectly() {
        List<Contributor> contributors = work.getContributors().getContributor();

        assertEquals(3, contributors.size());

        Contributor first = contributors.get(0);
        assertEquals("Ana Anic", first.getCreditName().getValue());
        assertEquals("first", first.getContributorAttributes().getContributorSequence());
        assertEquals("author", first.getContributorAttributes().getContributorRole());
        assertNull(first.getContributorEmail());
        assertNull(first.getContributorOrcid());

        Contributor second = contributors.get(1);
        assertEquals("Peter Petrovic", second.getCreditName().getValue());
        assertEquals("additional", second.getContributorAttributes().getContributorSequence());
        assertEquals("author", second.getContributorAttributes().getContributorRole());
        assertEquals("a@example.org", second.getContributorEmail());
        assertEquals("https://orcid.org/0000-0001-2345-6789", second.getContributorOrcid().getUri());
        assertEquals("0000-0001-2345-6789", second.getContributorOrcid().getPath());

        Contributor third = contributors.get(2);
        assertEquals("Edward Editor", third.getCreditName().getValue());
        assertEquals("additional", third.getContributorAttributes().getContributorSequence());
        assertEquals("editor", third.getContributorAttributes().getContributorRole());
    }

    @Test
    public void workFieldsAreMapped() {
        assertEquals("Work title", work.getTitle().getTitle().getValue());
        assertEquals("en", work.getLanguageCode());
        assertEquals("journal-article", work.getType());

        assertEquals("2020", work.getPublicationDate().getYear().getValue());
        assertEquals("05", work.getPublicationDate().getMonth().getValue());
        assertNull(work.getPublicationDate().getDay());

        Map<String, String> externalIds = work.getExternalIds().getExternalId().stream()
            .collect(Collectors.toMap(ExternalId::getExternalIdType, ExternalId::getExternalIdValue));

        assertEquals(2, externalIds.size());
        assertEquals(WORK, externalIds.get("source-work-id"));
        assertEquals("10.1234/abc", externalIds.get("doi"));
    }
}
