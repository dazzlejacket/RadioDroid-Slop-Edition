package net.programmierecke.radiodroid2.station;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * The list of the stations of a manager, and the lock that guards it.
 *
 * <p>The list belongs to this owner. It is changed in place, and <b>a screen
 * never sees the list itself</b>: a screen gets a {@link #snapshot()}, a copy
 * that cannot change behind the back of a recycler. A list that changes
 * behind the back of a recycler is the crash "Inconsistency detected. Invalid
 * view holder adapter position".</p>
 *
 * <p>The list is changed from more than one thread: the thread of the user
 * interface, the thread that writes the file of the preferences and the
 * thread of the checks of the workspace. Every change therefore happens under
 * the lock of the owner, and every copy that goes out of the owner is taken
 * under the same lock. A copy that is taken without the lock can be a list
 * that is half old and half new, and the recycler is then told about a list
 * that does not exist.</p>
 *
 * <p>Plain Java, so that the rule can be checked in a unit test without a
 * phone.</p>
 */
public class StationListOwner {

    /** The lock that guards the list. */
    private final Object lock = new Object();

    /** The list itself. It only exists inside the lock. */
    private List<DataRadioStation> contents = new ArrayList<>();

    public int size() {
        synchronized (lock) {
            return contents.size();
        }
    }

    public boolean isEmpty() {
        synchronized (lock) {
            return contents.isEmpty();
        }
    }

    public boolean has(String uuid) {
        return getById(uuid) != null;
    }

    public DataRadioStation getById(String uuid) {
        if (uuid == null) {
            return null;
        }
        synchronized (lock) {
            for (int i = 0; i < contents.size(); i++) {
                final DataRadioStation station = contents.get(i);
                if (station != null && uuid.equals(station.StationUuid)) {
                    return station;
                }
            }
        }
        return null;
    }

    public DataRadioStation getFirst() {
        synchronized (lock) {
            return contents.isEmpty() ? null : contents.get(0);
        }
    }

    public DataRadioStation getLast() {
        synchronized (lock) {
            return contents.isEmpty() ? null : contents.get(contents.size() - 1);
        }
    }

    public DataRadioStation getNextById(String uuid) {
        synchronized (lock) {
            if (contents.isEmpty()) {
                return null;
            }
            for (int i = 0; i < contents.size() - 1; i++) {
                if (uuid.equals(contents.get(i).StationUuid)) {
                    return contents.get(i + 1);
                }
            }
            return contents.get(0);
        }
    }

    public DataRadioStation getPreviousById(String uuid) {
        synchronized (lock) {
            if (contents.isEmpty()) {
                return null;
            }
            for (int i = 1; i < contents.size(); i++) {
                if (uuid.equals(contents.get(i).StationUuid)) {
                    return contents.get(i - 1);
                }
            }
            return contents.get(contents.size() - 1);
        }
    }

    /**
     * A copy of the list, safe to hand to a screen.
     *
     * <p>The copy is taken under the lock of the list, so it is either the
     * list as it was before a change or the list as it is after it - never a
     * mixture of both.</p>
     *
     * @return the copy, never null.
     */
    public List<DataRadioStation> snapshot() {
        synchronized (lock) {
            return new ArrayList<>(contents);
        }
    }

    /**
     * A copy of the list that nobody can change.
     *
     * @return the copy, never null.
     */
    public List<DataRadioStation> unmodifiableSnapshot() {
        synchronized (lock) {
            return Collections.unmodifiableList(new ArrayList<>(contents));
        }
    }

    public void add(DataRadioStation station) {
        synchronized (lock) {
            contents.add(station);
        }
    }

    public void addFirst(DataRadioStation station) {
        synchronized (lock) {
            contents.add(0, station);
        }
    }

    public void addAll(List<DataRadioStation> stations) {
        if (stations == null) {
            return;
        }
        synchronized (lock) {
            contents.addAll(stations);
        }
    }

    /**
     * Puts a new list in place of the old one.
     *
     * @param stations the new list, may be null.
     * @return the list that was there before, never null.
     */
    public List<DataRadioStation> replaceAll(List<DataRadioStation> stations) {
        synchronized (lock) {
            final List<DataRadioStation> old = contents;
            contents = new ArrayList<>();
            if (stations != null) {
                contents.addAll(stations);
            }
            return old;
        }
    }

    /**
     * Replaces the stations of the new list that are already in the list.
     *
     * @param stations the stations with their new state, may be null.
     */
    public void replaceMatching(List<DataRadioStation> stations) {
        if (stations == null) {
            return;
        }
        synchronized (lock) {
            for (DataRadioStation stationNew : stations) {
                if (stationNew == null || stationNew.StationUuid == null) {
                    continue;
                }
                for (int i = 0; i < contents.size(); i++) {
                    final DataRadioStation station = contents.get(i);
                    if (station != null && stationNew.StationUuid.equals(station.StationUuid)) {
                        contents.set(i, stationNew);
                        break;
                    }
                }
            }
        }
    }

    /**
     * Removes the station with this identifier.
     *
     * @param uuid the identifier of the station.
     * @return the place the station had, or -1 when the list does not hold it.
     */
    public int removeById(String uuid) {
        synchronized (lock) {
            for (int i = 0; i < contents.size(); i++) {
                final DataRadioStation station = contents.get(i);
                if (station != null && station.StationUuid.equals(uuid)) {
                    contents.remove(i);
                    return i;
                }
            }
        }
        return -1;
    }

    /**
     * Removes the first station of the list that is equal to this one.
     *
     * @param station the station to remove.
     * @return whether the list held it.
     */
    public boolean removeEqual(DataRadioStation station) {
        synchronized (lock) {
            return contents.remove(station);
        }
    }

    /**
     * Puts a station at a place of the list.
     *
     * <p>A place that is behind the end of the list is the end of the list.</p>
     */
    public void insert(int pos, DataRadioStation station) {
        synchronized (lock) {
            contents.add(Math.min(pos, contents.size()), station);
        }
    }

    /**
     * Moves a station of the list to another place, without telling anybody.
     */
    public void moveWithoutNotify(int fromPos, int toPos) {
        synchronized (lock) {
            Collections.rotate(contents.subList(Math.min(fromPos, toPos), Math.max(fromPos, toPos) + 1),
                    Integer.signum(fromPos - toPos));
        }
    }

    /**
     * Empties the list.
     *
     * @return the list that was there before, never null.
     */
    public List<DataRadioStation> clear() {
        synchronized (lock) {
            final List<DataRadioStation> old = contents;
            contents = new ArrayList<>();
            return old;
        }
    }

    /**
     * Keeps only the first stations of the list.
     *
     * <p>The list that is kept is a list of its own and not a view of the old
     * one. A view would still be changed by the next station that is added,
     * and the list of the history would grow past the size it is meant to
     * have.</p>
     *
     * @param count the number of stations that are kept.
     */
    public void keepFirst(int count) {
        synchronized (lock) {
            if (contents.size() > count) {
                contents = new ArrayList<>(contents.subList(0, count));
            }
        }
    }

    /**
     * Removes the stations of the list that are in the given collection.
     */
    public void removeAll(Collection<DataRadioStation> stations) {
        if (stations == null || stations.isEmpty()) {
            return;
        }
        synchronized (lock) {
            contents.removeAll(stations);
        }
    }
}
