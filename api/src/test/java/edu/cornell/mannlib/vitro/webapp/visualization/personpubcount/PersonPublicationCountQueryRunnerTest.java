/* $This file is distributed under the terms of the license in LICENSE$ */

package edu.cornell.mannlib.vitro.webapp.visualization.personpubcount;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.HashSet;
import java.util.Set;

import edu.cornell.mannlib.vitro.webapp.rdfservice.RDFService;
import edu.cornell.mannlib.vitro.webapp.visualization.exceptions.MalformedQueryParametersException;
import edu.cornell.mannlib.vitro.webapp.visualization.valueobjects.Activity;
import org.apache.commons.logging.LogFactory;
import org.apache.jena.datatypes.xsd.XSDDatatype;
import org.apache.jena.query.QueryExecution;
import org.apache.jena.query.QueryExecutionFactory;
import org.apache.jena.query.QueryFactory;
import org.apache.jena.rdf.model.Literal;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.vocabulary.RDF;
import org.apache.jena.vocabulary.RDFS;
import org.junit.Test;

/**
 * The profile list hides an authorship when core:hideFromDisplay is a non-empty literal.
 * Manage publications writes the plain literal "true". These tests run the sparkline query.
 */
public class PersonPublicationCountQueryRunnerTest {

    private static final String PERSON = "http://example.org/alice";
    private static final String CORE = "http://vivoweb.org/ontology/core#";
    private static final String FOAF = "http://xmlns.com/foaf/0.1/";
    private static final String BIBO = "http://purl.org/ontology/bibo/";
    private static final String VITRO = "http://vitro.mannlib.cornell.edu/ns/vitro/0.7#";

    @Test
    public void countsOnlyPublicationsTheProfileWouldShow() throws MalformedQueryParametersException {
        Model source = ModelFactory.createDefaultModel();
        addPerson(source, PERSON, "Alice");
        addPublication(source, "visible", null, true, true);
        addPublication(source, "hidden-plain-true", source.createLiteral("true"), true, true);
        addPublication(source, "hidden-typed-true",
                source.createTypedLiteral("true", XSDDatatype.XSDstring), true, true);
        addPublication(source, "hidden-boolean-true", source.createTypedLiteral(true), true, true);
        addPublication(source, "hidden-boolean-false", source.createTypedLiteral(false), true, true);
        addPublication(source, "hidden-other-literal", source.createLiteral("yes"), true, true);
        addPublication(source, "empty-flag", source.createLiteral(""), true, true);
        addPublication(source, "flag-on-document", null, true, true);
        source.getResource("http://example.org/flag-on-document").addProperty(
                source.createProperty(CORE + "hideFromDisplay"),
                source.createLiteral("true"));
        addPublication(source, "type-only-visible", null, true, false);
        addPublication(source, "type-only-hidden", source.createLiteral("true"), true, false);
        addPublication(source, "date-only-visible", null, false, true);
        addPublication(source, "date-only-hidden", source.createLiteral("true"), false, true);
        addPublication(source, "shared", null, true, true);
        addAuthorship(source, "shared-hidden-authorship", "http://example.org/shared",
                source.createLiteral("true"));

        PersonPublicationCountQueryRunner queryRunner = runner(source);
        Set<Activity> activities = queryRunner.getQueryResult();

        assertEquals(uris(
                "http://example.org/visible",
                "http://example.org/empty-flag",
                "http://example.org/flag-on-document",
                "http://example.org/type-only-visible",
                "http://example.org/date-only-visible",
                "http://example.org/shared"), activityUris(activities));
        assertEquals(6, activities.size());
        assertEquals("Alice", queryRunner.getAuthorName());
    }

    @Test
    public void hidingEveryPublicationReturnsAnEmptyCountWithoutFailing()
            throws MalformedQueryParametersException {
        Model source = ModelFactory.createDefaultModel();
        addPerson(source, PERSON, "Alice");
        addPublication(source, "hidden", source.createLiteral("true"), true, true);

        PersonPublicationCountQueryRunner queryRunner = runner(source);

        assertTrue(queryRunner.getQueryResult().isEmpty());
        assertNull(queryRunner.getAuthorName());
    }

