package net.programmierecke.radiodroid2.importing;

import java.util.ArrayList;
import java.util.List;

/** Selection belongs to the catalogue, including picked entries hidden by a later filter. */
public final class ImportSelection {
    private ImportSelection() {}

    public static List<ImportStation> selected(List<ImportStation> catalogue) {
        List<ImportStation> result = new ArrayList<>();
        for (ImportStation station : catalogue) if (station.selected) result.add(station);
        return result;
    }
}
