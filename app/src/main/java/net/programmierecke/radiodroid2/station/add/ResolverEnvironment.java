package net.programmierecke.radiodroid2.station.add;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.List;

/**
 * The things that the search for a stream needs from the outside.
 *
 * <p>The search is written against this interface and not against the
 * network, so that every step of it can be checked in a unit test. The app
 * gives it a reader that reads the web and a reader that knows the
 * directory of the radio browser.</p>
 */
public interface ResolverEnvironment {

    /**
     * Asks a server whether an address serves a radio stream.
     *
     * @param url the address to ask about.
     * @return the answer of the server.
     */
    @NonNull
    StreamProber.ProbeResult probe(@NonNull String url);

    /**
     * Reads a document of the web.
     *
     * @param url the address of the document.
     * @return the document, or null when it could not be read.
     */
    @Nullable
    Document read(@NonNull String url);

    /**
     * Looks for the stations of the directory whose name holds the word.
     *
     * @param keywords the word of the name of the station.
     * @param limit    how many stations are looked for at most.
     * @return the stations that the directory knows.
     */
    @NonNull
    List<DirectoryStation> searchDirectory(@NonNull String keywords, int limit);

    /**
     * A document of the web that was read.
     */
    final class Document {
        /** The address the document was read from. */
        @NonNull
        public final String url;
        /** The name of the kind of the document, may be empty. */
        @NonNull
        public final String contentType;
        /** The text of the document. */
        @NonNull
        public final String body;

        /**
         * A document of the web.
         *
         * @param url         the address the document was read from.
         * @param contentType the name of the kind of the document.
         * @param body        the text of the document.
         */
        public Document(@NonNull String url, @Nullable String contentType, @Nullable String body) {
            this.url = url;
            this.contentType = contentType == null ? "" : contentType;
            this.body = body == null ? "" : body;
        }
    }

    /**
     * A station of the directory of the radio browser.
     */
    final class DirectoryStation {
        /** The number of the station in the directory. */
        @NonNull
        public final String uuid;
        /** The name of the station. */
        @NonNull
        public final String name;
        /** The address of the stream of the station. */
        @NonNull
        public final String streamUrl;
        /** The address of the page of the station. */
        @NonNull
        public final String homePageUrl;
        /** The address of the picture of the station. */
        @NonNull
        public final String iconUrl;
        /** The country of the station. */
        @NonNull
        public final String country;
        /** The language of the station. */
        @NonNull
        public final String language;
        /** The kinds of the station. */
        @NonNull
        public final String tags;

        /**
         * A station of the directory.
         *
         * @param uuid        the number of the station.
         * @param name        the name of the station.
         * @param streamUrl   the address of the stream.
         * @param homePageUrl the address of the page of the station.
         * @param iconUrl     the address of the picture.
         * @param country     the country of the station.
         * @param language    the language of the station.
         * @param tags        the kinds of the station.
         */
        public DirectoryStation(@Nullable String uuid, @Nullable String name, @Nullable String streamUrl,
                                @Nullable String homePageUrl, @Nullable String iconUrl, @Nullable String country,
                                @Nullable String language, @Nullable String tags) {
            this.uuid = uuid == null ? "" : uuid;
            this.name = name == null ? "" : name;
            this.streamUrl = streamUrl == null ? "" : streamUrl;
            this.homePageUrl = homePageUrl == null ? "" : homePageUrl;
            this.iconUrl = iconUrl == null ? "" : iconUrl;
            this.country = country == null ? "" : country;
            this.language = language == null ? "" : language;
            this.tags = tags == null ? "" : tags;
        }
    }
}
