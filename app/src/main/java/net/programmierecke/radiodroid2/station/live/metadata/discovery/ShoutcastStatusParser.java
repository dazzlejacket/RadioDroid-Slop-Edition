package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import java.io.StringReader;
import java.util.Locale;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import okhttp3.HttpUrl;

/** Unqualified /currentsong and /7.html cannot identify a mount and are never probed. */
final class ShoutcastStatusParser {
    private ShoutcastStatusParser() { }

    static DiscoveryTrack parse(String body, HttpUrl stream) throws Exception {
        String upper = body.toUpperCase(Locale.ROOT);
        if (upper.contains("<!DOCTYPE") || upper.contains("<!ENTITY")) return null;
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setExpandEntityReferences(false);
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        Element root = factory.newDocumentBuilder().parse(new InputSource(new StringReader(body)))
                .getDocumentElement();
        if (!root.getTagName().equals("SHOUTCASTSERVER")) return null;
        NodeList streams = root.getElementsByTagName("STREAM");
        Element match = null;
        String sid = stream.queryParameter("sid");
        for (int i = 0; i < streams.getLength(); i++) {
            Element item = (Element) streams.item(i);
            if (text(item, "STREAMPATH").equals(stream.encodedPath())
                    && (sid == null || sid.equals(item.getAttribute("id")))) {
                if (match != null) return null;
                match = item;
            }
        }
        if (match == null || !text(match, "STREAMSTATUS").equals("1")) return null;
        // SHOUTcast statistics has no song timestamp. Display with UNKNOWN confidence only.
        return new DiscoveryTrack("", text(match, "SONGTITLE"), 0);
    }

    private static String text(Element node, String key) {
        NodeList values = node.getElementsByTagName(key);
        return values.getLength() == 1 ? values.item(0).getTextContent().trim() : "";
    }
}
