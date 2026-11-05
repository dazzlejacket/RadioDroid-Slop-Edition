package net.programmierecke.radiodroid2;

import android.content.Context;

import net.programmierecke.radiodroid2.station.DataRadioStation;

public class HistoryManager extends StationSaveManager{
    private static final int MAXSIZE = 25;

    @Override
    public String getSaveId(){
        return "history";
    }

    public HistoryManager(Context ctx) {
        super(ctx);
    }

    @Override
    public void add(DataRadioStation station){
        DataRadioStation stationFromHistory = getById(station.StationUuid);
        if (stationFromHistory != null) {
            stationList.removeEqual(stationFromHistory);
            stationList.addFirst(stationFromHistory);
            Save();
            return;
        }

        cutList(MAXSIZE - 1);
        super.addFront(station);
    }

    /**
     * Keeps the list of the history at its size.
     *
     * <p>The list that is kept is a list of its own and not a view of the
     * old one. A view would still be changed by the next station that is
     * added, and the history would grow past the size it is meant to
     * have.</p>
     */
    private void cutList(int count){
        stationList.keepFirst(count);
    }
}
