package net.programmierecke.radiodroid2.station;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The list of the stations of a manager, and the lock that guards it.
 *
 * <p>The list belongs to the owner, and a screen never sees the list itself:
 * it gets a copy that cannot change behind the back of a recycler. The list is
 * changed from more than one thread, so every change happens under the lock of
 * the owner, and every copy is taken under the same lock.</p>
 */
class StationListOwnerTest {

    private static DataRadioStation station(String uuid) {
        DataRadioStation station = new DataRadioStation();
        station.StationUuid = uuid;
        station.Name = "Station " + uuid;
        return station;
    }

    @Test
    void aNewOwnerHasNoStations() {
        final StationListOwner owner = new StationListOwner();

        assertEquals(0, owner.size());
        assertTrue(owner.isEmpty());
    }

    @Test
    void aStationIsFoundByItsIdentifier() {
        final StationListOwner owner = new StationListOwner();
        owner.add(station("one"));

        assertNotNull(owner.getById("one"));
        assertEquals("one", owner.getById("one").StationUuid);
        assertNull(owner.getById("two"));
        assertNull(owner.getById(null));
        assertTrue(owner.has("one"));
        assertFalse(owner.has("two"));
    }

    @Test
    void theCopyIsNotTheListItself() {
        final StationListOwner owner = new StationListOwner();
        owner.add(station("one"));

        final List<DataRadioStation> copy = owner.snapshot();
        assertEquals(1, copy.size());

        owner.add(station("two"));

        assertEquals(1, copy.size(), "the copy may not change with the list");
        assertEquals(2, owner.size());
    }

    @Test
    void theCopyMayNotBeChanged() {
        final StationListOwner owner = new StationListOwner();
        owner.add(station("one"));

        final List<DataRadioStation> copy = owner.unmodifiableSnapshot();
        try {
            copy.add(station("two"));
            throw new AssertionError("the copy may not be changed");
        } catch (UnsupportedOperationException expected) {
            // the copy is a copy and not the list of the manager
        }
    }

    @Test
    void theFirstAndTheLastStationAreFound() {
        final StationListOwner owner = new StationListOwner();
        assertNull(owner.getFirst());
        assertNull(owner.getLast());

        owner.add(station("one"));
        owner.add(station("two"));
        owner.add(station("three"));

        assertEquals("one", owner.getFirst().StationUuid);
        assertEquals("three", owner.getLast().StationUuid);
    }

    @Test
    void theNextAndThePreviousStationAreFound() {
        final StationListOwner owner = new StationListOwner();
        owner.add(station("one"));
        owner.add(station("two"));
        owner.add(station("three"));

        assertEquals("three", owner.getNextById("two").StationUuid);
        assertEquals("one", owner.getPreviousById("two").StationUuid);
        assertEquals("one", owner.getNextById("three").StationUuid,
                "after the last station comes the first one");
        assertEquals("three", owner.getPreviousById("one").StationUuid,
                "before the first station comes the last one");
    }

    @Test
    void aStationIsRemovedByItsIdentifier() {
        final StationListOwner owner = new StationListOwner();
        owner.add(station("one"));
        owner.add(station("two"));

        assertEquals(0, owner.removeById("one"));
        assertEquals(1, owner.size());
        assertEquals(-1, owner.removeById("one"), "a station that is not there cannot be removed twice");
    }

    @Test
    void aStationIsPutAtItsPlace() {
        final StationListOwner owner = new StationListOwner();
        owner.add(station("one"));
        owner.add(station("three"));

        owner.insert(1, station("two"));

        assertEquals("one", owner.getFirst().StationUuid);
        assertEquals("two", owner.getNextById("one").StationUuid);
        assertEquals("three", owner.getLast().StationUuid);
    }

    @Test
    void aPlaceBehindTheEndOfTheListIsTheEndOfTheList() {
        final StationListOwner owner = new StationListOwner();
        owner.add(station("one"));

        owner.insert(99, station("two"));

        assertEquals(2, owner.size());
        assertEquals("two", owner.getLast().StationUuid);
    }

    @Test
    void theListIsEmptiedAndTheOldListIsGivenBack() {
        final StationListOwner owner = new StationListOwner();
        owner.add(station("one"));

        final List<DataRadioStation> old = owner.clear();

        assertEquals(1, old.size());
        assertEquals(0, owner.size());
        assertTrue(owner.isEmpty());
    }

    @Test
    void theNewListReplacesTheOldOne() {
        final StationListOwner owner = new StationListOwner();
        owner.add(station("one"));

        final List<DataRadioStation> old = owner.replaceAll(Arrays.asList(station("two"), station("three")));

        assertEquals(1, old.size());
        assertEquals(2, owner.size());
        assertEquals("two", owner.getFirst().StationUuid);
    }

    @Test
    void theStationsOfTheNewListTakeThePlaceOfTheOldOnes() {
        final StationListOwner owner = new StationListOwner();
        owner.add(station("one"));
        owner.add(station("two"));

        final DataRadioStation changed = station("one");
        changed.Name = "Another name";
        owner.replaceMatching(Collections.singletonList(changed));

        assertEquals(2, owner.size());
        assertEquals("Another name", owner.getById("one").Name);
    }

