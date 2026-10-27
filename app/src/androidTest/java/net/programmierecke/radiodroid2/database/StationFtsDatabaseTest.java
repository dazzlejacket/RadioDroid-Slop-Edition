package net.programmierecke.radiodroid2.database;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.database.Cursor;

import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import net.programmierecke.radiodroid2.database.station.BindArgumentQuery;
import net.programmierecke.radiodroid2.database.station.StationEntity;
import net.programmierecke.radiodroid2.database.station.StationFts;
import net.programmierecke.radiodroid2.database.station.StationQueryBuilder;
import net.programmierecke.radiodroid2.database.station.StationSort;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.List;

/**
 * The full text index in the database of the app.
 *
 * <p>This is a device test, because the full text index needs a real SQLite
 * with its FTS4 module. It opens the database the same way the app does -
 * with the callback and the migrations of the app - and checks that the
 * index is there and that the search finds the stations.</p>
 */
@RunWith(AndroidJUnit4.class)
public class StationFtsDatabaseTest {

    private static final String TEST_DATABASE = "station_fts_test.db";

    private Context context;
    private RadioDroidDatabase database;

    @Before
    public void setUp() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        context.deleteDatabase(TEST_DATABASE);
        database = RadioDroidDatabase.builder(context, TEST_DATABASE)
                .allowMainThreadQueries()
                .build();
    }

    @After
    public void tearDown() {
        if (database != null) {
            database.close();
        }
        context.deleteDatabase(TEST_DATABASE);
    }

    /**
     * A fresh database has the full text index. It is a virtual table, and it
     * must not have an index of its own - SQLite refuses that with "virtual
     * tables may not be indexed".
     */
    @Test
    public void aFreshDatabaseHasTheFullTextIndex() {
        assertEquals(0, database.stationDao().count());

        SupportSQLiteDatabase db = database.getOpenHelper().getWritableDatabase();

        assertTrue(tableExists(db, StationFts.TABLE));
        assertNotNull(db.query("SELECT rowid FROM " + StationFts.TABLE + " LIMIT 1"));
    }

    /** A station that is in the index is found by the search. */
    @Test
    public void aStationIsFoundByTheSearch() {
        insertStation("uuid-1", "BBC Radio 4", "classical,drama", "United Kingdom", "english");
        rebuildIndex();

        assertEquals(1, search("Radio 4").size());
        assertEquals("BBC Radio 4", search("Radio 4").get(0).name);
    }

    /**
     * A search with more than one word has to find the station as well.
     * FTS4 has no AND operator - two terms that stand next to each other are
     * matched together.
     */
    @Test
    public void aSearchWithMoreThanOneWordFindsTheStation() {
        insertStation("uuid-1", "BBC Radio 4", "classical,drama", "United Kingdom", "english");
        rebuildIndex();

        assertEquals(1, search("BBC Radio").size());
        assertEquals(1, search("Radio english").size());
        assertEquals(0, search("BBC Nothing").size());
    }

    /** A station that was changed is found by its new name only. */
    @Test
    public void anUpdatedStationIsFoundByItsNewNameOnly() {
        StationEntity station = insertStation("uuid-1", "BBC Radio 4", "classical", "United Kingdom", "english");
        rebuildIndex();

        station.name = "BBC Radio 3";
        database.stationDao().update(station);
        rebuildIndex();

        assertEquals(1, search("Radio 3").size());
        assertEquals(0, search("Radio 4").size());
    }

    /** A station that was deleted is not found any more. */
    @Test
    public void aDeletedStationIsNotFoundAnyMore() {
        StationEntity station = insertStation("uuid-1", "BBC Radio 4", "classical", "United Kingdom", "english");
        rebuildIndex();

        database.stationDao().delete(station);
        rebuildIndex();

        assertEquals(0, search("Radio 4").size());
    }

    /**
     * A database whose full text index was lost is repaired when it is
     * opened, so that the search finds the stations again.
     */
    @Test
    public void aDatabaseWithoutTheFullTextIndexIsRepairedWhenItIsOpened() {
        insertStation("uuid-1", "BBC Radio 4", "classical", "United Kingdom", "english");
        rebuildIndex();
        assertEquals(1, search("Radio 4").size());

        // The index is dropped, the way a start that was interrupted leaves it.
        SupportSQLiteDatabase db = database.getOpenHelper().getWritableDatabase();
        db.execSQL("DROP TABLE IF EXISTS " + StationFts.TABLE);
        database.close();

        database = RadioDroidDatabase.builder(context, TEST_DATABASE)
                .allowMainThreadQueries()
                .build();

        assertTrue(tableExists(database.getOpenHelper().getWritableDatabase(), StationFts.TABLE));
        assertEquals(1, search("Radio 4").size());
    }

    private StationEntity insertStation(String uuid, String name, String tags, String country, String language) {
        StationEntity station = new StationEntity();
        station.stationUuid = uuid;
        station.name = name;
        station.tags = tags;
        station.country = country;
        station.language = language;
        station.id = database.stationDao().insert(station);
        assertTrue("The fixture must retain its generated key for update/delete", station.id > 0);
        return station;
    }

    /** Fills the full text index from the station table, like the app does. */
    private void rebuildIndex() {
        SupportSQLiteDatabase db = database.getOpenHelper().getWritableDatabase();
        db.execSQL(StationFts.DELETE_ALL);
        db.execSQL(StationFts.INSERT_ALL);
    }

    private List<StationEntity> search(String term) {
        String match = StationQueryBuilder.buildMatchExpression(term);
        String sql = StationQueryBuilder.buildSearchQuery(StationSort.NAME, 25);
        return database.stationDao().search(new BindArgumentQuery(sql, new Object[]{match}));
    }

    private boolean tableExists(SupportSQLiteDatabase db, String name) {
        Cursor cursor = db.query("SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ?",
                new Object[]{name});
        try {
            return cursor.moveToFirst();
        } finally {
            cursor.close();
        }
    }
}
