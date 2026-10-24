/*
 * Ported from xueshi86/RadioDroid (GPL-3.0) and adapted to the
 * morckx/RadioDroid modern foundation.
 *
 * Original work: xueshi86 <https://github.com/xueshi86/RadioDroid>
 * RadioDroid is free software, licensed under the GNU General Public License
 * version 3 or later. See the LICENCE file in the repository root.
 */
package net.programmierecke.radiodroid2.webdav;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Failure of a WebDAV operation.
 *
 * <p>The {@link Kind} lets the caller decide what to tell the user without
 * parsing an error message, and it keeps the UI free of HTTP status codes.</p>
 */
public class WebDavException extends Exception {

    public enum Kind {
        /** The server could not be reached at all. */
        NETWORK,
        /** The server answered 401 - wrong user name or password. */
        AUTHENTICATION,
        /** The server answered 403 - the account may not write here. */
        PERMISSION,
        /** The server answered 404 - the remote folder or file is missing. */
        NOT_FOUND,
        /** The server does not implement the WebDAV verb we used. */
        PROTOCOL,
        /** The request or the payload was rejected before it was sent. */
        INVALID_DATA,
        /** The remote file was larger than we are willing to download. */
        TOO_LARGE
    }

    private final Kind kind;

    public WebDavException(@NonNull Kind kind, @NonNull String message) {
        super(message);
        this.kind = kind;
    }

    public WebDavException(@NonNull Kind kind, @NonNull String message, @Nullable Throwable cause) {
        super(message, cause);
        this.kind = kind;
    }

    @NonNull
    public Kind getKind() {
        return kind;
    }
}
