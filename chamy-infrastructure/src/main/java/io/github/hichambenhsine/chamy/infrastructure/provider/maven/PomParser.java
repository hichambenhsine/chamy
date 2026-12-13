package io.github.hichambenhsine.chamy.infrastructure.provider.maven;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.ErrorHandler;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

final class PomParser {

    record PomMetadata(
            String artifactId,
            String packaging,
            List<String> modules,
            List<String> profiles
    ) {
    }

    private static final ErrorHandler SILENT_ERROR_HANDLER = new ErrorHandler() {
        @Override
        public void warning(SAXParseException exception) {
        }

        @Override
        public void error(SAXParseException exception) throws SAXException {
            throw exception;
        }

        @Override
        public void fatalError(SAXParseException exception) throws SAXException {
            throw exception;
        }
    };

    private PomParser() {
    }

    static Optional<PomMetadata> parse(Path pomFile) {
        if (pomFile == null || !Files.isRegularFile(pomFile)) {
            return Optional.empty();
        }

        try (InputStream inputStream = Files.newInputStream(pomFile)) {
            DocumentBuilder builder = createSecureBuilder();
            Document document = builder.parse(inputStream);
            Element root = document.getDocumentElement();
            if (root == null || !"project".equals(localNameOf(root))) {
                return Optional.empty();
            }
            return Optional.of(extractProjectMetadata(root));
        } catch (IOException | SAXException | ParserConfigurationException e) {
            return Optional.empty();
        }
    }

    private static DocumentBuilder createSecureBuilder() throws ParserConfigurationException {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        setFeatureQuietly(factory, "http://apache.org/xml/features/disallow-doctype-decl", true);
        setFeatureQuietly(factory, "http://xml.org/sax/features/external-general-entities", false);
        setFeatureQuietly(factory, "http://xml.org/sax/features/external-parameter-entities", false);
        setFeatureQuietly(factory, "http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
        setAttributeQuietly(factory, XMLConstants.ACCESS_EXTERNAL_DTD, "");
        setAttributeQuietly(factory, XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        factory.setNamespaceAware(true);
        factory.setXIncludeAware(false);
        factory.setExpandEntityReferences(false);

        DocumentBuilder builder = factory.newDocumentBuilder();
        builder.setErrorHandler(SILENT_ERROR_HANDLER);
        return builder;
    }

    private static void setFeatureQuietly(DocumentBuilderFactory factory, String feature, boolean value) {
        try {
            factory.setFeature(feature, value);
        } catch (ParserConfigurationException ignored) {
        }
    }

    private static void setAttributeQuietly(DocumentBuilderFactory factory, String name, Object value) {
        try {
            factory.setAttribute(name, value);
        } catch (IllegalArgumentException ignored) {
        }
    }

    private static PomMetadata extractProjectMetadata(Element projectElement) {
        String artifactId = "";
        String packaging = "jar";
        Set<String> modules = new LinkedHashSet<>();
        Set<String> profiles = new LinkedHashSet<>();

        for (Element child : directChildElements(projectElement)) {
            String tag = localNameOf(child);
            switch (tag) {
                case "artifactId" -> artifactId = trimmedText(child);
                case "packaging" -> {
                    String value = trimmedText(child);
                    if (!value.isEmpty()) {
                        packaging = value;
                    }
                }
                case "modules" -> extractModules(child, modules);
                case "profiles" -> extractProfiles(child, profiles);
                default -> {
                }
            }
        }

        return new PomMetadata(
                artifactId,
                packaging,
                List.copyOf(modules),
                List.copyOf(profiles)
        );
    }

    private static void extractModules(Element modulesElement, Set<String> target) {
        for (Element child : directChildElements(modulesElement)) {
            if ("module".equals(localNameOf(child))) {
                String moduleName = trimmedText(child);
                if (!moduleName.isEmpty()) {
                    target.add(moduleName);
                }
            }
        }
    }

    private static void extractProfiles(Element profilesElement, Set<String> target) {
        for (Element profileElement : directChildElements(profilesElement)) {
            if ("profile".equals(localNameOf(profileElement))) {
                for (Element field : directChildElements(profileElement)) {
                    if ("id".equals(localNameOf(field))) {
                        String profileId = trimmedText(field);
                        if (!profileId.isEmpty()) {
                            target.add(profileId);
                        }
                    }
                }
            }
        }
    }

    private static List<Element> directChildElements(Element parent) {
        NodeList children = parent.getChildNodes();
        List<Element> result = new ArrayList<>();
        for (int i = 0; i < children.getLength(); i++) {
            Node node = children.item(i);
            if (node.getNodeType() == Node.ELEMENT_NODE) {
                result.add((Element) node);
            }
        }
        return result;
    }

    private static String localNameOf(Element element) {
        String localName = element.getLocalName();
        return (localName != null) ? localName : element.getTagName();
    }

    private static String trimmedText(Element element) {
        String content = element.getTextContent();
        return (content != null) ? content.trim() : "";
    }
}