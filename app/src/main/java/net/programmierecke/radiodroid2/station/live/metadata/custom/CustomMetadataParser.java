package net.programmierecke.radiodroid2.station.live.metadata.custom;

import java.io.StringReader;
import net.programmierecke.radiodroid2.station.live.metadata.discovery.DiscoveryParsers;
import javax.xml.parsers.DocumentBuilderFactory;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

public final class CustomMetadataParser {
    public static final class Track {
        public final String artist;
        public final String title;

        public final String album, artwork;
        public final long timestamp;

        Track(String artist, String title, String album, String artwork, long timestamp) {
            this.artist = artist;
            this.title = title;
            this.album = album;
            this.artwork = artwork;
            this.timestamp = timestamp;
        }
    }

    private CustomMetadataParser() {}

    public static Track parse(String body, StationMetadataConfig config) throws Exception {
        String artist;
        String title;
        String album = "", artwork = "", time = "";
        switch (config.format) {
            case JSON:
                Object root = new JSONTokener(body).nextValue();
                artist = json(root, config.artist);
                title = json(root, config.title);
                album = json(root, config.album);
                artwork = json(root, config.artwork);
                time = json(root, config.timestamp);
                break;
            case XML:
                if (body.contains("<!DOCTYPE")) throw new SAXException("Document types are disabled");
                DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
                factory.setExpandEntityReferences(false);
                javax.xml.parsers.DocumentBuilder builder = factory.newDocumentBuilder();
                builder.setEntityResolver((publicId, systemId) -> {
                    throw new SAXException("External entities are disabled");
                });
                builder.setErrorHandler(new org.xml.sax.helpers.DefaultHandler());
                Element element = builder.parse(new InputSource(new StringReader(body))).getDocumentElement();
                artist = xml(element, config.artist);
                title = xml(element, config.title);
                album = xml(element, config.album);
                artwork = xml(element, config.artwork);
                time = xml(element, config.timestamp);
                break;
            default:
                if (config.artist.isEmpty()) {
                    artist = "";
                    title = body;
                } else {
                    int divider = body.indexOf(config.artist);
                    if (divider < 0) throw new IllegalArgumentException("Missing text separator");
                    String left = body.substring(0, divider);
                    String right = body.substring(divider + config.artist.length());
                    boolean artistFirst = !"1".equals(config.title);
                    artist = artistFirst ? left : right;
                    title = artistFirst ? right : left;
                }
        }
        title = clean(title);
        if (title.isEmpty()) throw new IllegalArgumentException("Missing title");
        long timestamp = 0;
        if (config.format != StationMetadataConfig.Format.TEXT && !config.timestamp.isEmpty()) {
            timestamp = DiscoveryParsers.timestamp(time);
            if (timestamp <= 0 && time.matches("[0-9]{10}|[0-9]{13}")) {
                timestamp = Long.parseLong(time) * (time.length() == 10 ? 1000L : 1L);
            }
            if (timestamp <= 0) throw new IllegalArgumentException("Invalid song timestamp");
        }
        return new Track(clean(artist), title, clean(album), artwork.trim(), timestamp);
    }

    private static String json(Object value, String path) {
        if (path.isEmpty()) return "";
        for (String part : path.split("\\.")) {
            if (value instanceof JSONObject) {
                value = ((JSONObject) value).opt(part);
            } else if (value instanceof JSONArray && part.matches("[0-9]{1,8}")) {
                value = ((JSONArray) value).opt(Integer.parseInt(part));
            } else {
                return "";
            }
        }
        return value instanceof String || value instanceof Number ? value.toString() : "";
    }

    private static String xml(Element root, String path) {
        if (path.isEmpty()) return "";
        Node current = root;
        for (String part : path.split("\\.")) {
            Node child = current.getFirstChild();
            while (child != null && (child.getNodeType() != Node.ELEMENT_NODE
                    || !part.equals(child.getNodeName()))) child = child.getNextSibling();
            if (child == null) return "";
            current = child;
        }
        return current.getTextContent();
    }

    private static String clean(String value) {
        String text = value.replaceAll("[\\p{Cntrl}]", " ").trim();
        return text.substring(0, Math.min(text.length(), 300));
    }
}
