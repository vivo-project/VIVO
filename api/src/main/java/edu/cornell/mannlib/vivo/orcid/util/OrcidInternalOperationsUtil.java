package edu.cornell.mannlib.vivo.orcid.util;

import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Base64;

import javax.annotation.Nullable;
import javax.crypto.BadPaddingException;
import javax.crypto.Cipher;
import javax.crypto.IllegalBlockSizeException;
import javax.crypto.NoSuchPaddingException;
import javax.crypto.spec.SecretKeySpec;

import edu.cornell.mannlib.vitro.webapp.config.ConfigurationProperties;
import edu.cornell.mannlib.vitro.webapp.dao.VitroVocabulary;
import edu.cornell.mannlib.vitro.webapp.modelaccess.ContextModelAccess;
import edu.cornell.mannlib.vitro.webapp.modelaccess.ModelAccess;
import edu.cornell.mannlib.vitro.webapp.modelaccess.ModelNames;
import edu.cornell.mannlib.vivo.orcid.OrcidIdDataGetter;
import org.apache.jena.ontology.OntModel;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.ResourceFactory;
import org.apache.jena.rdf.model.StmtIterator;
import org.apache.jena.shared.Lock;
import org.apache.jena.vocabulary.OWL;
import org.apache.jena.vocabulary.RDF;

public class OrcidInternalOperationsUtil {

    private static final String ENCRYPTION_ALGORITHM = "AES";
    private static final String ENCRYPTION_TRANSFORMATION = "AES/ECB/PKCS5Padding";
    public static String ACCESS_TOKEN_PROPERTY = "http://vivoweb.org/ontology/core#orcidAccessToken";
    public static String REFRESH_TOKEN_PROPERTY = "http://vivoweb.org/ontology/core#refreshToken";
    public static String TOKEN_EXPIRES_IN_PROPERTY = "http://vivoweb.org/ontology/core#tokenExpiresIn";
    public static String TOKEN_CREATED_AT_PROPERTY = "http://vivoweb.org/ontology/core#tokenCreatedAt";
    public static String PUSHED_TO_ORCID_REPOSITORY = "http://vivoweb.org/ontology/core#pushedToOrcidRepository";
    public static String ORCID_PUT_CODE = "http://vivoweb.org/ontology/core#orcidPutCode";
    public static String ALLOW_PUSH_PROPERTY = VitroVocabulary.vitroURI + "allowedPush";

    private static OntModel getOntModel(boolean isAboxAssertions) {
        ContextModelAccess cma = ModelAccess.getInstance();
        return cma.getOntModel(isAboxAssertions ? ModelNames.ABOX_ASSERTIONS : ModelNames.INTEGRATION_SETTINGS);
    }

    public static void updateOrcidIdForUser(String individualUri, String orcidId) {
        OntModel ontologyModel = getOntModel(true);

        String orcidUri = "https://orcid.org/" + orcidId;

        Resource person = ontologyModel.createResource(individualUri);
        Resource orcid = ontologyModel.createResource(orcidUri);

        replaceValues(ontologyModel,
            new PropertyValue(person, ResourceFactory.createProperty(OrcidIdDataGetter.ORCID_ID), orcid),
            new PropertyValue(orcid, ResourceFactory.createProperty(OrcidIdDataGetter.ORCID_IS_CONFIRMED), person),
            new PropertyValue(orcid, RDF.type, OWL.Thing)
        );
    }

    public static void updateOrcidCredentialsForUser(String individualUri, String accessToken, String refreshToken,
                                                     int expiresIn) {
        Resource personResource = ResourceFactory.createResource(individualUri);
        long tokenCreationTime = Instant.now().getEpochSecond();

        replaceValues(getOntModel(false),
            new PropertyValue(personResource, ResourceFactory.createProperty(ACCESS_TOKEN_PROPERTY),
                ResourceFactory.createTypedLiteral(encryptSecret(accessToken))),
            new PropertyValue(personResource, ResourceFactory.createProperty(REFRESH_TOKEN_PROPERTY),
                ResourceFactory.createTypedLiteral(encryptSecret(refreshToken))),
            new PropertyValue(personResource, ResourceFactory.createProperty(TOKEN_EXPIRES_IN_PROPERTY),
                ResourceFactory.createTypedLiteral(expiresIn)),
            new PropertyValue(personResource, ResourceFactory.createProperty(TOKEN_CREATED_AT_PROPERTY),
                ResourceFactory.createTypedLiteral(tokenCreationTime))
        );
    }

