package edu.cornell.mannlib.vivo.orcid.export;

public class OrcidExportException extends Exception {

    public OrcidExportException(String message) {
        super(message);
    }

    public OrcidExportException(String message, Throwable cause) {
        super(message, cause);
    }
}