    @Test
    public void dateOnlyPublicationWithoutAPersonLabelDoesNotFail()
            throws MalformedQueryParametersException {
        Model source = ModelFactory.createDefaultModel();
        addPerson(source, PERSON, null);
        addPublication(source, "date-only", null, false, true);

        PersonPublicationCountQueryRunner queryRunner = runner(source);

        assertEquals(uris("http://example.org/date-only"), activityUris(queryRunner.getQueryResult()));
        assertNull(queryRunner.getAuthorName());
    }

    private static PersonPublicationCountQueryRunner runner(final Model source) {
        RDFService rdfService = (RDFService) Proxy.newProxyInstance(
                RDFService.class.getClassLoader(),
                new Class<?>[] { RDFService.class },
                new InvocationHandler() {
                    @Override
                    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
                        if ("sparqlConstructQuery".equals(method.getName())
                                && args != null
                                && args.length == 2
                                && args[1] instanceof Model) {
                            QueryExecution execution = QueryExecutionFactory.create(
                                    QueryFactory.create((String) args[0]), source);
                            try {
                                execution.execConstruct((Model) args[1]);
                            } finally {
                                execution.close();
                            }
                            return null;
                        }
                        if (method.getReturnType() == boolean.class) {
                            return false;
                        }
                        if (method.getReturnType() == long.class) {
                            return 0L;
                        }
                        return null;
                    }
                });
        return new PersonPublicationCountQueryRunner(
                PERSON, rdfService, LogFactory.getLog(PersonPublicationCountQueryRunnerTest.class));
    }

    private static Set<String> activityUris(Set<Activity> activities) {
        Set<String> uris = new HashSet<String>();
        for (Activity activity : activities) {
            uris.add(activity.getActivityURI());
        }
        return uris;
    }

    private static Set<String> uris(String... values) {
        Set<String> uris = new HashSet<String>();
        for (String value : values) {
            uris.add(value);
        }
        return uris;
    }

    private static void addPerson(Model model, String personUri, String label) {
        Resource person = model.createResource(personUri);
        person.addProperty(RDF.type, model.createResource(FOAF + "Person"));
        if (label != null) {
            person.addProperty(RDFS.label, label);
        }
    }

    private static void addPublication(Model model, String localName, Literal hide,
            boolean withType, boolean withDate) {
        String documentUri = "http://example.org/" + localName;
        addAuthorship(model, localName + "-authorship", documentUri, hide);
        Resource document = model.createResource(documentUri);
        document.addProperty(RDF.type, model.createResource(BIBO + "Document"));
        if (withType) {
            document.addProperty(RDFS.label, "Title");
            document.addProperty(
                    model.createProperty(VITRO + "mostSpecificType"),
                    model.createResource(BIBO + "AcademicArticle"));
        }
        if (withDate) {
            Resource dateValue = model.createResource(documentUri + "-date");
            document.addProperty(model.createProperty(CORE + "dateTimeValue"), dateValue);
            dateValue.addProperty(
                    model.createProperty(CORE + "dateTime"),
                    model.createTypedLiteral("2019-06-01T00:00:00", XSDDatatype.XSDdateTime));
        }
    }

    private static void addAuthorship(Model model, String authorshipLocalName, String documentUri,
            Literal hide) {
        Resource authorship = model.createResource("http://example.org/" + authorshipLocalName);
        model.createResource(PERSON).addProperty(model.createProperty(CORE + "relatedBy"), authorship);
        authorship.addProperty(RDF.type, model.createResource(CORE + "Authorship"));
        authorship.addProperty(model.createProperty(CORE + "relates"), model.createResource(documentUri));
        if (hide != null) {
            authorship.addProperty(model.createProperty(CORE + "hideFromDisplay"), hide);
        }
    }
}