    public static void removeOrcidCredentialsForUser(String individualUri) {
        Resource personResource = ResourceFactory.createResource(individualUri);

        replaceValues(getOntModel(false),
            new PropertyValue(personResource, ResourceFactory.createProperty(ACCESS_TOKEN_PROPERTY), null),
            new PropertyValue(personResource, ResourceFactory.createProperty(REFRESH_TOKEN_PROPERTY), null),
            new PropertyValue(personResource, ResourceFactory.createProperty(TOKEN_EXPIRES_IN_PROPERTY), null),
            new PropertyValue(personResource, ResourceFactory.createProperty(TOKEN_CREATED_AT_PROPERTY), null),
            new PropertyValue(personResource, ResourceFactory.createProperty(ALLOW_PUSH_PROPERTY),
                ResourceFactory.createTypedLiteral(false))
        );
    }

    public static void setAllowPushStatusForIndividual(String individualUri, boolean status) {
        replaceValues(getOntModel(false),
            new PropertyValue(ResourceFactory.createResource(individualUri),
                ResourceFactory.createProperty(ALLOW_PUSH_PROPERTY), ResourceFactory.createTypedLiteral(status))
        );
    }

    public static boolean getAllowPushStatusForIndividual(String individualUri) {
        OntModel ontologyModel = getOntModel(false);
        Resource personResource = ResourceFactory.createResource(individualUri);

        StmtIterator iter = ontologyModel.listStatements(
            personResource,
            ResourceFactory.createProperty(ALLOW_PUSH_PROPERTY),
            (RDFNode) null
        );

        return iter.hasNext() && iter.nextStatement().getLiteral().getBoolean();
    }

    public static boolean hasConfiguredPushCredentials(String individualUri) {
        Resource personResource = ResourceFactory.createResource(individualUri);

        StmtIterator iterAccessToken =
            getOntModel(false)
                .listStatements(
                    personResource,
                    ResourceFactory.createProperty(ACCESS_TOKEN_PROPERTY),
                    (RDFNode) null
                );

        StmtIterator iterOrcidId =
            getOntModel(true)
                .listStatements(
                    personResource,
                    ResourceFactory.createProperty(OrcidIdDataGetter.ORCID_ID),
                    (RDFNode) null
                );

        return iterAccessToken.hasNext() && iterOrcidId.hasNext();
    }

    /**
     * Checks if an item should be cleaned up based on its creation time and lifespan
     *
     * @param createdAt            Epoch seconds when the item was created
     * @param lastsForSeconds      How long the item should last in seconds
     * @param cleanupBufferSeconds Optional buffer seconds before actual expiration to trigger cleanup (default 0)
     * @return true if the item should be cleaned up, false otherwise
     */
    public static boolean shouldCleanup(long createdAt, int lastsForSeconds, Integer cleanupBufferSeconds) {
        if (createdAt <= 0) {
            return true; // Invalid creation time, clean it up
        }

        if (lastsForSeconds <= 0) {
            return true; // Zero or negative lifespan, clean it up immediately
        }

        int buffer = cleanupBufferSeconds != null ? cleanupBufferSeconds : 0;
        long expirationTime = createdAt + (lastsForSeconds - buffer);
        long currentTime = Instant.now().getEpochSecond();

        return currentTime > expirationTime;
    }

    /**
     * Overloaded method without buffer
     */
    public static boolean shouldCleanup(long createdAt, int lastsForSeconds) {
        return shouldCleanup(createdAt, lastsForSeconds, 0);
    }

    @Nullable
    public static String encryptSecret(String plainText) {
        ConfigurationProperties props = ConfigurationProperties.getInstance();
        String base64Key = props.getProperty("orcid.secrets.encryptionKey");

        byte[] keyBytes = Base64.getDecoder().decode(base64Key);
        SecretKeySpec secretKey = new SecretKeySpec(keyBytes, ENCRYPTION_ALGORITHM);

        try {
            Cipher cipher = Cipher.getInstance(ENCRYPTION_TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, secretKey);
            byte[] encryptedBytes = cipher.doFinal(plainText.getBytes());

            return Base64.getEncoder().encodeToString(encryptedBytes);
        } catch (NoSuchAlgorithmException | BadPaddingException |
                 IllegalBlockSizeException | InvalidKeyException |
                 NoSuchPaddingException e) {
            return null;
        }
    }

