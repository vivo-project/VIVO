/* $This file is distributed under the terms of the license in LICENSE$ */

package edu.cornell.mannlib.vitro.webapp.visualization.coauthorship;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.HashSet;
import java.util.Set;

import javax.servlet.http.HttpServletRequest;

import edu.cornell.mannlib.vitro.webapp.controller.VitroRequest;
import edu.cornell.mannlib.vitro.webapp.dao.IndividualDao;
import edu.cornell.mannlib.vitro.webapp.dao.WebappDaoFactory;
import edu.cornell.mannlib.vitro.webapp.rdfservice.RDFService;
import edu.cornell.mannlib.vitro.webapp.rdfservice.impl.jena.model.RDFServiceModel;
import edu.cornell.mannlib.vitro.webapp.visualization.collaborationutils.CoAuthorshipData;
import edu.cornell.mannlib.vitro.webapp.visualization.exceptions.MalformedQueryParametersException;
import edu.cornell.mannlib.vitro.webapp.visualization.valueobjects.Activity;
import edu.cornell.mannlib.vitro.webapp.visualization.valueobjects.Collaboration;
import edu.cornell.mannlib.vitro.webapp.visualization.valueobjects.Collaborator;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.ResourceFactory;
import org.apache.jena.vocabulary.RDF;
import org.apache.jena.vocabulary.RDFS;
import org.junit.Assert;
import org.junit.Test;

/**
 * Co-author network membership follows the profile publication list:
 * a publication is hidden when the ego's authorship has a non-empty
 * core:hideFromDisplay value.
 */
public class CoAuthorshipQueryRunnerTest {

    private static final String FOAF_PERSON = "http://xmlns.com/foaf/0.1/Person";
    private static final String AUTHORSHIP_TYPE = "http://vivoweb.org/ontology/core#Authorship";
    private static final String RELATED_BY = "http://vivoweb.org/ontology/core#relatedBy";
    private static final String RELATES = "http://vivoweb.org/ontology/core#relates";
    private static final String DOCUMENT_TYPE = "http://purl.obolibrary.org/obo/IAO_0000030";
    private static final String HIDE_FROM_DISPLAY = "http://vivoweb.org/ontology/core#hideFromDisplay";
    private static final String DATE_TIME_VALUE = "http://vivoweb.org/ontology/core#dateTimeValue";
    private static final String DATE_TIME = "http://vivoweb.org/ontology/core#dateTime";
    private static final String VCARD_INDIVIDUAL = "http://www.w3.org/2006/vcard/ns#Individual";
    private static final String VCARD_HAS_NAME = "http://www.w3.org/2006/vcard/ns#hasName";
    private static final String VCARD_FAMILY = "http://www.w3.org/2006/vcard/ns#familyName";
    private static final String VCARD_GIVEN = "http://www.w3.org/2006/vcard/ns#givenName";

    private static final Log LOG = LogFactory.getLog(CoAuthorshipQueryRunnerTest.class);

    @Test
    public void visiblePublicationsIncludeTheirCoAuthors() throws Exception {
        String ns = "http://example.org/visible/";
        String ego = ns + "ego";
        String alice = ns + "alice";
        String paper = ns + "paper";

        Model model = ModelFactory.createDefaultModel();
        addPerson(model, ego, "Ego");
        addPerson(model, alice, "Alice");
        addDocument(model, paper, "2018-01-01T00:00:00");
        linkAuthorship(model, ego, ns + "ego-auth", paper, null);
        linkAuthorship(model, alice, ns + "alice-auth", paper, null);
        addVCardCoAuthor(model, paper, ns + "vcard-auth", "Smith", "Ada");

        CoAuthorshipData data = run(ego, model);

        Assert.assertTrue(collaboratorUris(data).contains(alice));
        Assert.assertTrue(collaboratorUris(data).contains("info://vcard/Smith/Ada"));
        Assert.assertTrue(documentUris(data).contains(paper));

        Collaboration withAlice = collaborationBetween(data, ego, alice);
        Assert.assertNotNull(withAlice);
        Assert.assertEquals(1, withAlice.getNumOfCollaborations());
        Assert.assertEquals(paper, onlyActivity(withAlice).getActivityURI());
        Assert.assertEquals("2018-01-01T00:00:00", onlyActivity(withAlice).getActivityDate());
    }

