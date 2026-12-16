package com.dsg.nexusmod.updates;

import java.io.ByteArrayInputStream;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.ErrorHandler;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;

final class XmlSupport {

    private XmlSupport() {
    }

    static Document parseDocument(byte[] xml, String documentLabel) {
        if (xml == null || xml.length == 0) {
            throw invalid(documentLabel, "documento XML vazio");
        }
        try {
            DocumentBuilderFactory factory = secureFactory();
            DocumentBuilder builder = factory.newDocumentBuilder();
            builder.setEntityResolver((publicId, systemId) -> {
                throw new SAXException("Entidades externas não são permitidas");
            });
            builder.setErrorHandler(new SilentErrorHandler());
            return builder.parse(new ByteArrayInputStream(xml));
        } catch (SAXParseException ex) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.CATALOG_INVALID,
                    documentLabel + " inválido: XML malformado ou com DOCTYPE não permitido ("
                            + ex.getMessage() + ")",
                    ex);
        } catch (PluginUpdateException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.CATALOG_INVALID,
                    documentLabel + " inválido: não foi possível interpretar o XML",
                    ex);
        }
    }

    static PluginUpdateException invalid(String documentLabel, String message) {
        return new PluginUpdateException(
                PluginUpdateErrorCode.CATALOG_INVALID,
                documentLabel + " inválido: " + message);
    }

    static String requiredText(Element parent, String tagName, String label) {
        Element child = requiredElement(parent, tagName, label);
        return child.getTextContent() == null ? "" : child.getTextContent().trim();
    }

    static Element requiredElement(Element parent, String tagName, String label) {
        Element child = directChild(parent, tagName);
        if (child == null) {
            throw invalid(label, "campo obrigatório ausente '" + tagName + "'");
        }
        return child;
    }

    static String textOf(Element parent, String tagName) {
        Element child = directChild(parent, tagName);
        if (child == null) {
            return "";
        }
        return child.getTextContent() == null ? "" : child.getTextContent().trim();
    }

    static String optionalChildText(Element parent, String tagName) {
        Element child = directChild(parent, tagName);
        if (child == null) {
            return null;
        }
        return child.getTextContent() == null ? "" : child.getTextContent().trim();
    }

    static Element directChild(Element parent, String tagName) {
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node node = children.item(i);
            if (node.getNodeType() == Node.ELEMENT_NODE && tagName.equals(node.getNodeName())) {
                return (Element) node;
            }
        }
        return null;
    }

    private static DocumentBuilderFactory secureFactory() throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(false);
        factory.setValidating(false);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setXIncludeAware(false);
        factory.setExpandEntityReferences(false);
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        return factory;
    }

    private static final class SilentErrorHandler implements ErrorHandler {

        @Override
        public void warning(SAXParseException exception) {
            // Ignora avisos do parser.
        }

        @Override
        public void error(SAXParseException exception) throws SAXException {
            throw exception;
        }

        @Override
        public void fatalError(SAXParseException exception) throws SAXException {
            throw exception;
        }
    }
}
