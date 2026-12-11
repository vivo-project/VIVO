package edu.cornell.mannlib.vivo.orcid.export.converter;

import java.util.Map;

import edu.cornell.mannlib.vivo.orcid.export.OrcidExportDataLoader;
import edu.cornell.mannlib.vivo.orcid.export.OrcidExportException;
import edu.cornell.mannlib.vivo.orcid.export.model.involvement.EmploymentDTO;

public class EmploymentConverter extends InvolvementConverter<EmploymentDTO> {

    @Override
    public String getEndpoint() {
        return "employment";
    }

    @Override
    protected String getDetailQueryFile() {
        return "find_all_employments.sparql";
    }

    @Override
    public EmploymentDTO toOrcidModel(Map<String, String> record, OrcidExportDataLoader dataLoader)
        throws OrcidExportException {
        EmploymentDTO dto = new EmploymentDTO();

        setCommonFields(record, dto, dataLoader);

        if (record.containsKey("position")) {
            dto.setRoleTitle(record.get("position"));
        }

        return dto;
    }
}
