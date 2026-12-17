package com.dsg.nexusmod.updates;

import java.io.ByteArrayInputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;

/**
 * Utilitário de parsing XML seguro e acesso direto a elementos/atributos,
 * usado pelos parsers de catálogo e de {@code plugin.xml}.
 *
 * <p>Protege contra ataques XXE (XML External Entity) e expansão de entidades
 * desativando DOCTYPE, entidades externas (gerais e de parâmetro), DTDs
 * externos, XInclude e expansão de referências de entidade, além de ativar
 * {@code FEATURE_SECURE_PROCESSING} e bloquear acesso a DTD/schema externos
 * via {@code ACCESS_EXTERNAL_DTD} e {@code ACCESS_EXTERNAL_SCHEMA}. Um
 * {@code EntityResolver} que rejeita qualquer resolução externa é instalado
 * como camada adicional de defesa. Documentos malformados ou com DOCTYPE são
 * rejeitados com {@link PluginUpdateException} código
 * {@link PluginUpdateErrorCode#CATALOG_INVALID}.</p>
 *
 * <p>Os métodos de acesso trabalham apenas com filhos diretos do elemento
 * (não descem na árvore), o que torna o parsing previsível e evita
 * ambiguidades em XMLs aninhados.</p>
 */
final class XmlSupport {

    private static final Logger log = LoggerFactory.getLogger(XmlSupport.class);
    private static final Pattern LATIN1_DECLARATION = Pattern.compile(
            "^<\\?xml\\s+[^?]*\\bencoding\\s*=\\s*['\"]ISO-8859-1['\"]",
            Pattern.CASE_INSENSITIVE);

    /**
     * Construtor privado: a classe é utilitária e expõe apenas métodos
     * estáticos.
     */
    private XmlSupport() {
    }

    /**
     * Faz o parse de um documento XML com configurações seguras contra XXE.
     *
     * <p>Erros de sintaxe (incluindo DOCTYPE bloqueado) são reportados como
     * {@link PluginUpdateErrorCode#CATALOG_INVALID} com a mensagem do
     * {@link SAXParseException}; demais falhas de configuração/parsing geram
     * o mesmo código com mensagem genérica.</p>
     *
     * @param xml           conteúdo bruto do documento
     * @param documentLabel rótulo usado nas mensagens de erro (ex.: nome do
     *                      documento e plugin)
     * @return o {@link Document} DOM parseado
     * @throws PluginUpdateException se o documento estiver vazio, malformado
     *                               ou violar as restrições de segurança
     */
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
            InputSource source = new InputSource(new ByteArrayInputStream(xml));
            if (isUtf8MisdeclaredAsLatin1(xml)) {
                log.warn("{} declara ISO-8859-1, mas contém UTF-8; interpretando como UTF-8", documentLabel);
                source.setEncoding(StandardCharsets.UTF_8.name());
            }
            return builder.parse(source);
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

