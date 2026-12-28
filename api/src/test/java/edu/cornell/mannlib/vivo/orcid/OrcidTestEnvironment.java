package edu.cornell.mannlib.vivo.orcid;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;

import javax.servlet.ServletContext;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import edu.cornell.mannlib.vitro.webapp.modelaccess.ModelNames;
import org.apache.jena.ontology.OntModel;
import org.apache.jena.ontology.OntModelSpec;
import org.apache.jena.rdf.model.ModelFactory;
import stubs.edu.cornell.mannlib.vitro.webapp.config.ConfigurationPropertiesStub;
import stubs.edu.cornell.mannlib.vitro.webapp.modelaccess.ContextModelAccessStub;
import stubs.edu.cornell.mannlib.vitro.webapp.modelaccess.ModelAccessFactoryStub;

public final class OrcidTestEnvironment {

    public static final String ENCRYPTION_KEY = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";

    public final OntModel abox = ModelFactory.createOntologyModel(OntModelSpec.OWL_MEM);

    public final OntModel integrationSettings = ModelFactory.createOntologyModel(OntModelSpec.OWL_MEM);

    private OrcidTestEnvironment() {
        ConfigurationPropertiesStub props = new ConfigurationPropertiesStub();
        props.setProperty("orcid.secrets.encryptionKey", ENCRYPTION_KEY);
        props.setBean(null);

        ContextModelAccessStub modelAccess = new ModelAccessFactoryStub().get((ServletContext) null);
        modelAccess.setOntModel(ModelNames.ABOX_ASSERTIONS, abox);
        modelAccess.setOntModel(ModelNames.INTEGRATION_SETTINGS, integrationSettings);
    }

    public static OrcidTestEnvironment install() {
        return new OrcidTestEnvironment();
    }

    public static final class FakeOrcidServer implements AutoCloseable {

        private final HttpServer server;

        private final List<RecordedRequest> requests = Collections.synchronizedList(new ArrayList<>());

        public FakeOrcidServer(Function<RecordedRequest, CannedResponse> responder) throws IOException {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", exchange -> handle(exchange, responder));
            server.start();
        }

        private void handle(HttpExchange exchange, Function<RecordedRequest, CannedResponse> responder)
            throws IOException {
            RecordedRequest request = new RecordedRequest(exchange.getRequestMethod(),
                exchange.getRequestURI().getPath(),
                exchange.getRequestHeaders().getFirst("Authorization"),
                exchange.getRequestHeaders().getFirst("Content-Type"),
                readBody(exchange.getRequestBody()));
            requests.add(request);

            CannedResponse response = responder.apply(request);
            if (response.location != null) {
                exchange.getResponseHeaders().add("Location", response.location);
            }
            byte[] body = response.body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(response.status, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        }

        private static String readBody(InputStream in) throws IOException {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }

        public String baseUrl() {
            return "http://127.0.0.1:" + server.getAddress().getPort();
        }

        public List<RecordedRequest> requests() {
            return requests;
        }

        @Override
        public void close() {
            server.stop(0);
        }
    }

    public static final class RecordedRequest {

        public final String method;

        public final String path;

        public final String authorization;

        public final String contentType;

        public final String body;

        RecordedRequest(String method, String path, String authorization, String contentType, String body) {
            this.method = method;
            this.path = path;
            this.authorization = authorization;
            this.contentType = contentType;
            this.body = body;
        }
    }

    public static final class CannedResponse {

        final int status;

        final String body;

        final String location;

        private CannedResponse(int status, String body, String location) {
            this.status = status;
            this.body = body;
            this.location = location;
        }

        public static CannedResponse of(int status, String body) {
            return new CannedResponse(status, body, null);
        }

        public static CannedResponse created(String location) {
            return new CannedResponse(201, "", location);
        }
    }
}