    @Test
    public void hiddenPublicationsAreExcluded() throws Exception {
        String ns = "http://example.org/hidden/";
        String ego = ns + "ego";
        String alice = ns + "alice";
        String bob = ns + "bob";
        String plainHidden = ns + "plain-hidden";
        String booleanHidden = ns + "boolean-hidden";

        Model model = ModelFactory.createDefaultModel();
        addPerson(model, ego, "Ego");
        addPerson(model, alice, "Alice");
        addPerson(model, bob, "Bob");
        addDocument(model, plainHidden, "2019-01-01T00:00:00");
        addDocument(model, booleanHidden, "2020-01-01T00:00:00");
        linkAuthorship(model, ego, ns + "ego-plain", plainHidden, ResourceFactory.createPlainLiteral("true"));
        linkAuthorship(model, alice, ns + "alice-auth", plainHidden, null);
        addVCardCoAuthor(model, plainHidden, ns + "vcard-auth", "Smith", "Ada");
        linkAuthorship(model, ego, ns + "ego-boolean", booleanHidden,
                ResourceFactory.createTypedLiteral(Boolean.TRUE));
        linkAuthorship(model, bob, ns + "bob-auth", booleanHidden, null);

        CoAuthorshipData data = run(ego, model);

        Assert.assertFalse(collaboratorUris(data).contains(alice));
        Assert.assertFalse(collaboratorUris(data).contains(bob));
        Assert.assertFalse(collaboratorUris(data).contains("info://vcard/Smith/Ada"));
        Assert.assertFalse(documentUris(data).contains(plainHidden));
        Assert.assertFalse(documentUris(data).contains(booleanHidden));
        Assert.assertTrue(data.getCollaborations().isEmpty());
    }

    @Test
    public void mixedVisibilityKeepsOnlyVisibleCollaborators() throws Exception {
        String ns = "http://example.org/mixed/";
        String ego = ns + "ego";
        String alice = ns + "alice";
        String bob = ns + "bob";
        String carol = ns + "carol";
        String dana = ns + "dana";
        String erin = ns + "erin";
        String visiblePaper = ns + "visible";
        String hiddenPaper = ns + "hidden";
        String emptyFlagPaper = ns + "empty-flag";
        String coauthorHidPaper = ns + "coauthor-hid";
        String falseFlagPaper = ns + "false-flag";

        Model model = ModelFactory.createDefaultModel();
        addPerson(model, ego, "Ego");
        addPerson(model, alice, "Alice");
        addPerson(model, bob, "Bob");
        addPerson(model, carol, "Carol");
        addPerson(model, dana, "Dana");
        addPerson(model, erin, "Erin");

        addDocument(model, visiblePaper, null);
        linkAuthorship(model, ego, ns + "ego-visible", visiblePaper, null);
        linkAuthorship(model, alice, ns + "alice-auth", visiblePaper, null);

        addDocument(model, hiddenPaper, null);
        linkAuthorship(model, ego, ns + "ego-hidden", hiddenPaper, ResourceFactory.createPlainLiteral("true"));
        linkAuthorship(model, bob, ns + "bob-auth", hiddenPaper, null);

        addDocument(model, emptyFlagPaper, null);
        linkAuthorship(model, ego, ns + "ego-empty", emptyFlagPaper, ResourceFactory.createPlainLiteral(""));
        linkAuthorship(model, dana, ns + "dana-auth", emptyFlagPaper, null);

        addDocument(model, coauthorHidPaper, null);
        linkAuthorship(model, ego, ns + "ego-coauthor-hid", coauthorHidPaper, null);
        linkAuthorship(model, carol, ns + "carol-auth", coauthorHidPaper, ResourceFactory.createPlainLiteral("true"));

        addDocument(model, falseFlagPaper, null);
        linkAuthorship(model, ego, ns + "ego-false", falseFlagPaper, ResourceFactory.createPlainLiteral("false"));
        linkAuthorship(model, erin, ns + "erin-auth", falseFlagPaper, null);

        CoAuthorshipData data = run(ego, model);
        Set<String> collaborators = collaboratorUris(data);
        Set<String> documents = documentUris(data);

        Assert.assertTrue(collaborators.contains(alice));
        Assert.assertTrue(collaborators.contains(dana));
        Assert.assertTrue(collaborators.contains(carol));
        Assert.assertFalse(collaborators.contains(bob));
        Assert.assertFalse(collaborators.contains(erin));

        Assert.assertTrue(documents.contains(visiblePaper));
        Assert.assertTrue(documents.contains(emptyFlagPaper));
        Assert.assertTrue(documents.contains(coauthorHidPaper));
        Assert.assertFalse(documents.contains(hiddenPaper));
        Assert.assertFalse(documents.contains(falseFlagPaper));
    }

