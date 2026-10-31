package net.programmierecke.radiodroid2.station.live.metadata;

import java.util.Arrays;

/** Remembers immutable publication fields, so repeated headers/tags do not trigger UI work. */
public final class MetadataUpdateGate {
    private Object[] previous;

    public boolean changed(Object... fields) {
        if (previous != null && Arrays.deepEquals(previous, fields)) return false;
        previous = fields.clone();
        return true;
    }

    public void reset() {
        previous = null;
    }
}
