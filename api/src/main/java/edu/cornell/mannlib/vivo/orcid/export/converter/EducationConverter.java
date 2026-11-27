package edu.cornell.mannlib.vivo.orcid.export.converter;

import java.util.Map;

import edu.cornell.mannlib.vivo.orcid.export.OrcidExportDataLoader;
import edu.cornell.mannlib.vivo.orcid.export.OrcidExportException;
import edu.cornell.mannlib.vivo.orcid.export.model.involvement.EducationDTO;

public class EducationConverter extends InvolvementConverter<EducationDTO> {

    @Override
    public String getEndpoint() {
        return "education";
    }

    @Override
    protected String getDetailQueryFile() {
        return "find_all_education.sparql";
    }

    @Override
    public EducationDTO toOrcidModel(Map<String, String> record, OrcidExportDataLoader dataLoader)
        throws OrcidExportException {
        EducationDTO dto = new EducationDTO();

        setCommonFields(record, dto, dataLoader);

        if (record.containsKey("position")) {
            String[] positionSections = record.get("position").split(":", 2);
            dto.setRoleTitle(positionSections[positionSections.length - 1].trim());
        }

        return dto;
    }
}
