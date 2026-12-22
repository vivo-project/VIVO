package edu.cornell.mannlib.vivo.orcid.export.converter;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import edu.cornell.mannlib.vivo.orcid.export.OrcidExportException;
import edu.cornell.mannlib.vivo.orcid.export.model.common.ContentValue;
import edu.cornell.mannlib.vivo.orcid.export.model.common.DateDTO;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

public final class DateConverter {

    private static final Log log = LogFactory.getLog(DateConverter.class);

    private static final String VIVO = "http://vivoweb.org/ontology/core#";

    static final String YEAR_PRECISION = VIVO + "yearPrecision";

    static final String YEAR_MONTH_PRECISION = VIVO + "yearMonthPrecision";

    static final String YEAR_MONTH_DAY_PRECISION = VIVO + "yearMonthDayPrecision";

    static final String YEAR_MONTH_DAY_TIME_PRECISION = VIVO + "yearMonthDayTimePrecision";

    private static final Pattern DATE_PATTERN = Pattern.compile("^(\\d{4})-(\\d{2})-(\\d{2})");


    private DateConverter() {
    }

    public static DateDTO toDateDTO(String dateTime, String precision) throws OrcidExportException {
        Matcher matcher = DATE_PATTERN.matcher(dateTime == null ? "" : dateTime.trim());
        if (!matcher.find()) {
            throw new OrcidExportException("Unparseable date value: '" + dateTime + "'");
        }

        DateDTO date = new DateDTO();
        date.setYear(new ContentValue(matcher.group(1)));

        if (YEAR_PRECISION.equals(precision)) {
            return date;
        }

        date.setMonth(new ContentValue(matcher.group(2)));

        if (YEAR_MONTH_PRECISION.equals(precision)) {
            return date;
        }

        if (precision != null && !precision.isEmpty() && !YEAR_MONTH_DAY_PRECISION.equals(precision) &&
            !YEAR_MONTH_DAY_TIME_PRECISION.equals(precision)) {
            log.warn("Unknown date time precision '" + precision + "' for value '" + dateTime +
                "', exporting full date.");
        }

        date.setDay(new ContentValue(matcher.group(3)));

        return date;
    }
}