    @Test
    public void sharedCoAuthorCountsOnlyVisiblePublications() throws Exception {
        String ns = "http://example.org/shared/";
        String ego = ns + "ego";
        String alice = ns + "alice";
        String bob = ns + "bob";
        String carol = ns + "carol";
        String visiblePaper = ns + "visible";
        String hiddenPaper = ns + "hidden";

        Model model = ModelFactory.createDefaultModel();
        addPerson(model, ego, "Ego");
        addPerson(model, alice, "Alice");
        addPerson(model, bob, "Bob");
        addPerson(model, carol, "Carol");

        addDocument(model, visiblePaper, "2018-06-01T00:00:00");
        linkAuthorship(model, ego, ns + "ego-visible", visiblePaper, null);
        linkAuthorship(model, alice, ns + "alice-visible", visiblePaper, null);
        linkAuthorship(model, carol, ns + "carol-visible", visiblePaper, null);

        addDocument(model, hiddenPaper, "2019-06-01T00:00:00");
        linkAuthorship(model, ego, ns + "ego-hidden", hiddenPaper, ResourceFactory.createPlainLiteral("true"));
        linkAuthorship(model, alice, ns + "alice-hidden", hiddenPaper, null);
        linkAuthorship(model, bob, ns + "bob-hidden", hiddenPaper, null);

        CoAuthorshipData data = run(ego, model);
        Set<String> collaborators = collaboratorUris(data);

        Assert.assertTrue(collaborators.contains(alice));
        Assert.assertTrue(collaborators.contains(carol));
        Assert.assertFalse(collaborators.contains(bob));
        Assert.assertTrue(documentUris(data).contains(visiblePaper));
        Assert.assertFalse(documentUris(data).contains(hiddenPaper));

        Collaboration egoAlice = collaborationBetween(data, ego, alice);
        Assert.assertNotNull(egoAlice);
        Assert.assertEquals(1, egoAlice.getNumOfCollaborations());
        Assert.assertEquals(visiblePaper, onlyActivity(egoAlice).getActivityURI());
        Assert.assertEquals("2018-06-01T00:00:00", onlyActivity(egoAlice).getActivityDate());

        Assert.assertNotNull(collaborationBetween(data, ego, carol));
        Assert.assertNotNull(collaborationBetween(data, alice, carol));
        Assert.assertNull(collaborationBetween(data, ego, bob));
        Assert.assertNull(collaborationBetween(data, alice, bob));
    }

    private static CoAuthorshipData run(String egoUri, Model model) throws MalformedQueryParametersException {
        RDFService rdfService = new RDFServiceModel(model);
        VitroRequest request = requestFor(rdfService);
        return new CoAuthorshipQueryRunner(egoUri, request, LOG).getQueryResult();
    }

    private static VitroRequest requestFor(final RDFService rdfService) {
        HttpServletRequest servletRequest = (HttpServletRequest) Proxy.newProxyInstance(
                HttpServletRequest.class.getClassLoader(),
                new Class<?>[] {HttpServletRequest.class},
                new DefaultHandler());
        return new VitroRequest(servletRequest) {
            @Override
            public RDFService getRDFService() {
                return rdfService;
            }

            @Override
            public WebappDaoFactory getWebappDaoFactory() {
                return (WebappDaoFactory) Proxy.newProxyInstance(
                        WebappDaoFactory.class.getClassLoader(),
                        new Class<?>[] {WebappDaoFactory.class},
                        new DaoHandler());
            }
        };
    }

    private static void addPerson(Model model, String uri, String label) {
        Resource person = model.createResource(uri);
        person.addProperty(RDF.type, ResourceFactory.createResource(FOAF_PERSON));
        person.addProperty(RDFS.label, label);
    }

    private static void addDocument(Model model, String uri, String dateTime) {
        Resource document = model.createResource(uri);
        document.addProperty(RDF.type, ResourceFactory.createResource(DOCUMENT_TYPE));
        if (dateTime != null) {
            Resource date = model.createResource(uri + "-date");
            date.addProperty(ResourceFactory.createProperty(DATE_TIME), dateTime);
            document.addProperty(ResourceFactory.createProperty(DATE_TIME_VALUE), date);
        }
    }

