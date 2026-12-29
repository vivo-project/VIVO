package edu.cornell.mannlib.vivo.orcid.export.converter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import edu.cornell.mannlib.vivo.orcid.export.OrcidExportException;
import edu.cornell.mannlib.vivo.orcid.export.model.common.DateDTO;
import org.junit.Test;

public class DateConverterTest {

    private static final String DATE_TIME = "2020-05-17T10:30:00";

    @Test
    public void yearPrecisionExportsOnlyYear() throws OrcidExportException {
        DateDTO date = DateConverter.toDateDTO(DATE_TIME, DateConverter.YEAR_PRECISION);

        assertEquals("2020", date.getYear().getValue());
        assertNull(date.getMonth());
        assertNull(date.getDay());
    }

    @Test
    public void yearMonthPrecisionExportsYearAndMonth() throws OrcidExportException {
        DateDTO date = DateConverter.toDateDTO(DATE_TIME, DateConverter.YEAR_MONTH_PRECISION);

        assertEquals("2020", date.getYear().getValue());
        assertEquals("05", date.getMonth().getValue());
        assertNull(date.getDay());
    }

    @Test
    public void missingPrecisionExportsFullDate() throws OrcidExportException {
        DateDTO date = DateConverter.toDateDTO(DATE_TIME, null);

        assertEquals("2020", date.getYear().getValue());
        assertEquals("05", date.getMonth().getValue());
        assertEquals("17", date.getDay().getValue());
    }

    @Test(expected = OrcidExportException.class)
    public void unparseableDateThrowsException() throws OrcidExportException {
        DateConverter.toDateDTO("17.05.2020", DateConverter.YEAR_MONTH_DAY_PRECISION);
    }
}