    /**
     * The list of the history is cut to its size.
     *
     * <p>The list that is kept has to be a list of its own. A view of the old
     * list would still be changed by the next station that is added, and the
     * history would grow past the size it is meant to have.</p>
     */
    @Test
    void theKeptStationsAreAListOfTheirOwn() {
        final StationListOwner owner = new StationListOwner();
        owner.add(station("one"));
        owner.add(station("two"));
        owner.add(station("three"));

        owner.keepFirst(2);

        assertEquals(2, owner.size());
        assertEquals("one", owner.getFirst().StationUuid);
        assertEquals("two", owner.getLast().StationUuid);

        // The list that was kept is a list of its own: the stations that were
        // cut away are gone for good, and the next station that is added goes
        // in front of the ones that were kept.
        owner.addFirst(station("zero"));

        assertEquals(3, owner.size());
        assertEquals("zero", owner.getFirst().StationUuid);
        assertEquals("one", owner.getNextById("zero").StationUuid);
        assertEquals("two", owner.getLast().StationUuid);
        assertNull(owner.getById("three"), "the station that was cut away is gone");
    }

    @Test
    void aListThatIsNotLongerIsNotCut() {
        final StationListOwner owner = new StationListOwner();
        owner.add(station("one"));

        owner.keepFirst(5);

        assertEquals(1, owner.size());
    }

    @Test
    void theStationsAreMovedWithoutTellingAnybody() {
        final StationListOwner owner = new StationListOwner();
        owner.add(station("one"));
        owner.add(station("two"));
        owner.add(station("three"));

        owner.moveWithoutNotify(0, 2);

        assertEquals("two", owner.getFirst().StationUuid);
        assertEquals("three", owner.getNextById("two").StationUuid);
        assertEquals("one", owner.getLast().StationUuid);
    }

    /**
     * The list is changed from more than one thread.
     *
     * <p>The copy that a screen gets is taken under the same lock as the
     * change, so the copy is either the list as it was before the change or
     * the list as it is after it - never a mixture of both.</p>
     */
    @Test
    void aCopyThatIsTakenWhileTheListIsChangedIsNeverAMixture() throws Exception {
        final StationListOwner owner = new StationListOwner();
        for (int i = 0; i < 200; i++) {
            owner.add(station("station-" + i));
        }

        final int rounds = 400;
        final CountDownLatch started = new CountDownLatch(1);
        final CountDownLatch done = new CountDownLatch(1);
        final AtomicReference<String> failure = new AtomicReference<>();

        final Thread writer = new Thread(() -> {
            started.countDown();
            for (int i = 0; i < rounds; i++) {
                owner.clear();
                owner.addAll(Arrays.asList(station("a"), station("b"), station("c")));
            }
            done.countDown();
        });

        final Thread reader = new Thread(() -> {
            try {
                started.await(5, TimeUnit.SECONDS);
                for (int i = 0; i < rounds; i++) {
                    final List<DataRadioStation> copy = owner.snapshot();
                    final int size = copy.size();
                    if (size != 0 && size != 3) {
                        failure.set("a copy of the size " + size + " is a mixture");
                        return;
                    }
                    for (DataRadioStation station : copy) {
                        if (station == null) {
                            failure.set("a copy holds a station that is not there");
                            return;
                        }
                    }
                }
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        });

        writer.start();
        reader.start();
        writer.join(30000);
        reader.join(30000);

        assertNull(failure.get(), "a copy of the list has to be a list of its own");
    }

    /**
     * The copy of a list that is changed at the same time has no row that is
     * half old and half new.
     */
    @Test
    void aCopyHoldsOnlyStationsThatAreTheSameOnes() throws Exception {
        final StationListOwner owner = new StationListOwner();
        final int count = 50;
        for (int i = 0; i < count; i++) {
            owner.add(station("station-" + i));
        }

        final CountDownLatch started = new CountDownLatch(1);
        final AtomicReference<String> failure = new AtomicReference<>();

        final Thread writer = new Thread(() -> {
            started.countDown();
            for (int i = 0; i < count; i++) {
                owner.removeById("station-" + i);
                owner.add(station("station-" + i));
            }
        });

        final Thread reader = new Thread(() -> {
            try {
                started.await(5, TimeUnit.SECONDS);
                for (int i = 0; i < 2000; i++) {
                    for (DataRadioStation station : owner.snapshot()) {
                        if (station.StationUuid == null) {
                            failure.set("a copy holds a station without a name");
                            return;
                        }
                    }
                }
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        });

        writer.start();
        reader.start();
        writer.join(30000);
        reader.join(30000);

        assertNull(failure.get(), "a copy of the list has to hold whole stations");
    }

    @Test
    void theStationsAreRemovedInOneGo() {
        final StationListOwner owner = new StationListOwner();
        final DataRadioStation one = station("one");
        final DataRadioStation two = station("two");
        owner.add(one);
        owner.add(two);

        owner.removeAll(new ArrayList<>(Collections.singletonList(one)));

        assertEquals(1, owner.size());
        assertEquals("two", owner.getFirst().StationUuid);
    }
}