    // UTF-8 válido também pode representar texto ISO-8859-1; a preferência é
    // intencional para compatibilidade com catálogos publicados incorretamente.
    private static boolean isUtf8MisdeclaredAsLatin1(byte[] xml) {
        int prefixLength = Math.min(xml.length, 512);
        String prefix = new String(xml, 0, prefixLength, StandardCharsets.ISO_8859_1);
        if (!LATIN1_DECLARATION.matcher(prefix).find()) {
            return false;
        }
        boolean nonAscii = false;
        for (byte value : xml) {
            if (value < 0) {
                nonAscii = true;
                break;
            }
        }
        if (!nonAscii) {
            return false;
        }
        try {
            StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(xml));
            return true;
        } catch (CharacterCodingException ex) {
            return false;
        }
    }

    /**
     * Cria a exceção padronizada de conteúdo inválido, usando o código
     * {@link PluginUpdateErrorCode#CATALOG_INVALID}.
     *
     * @param documentLabel rótulo do documento
     * @param message       detalhe do problema
     * @return exceção de validação pronta para lançar
     */
    static PluginUpdateException invalid(String documentLabel, String message) {
        return new PluginUpdateException(
                PluginUpdateErrorCode.CATALOG_INVALID,
                documentLabel + " inválido: " + message);
    }

    /**
     * Obtém o texto (aparado) de um filho direto obrigatório.
     *
     * @param parent  elemento pai
     * @param tagName nome do filho direto
     * @param label   rótulo do documento para mensagens de erro
     * @return texto aparado do filho (string vazia se o elemento for vazio)
     * @throws PluginUpdateException se o filho obrigatório não existir
     */
    static String requiredText(Element parent, String tagName, String label) {
        Element child = requiredElement(parent, tagName, label);
        return child.getTextContent() == null ? "" : child.getTextContent().trim();
    }

    /**
     * Obtém um filho direto obrigatório.
     *
     * @param parent  elemento pai
     * @param tagName nome do filho direto
     * @param label   rótulo do documento para mensagens de erro
     * @return o elemento filho encontrado
     * @throws PluginUpdateException se o filho obrigatório não existir
     */
    static Element requiredElement(Element parent, String tagName, String label) {
        Element child = directChild(parent, tagName);
        if (child == null) {
            throw invalid(label, "campo obrigatório ausente '" + tagName + "'");
        }
        return child;
    }

    /**
     * Obtém o texto (aparado) de um filho direto opcional, retornando string
     * vazia quando ausente ou vazio.
     *
     * @param parent  elemento pai
     * @param tagName nome do filho direto
     * @return texto aparado ou string vazia
     */
    static String textOf(Element parent, String tagName) {
        Element child = directChild(parent, tagName);
        if (child == null) {
            return "";
        }
        return child.getTextContent() == null ? "" : child.getTextContent().trim();
    }

    /**
     * Obtém o texto (aparado) de um filho direto opcional, distinguindo
     * ausência ({@code null}) de elemento vazio (string vazia).
     *
     * @param parent  elemento pai
     * @param tagName nome do filho direto
     * @return texto aparado, string vazia se o elemento existir sem texto, ou
     *         {@code null} se o filho não existir
     */
    static String optionalChildText(Element parent, String tagName) {
        Element child = directChild(parent, tagName);
        if (child == null) {
            return null;
        }
        return child.getTextContent() == null ? "" : child.getTextContent().trim();
    }

    /**
     * Procura o primeiro filho direto de {@code parent} cujo nome coincida com
     * {@code tagName}. Apenas nós de elemento são considerados (texto,
     * comentários e CDATA são ignorados).
     *
     * @param parent  elemento pai
     * @param tagName nome do elemento procurado
     * @return o filho direto encontrado ou {@code null}
     */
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

    /**
     * Cria e configura uma {@link DocumentBuilderFactory} endurecida contra
     * XXE e expansão de entidades: sem DOCTYPE, sem entidades externas, sem
     * carregamento de DTD externo, sem XInclude, sem expansão de referências e
     * sem acesso a DTD/schema externos.
     *
     * @return fábrica configurada
     * @throws Exception se algum recurso de segurança não for suportado pelo
     *                   parser XML da JVM
     */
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

    /**
     * {@link ErrorHandler} que ignora avisos mas propaga erros e erros fatais
     * do parser como {@link SAXException}, garantindo que documentos
     * malformados não sejam aceitos silenciosamente.
     */
    private static final class SilentErrorHandler implements ErrorHandler {

        /**
         * Ignora avisos não fatais emitidos pelo parser.
         *
         * @param exception aviso do parser
         */
        @Override
        public void warning(SAXParseException exception) {
            // Ignora avisos do parser.
        }

        /**
         * Propaga erros de parsing como exceção, interrompendo a leitura.
         *
         * @param exception erro detectado pelo parser
         * @throws SAXException sempre lançada com a exceção recebida
         */
        @Override
        public void error(SAXParseException exception) throws SAXException {
            throw exception;
        }

        /**
         * Propaga erros fatais de parsing como exceção, interrompendo a
         * leitura.
         *
         * @param exception erro fatal detectado pelo parser
         * @throws SAXException sempre lançada com a exceção recebida
         */
        @Override
        public void fatalError(SAXParseException exception) throws SAXException {
            throw exception;
        }
    }
}