    @Nullable
    public static String decryptSecret(String encryptedText) {
        ConfigurationProperties props = ConfigurationProperties.getInstance();
        String base64Key = props.getProperty("orcid.secrets.encryptionKey");

        byte[] keyBytes = Base64.getDecoder().decode(base64Key);
        SecretKeySpec secretKey = new SecretKeySpec(keyBytes, ENCRYPTION_ALGORITHM);

        try {
            Cipher cipher = Cipher.getInstance(ENCRYPTION_TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, secretKey);
            byte[] encryptedBytes = Base64.getDecoder().decode(encryptedText);
            byte[] decryptedBytes = cipher.doFinal(encryptedBytes);

            return new String(decryptedBytes);
        } catch (NoSuchAlgorithmException | BadPaddingException |
                 IllegalBlockSizeException | InvalidKeyException |
                 NoSuchPaddingException e) {
            return null;
        }
    }

    private static void replaceValues(OntModel ontologyModel, PropertyValue... values) {
        Model additions = ModelFactory.createDefaultModel();
        Model removals = ModelFactory.createDefaultModel();

        ontologyModel.enterCriticalSection(Lock.WRITE);
        try {
            for (PropertyValue value : values) {
                removals.add(ontologyModel.listStatements(value.subject, value.property, (RDFNode) null));

                if (value.object != null) {
                    additions.add(value.subject, value.property, value.object);
                }
            }

            Model toRemove = removals.difference(additions);
            Model toAdd = additions.difference(removals);

            if (!toRemove.isEmpty()) {
                ontologyModel.remove(toRemove);
            }

            if (!toAdd.isEmpty()) {
                ontologyModel.add(toAdd);
            }
        } finally {
            ontologyModel.leaveCriticalSection();
        }
    }

    public static void setPushed(String resourceUri, boolean pushed) {
        replaceValues(getOntModel(false),
            new PropertyValue(ResourceFactory.createResource(resourceUri),
                ResourceFactory.createProperty(PUSHED_TO_ORCID_REPOSITORY), ResourceFactory.createTypedLiteral(pushed))
        );
    }

    public static void markAsPushed(String resourceUri, String updateCode) {
        Resource resource = ResourceFactory.createResource(resourceUri);

        replaceValues(getOntModel(false),
            new PropertyValue(resource, ResourceFactory.createProperty(PUSHED_TO_ORCID_REPOSITORY),
                ResourceFactory.createTypedLiteral(true)),
            new PropertyValue(resource, ResourceFactory.createProperty(ORCID_PUT_CODE),
                ResourceFactory.createTypedLiteral(updateCode))
        );
    }

    public static boolean wasResourcePushedInPast(String resourceUri) {
        OntModel ontologyModel = getOntModel(false);

        StmtIterator iter = ontologyModel.listStatements(
            ResourceFactory.createResource(resourceUri),
            ResourceFactory.createProperty(PUSHED_TO_ORCID_REPOSITORY),
            (RDFNode) null
        );

        return iter.hasNext() && iter.nextStatement().getLiteral().getBoolean();
    }

    public static void setOrcidUpdateCode(String resourceUri, String updateCode) {
        replaceValues(getOntModel(false),
            new PropertyValue(ResourceFactory.createResource(resourceUri),
                ResourceFactory.createProperty(ORCID_PUT_CODE), ResourceFactory.createTypedLiteral(updateCode))
        );
    }

    @Nullable
    public static String readOrcidUpdateCode(String resourceUri) {
        OntModel ontologyModel = getOntModel(false);

        StmtIterator iter = ontologyModel.listStatements(
            ResourceFactory.createResource(resourceUri),
            ResourceFactory.createProperty(ORCID_PUT_CODE),
            (RDFNode) null
        );

        if (iter.hasNext()) {
            return iter.nextStatement().getLiteral().getString();
        }

        return null;
    }

    @Nullable
    public static String readOrcidIdForUser(String resourceUri) {
        OntModel ontologyModel = getOntModel(true);

        StmtIterator iter = ontologyModel.listStatements(
            ResourceFactory.createResource(resourceUri),
            ResourceFactory.createProperty(OrcidIdDataGetter.ORCID_ID),
            (RDFNode) null
        );

        if (iter.hasNext()) {
            Object orcidId = iter.nextStatement().getObject();
            if (orcidId != null) {
                return orcidId.toString();
            }
        }

        return null;
    }

    private static final class PropertyValue {

        private final Resource subject;

        private final Property property;

        private final RDFNode object;


        private PropertyValue(Resource subject, Property property, RDFNode object) {
            this.subject = subject;
            this.property = property;
            this.object = object;
        }
    }
}
