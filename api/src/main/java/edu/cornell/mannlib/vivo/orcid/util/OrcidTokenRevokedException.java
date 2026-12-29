package edu.cornell.mannlib.vivo.orcid.util;

import java.io.IOException;

public class OrcidTokenRevokedException extends IOException {

    public OrcidTokenRevokedException(String message) {
        super(message);
    }
}
