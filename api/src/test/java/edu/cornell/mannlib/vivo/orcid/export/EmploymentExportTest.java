package edu.cornell.mannlib.vivo.orcid.export;

import static edu.cornell.mannlib.vivo.orcid.export.OrcidExportTestSupport.EX;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import edu.cornell.mannlib.vivo.orcid.export.converter.EmploymentConverter;
import edu.cornell.mannlib.vivo.orcid.export.model.common.Organization;
import edu.cornell.mannlib.vivo.orcid.export.model.involvement.EmploymentDTO;
import org.junit.Test;

public class EmploymentExportTest {

    @Test
    public void employmentIsMapped() throws Exception {
        OrcidExportDataLoader loader = OrcidExportTestSupport.loaderFor("employment.ttl");

        EmploymentDTO employment =
            OrcidExportTestSupport.convertSingle(loader, new EmploymentConverter(), EX + "position1");

        assertEquals("Professor", employment.getRoleTitle());

        Organization organization = employment.getOrganization();
        assertEquals("Department of Physics", organization.getName());
        assertEquals("Berlin", organization.getAddress().getCity());
        assertEquals("DE", organization.getAddress().getCountry());
        assertEquals("https://ror.org/00example",
            organization.getDisambiguatedOrganization().getDisambiguatedOrganizationIdentifier());
        assertEquals("ROR", organization.getDisambiguatedOrganization().getDisambiguationSource());

        assertEquals("2015", employment.getStartDate().getYear().getValue());
        assertNull(employment.getStartDate().getMonth());
        assertNull(employment.getEndDate());
    }
}