    private static void linkAuthorship(Model model, String personUri, String authorshipUri, String documentUri,
            RDFNode hideValue) {
        Resource authorship = model.createResource(authorshipUri);
        authorship.addProperty(RDF.type, ResourceFactory.createResource(AUTHORSHIP_TYPE));
        authorship.addProperty(ResourceFactory.createProperty(RELATES), model.getResource(personUri));
        authorship.addProperty(ResourceFactory.createProperty(RELATES), model.getResource(documentUri));
        model.getResource(personUri).addProperty(ResourceFactory.createProperty(RELATED_BY), authorship);
        model.getResource(documentUri).addProperty(ResourceFactory.createProperty(RELATED_BY), authorship);
        if (hideValue != null) {
            authorship.addProperty(ResourceFactory.createProperty(HIDE_FROM_DISPLAY), hideValue);
        }
    }

    private static void addVCardCoAuthor(Model model, String documentUri, String authorshipUri, String familyName,
            String givenName) {
        String vcardUri = authorshipUri + "-vcard";
        Resource name = model.createResource(vcardUri + "-name");
        name.addProperty(ResourceFactory.createProperty(VCARD_FAMILY), familyName);
        name.addProperty(ResourceFactory.createProperty(VCARD_GIVEN), givenName);

        Resource vcard = model.createResource(vcardUri);
        vcard.addProperty(RDF.type, ResourceFactory.createResource(VCARD_INDIVIDUAL));
        vcard.addProperty(ResourceFactory.createProperty(VCARD_HAS_NAME), name);

        Resource authorship = model.createResource(authorshipUri);
        authorship.addProperty(RDF.type, ResourceFactory.createResource(AUTHORSHIP_TYPE));
        authorship.addProperty(ResourceFactory.createProperty(RELATES), vcard);
        model.getResource(documentUri).addProperty(ResourceFactory.createProperty(RELATED_BY), authorship);
    }

    private static Set<String> collaboratorUris(CoAuthorshipData data) {
        Set<String> uris = new HashSet<String>();
        for (Collaborator collaborator : data.getCollaborators()) {
            uris.add(collaborator.getCollaboratorURI());
        }
        return uris;
    }

    private static Set<String> documentUris(CoAuthorshipData data) {
        Set<String> uris = new HashSet<String>();
        for (Activity document : data.getDocuments().values()) {
            uris.add(document.getActivityURI());
        }
        return uris;
    }

    private static Collaboration collaborationBetween(CoAuthorshipData data, String uriA, String uriB) {
        for (Collaboration edge : data.getCollaborations()) {
            String source = edge.getSourceCollaborator().getCollaboratorURI();
            String target = edge.getTargetCollaborator().getCollaboratorURI();
            if ((uriA.equals(source) && uriB.equals(target)) || (uriB.equals(source) && uriA.equals(target))) {
                return edge;
            }
        }
        return null;
    }

    private static Activity onlyActivity(Collaboration collaboration) {
        Assert.assertEquals(1, collaboration.getCollaborationActivities().size());
        return collaboration.getCollaborationActivities().iterator().next();
    }

    /**
     * Returns defaults so an unused servlet or DAO method does not throw.
     * getIndividualByURI returns null, which the query runner treats as an unknown label.
     */
    private static final class DefaultHandler implements InvocationHandler {
        @Override
        public Object invoke(Object proxy, Method method, Object[] args) {
            if (method.getDeclaringClass() == Object.class) {
                return objectResult(proxy, method, args);
            }
            Class<?> returnType = method.getReturnType();
            if (boolean.class.equals(returnType)) {
                return Boolean.FALSE;
            }
            if (int.class.equals(returnType)) {
                return Integer.valueOf(0);
            }
            if (long.class.equals(returnType)) {
                return Long.valueOf(0L);
            }
            return null;
        }

        private Object objectResult(Object proxy, Method method, Object[] args) {
            String name = method.getName();
            if ("hashCode".equals(name)) {
                return Integer.valueOf(System.identityHashCode(proxy));
            }
            if ("equals".equals(name)) {
                return Boolean.valueOf(proxy == args[0]);
            }
            if ("toString".equals(name)) {
                return "proxy";
            }
            return null;
        }
    }

    private static final class DaoHandler implements InvocationHandler {
        @Override
        public Object invoke(Object proxy, Method method, Object[] args) {
            if ("getIndividualDao".equals(method.getName())) {
                return Proxy.newProxyInstance(
                        IndividualDao.class.getClassLoader(),
                        new Class<?>[] {IndividualDao.class},
                        new DefaultHandler());
            }
            return new DefaultHandler().invoke(proxy, method, args);
        }
    }
}
