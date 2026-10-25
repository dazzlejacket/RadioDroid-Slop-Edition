package net.programmierecke.radiodroid2.importing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The folders of the imported playlists.
 *
 * <p>The id of the folder of a source has to be the same every time, so that
 * a playlist that is imported again goes into the folder that it already
 * has.</p>
 */
class ImportSourceTest {

    @Test
    void theSameSourceAlwaysHasTheSameFolder() {
        ImportSource one = ImportSource.ofUrl("https://example.com/lists/main.m3u");
        ImportSource other = ImportSource.ofUrl("https://example.com/lists/main.m3u");

        assertEquals(one.getFolderId(), other.getFolderId());
        assertEquals(one.getKey(), other.getKey());
    }

    @Test
    void differentSourcesHaveDifferentFolders() {
        ImportSource one = ImportSource.ofUrl("https://example.com/lists/main.m3u");
        ImportSource other = ImportSource.ofUrl("https://example.com/lists/other.m3u");

        assertNotEquals(one.getFolderId(), other.getFolderId());
    }

    @Test
    void aFileAndAPageAreDifferentSources() {
        ImportSource file = ImportSource.ofFile("content://downloads/document/primary%3AMusic%2Fsirius.m3u");
        ImportSource page = ImportSource.ofUrl("https://example.com/sirius.m3u");

        assertNotEquals(file.getFolderId(), page.getFolderId());
    }

    @Test
    void theFoldersLiveUnderTheFolderOfTheImportedPlaylists() {
        ImportSource source = ImportSource.ofUrl("https://example.com/lists/main.m3u");

        assertEquals(ImportSource.ROOT_FOLDER_ID, source.getRootFolderId());
        assertTrue(source.getFolderId().startsWith(ImportSource.ROOT_FOLDER_ID));
    }

    @Test
    void theNameOfAFileIsTheNameOfItsFolder() {
        ImportSource source = ImportSource.ofFile("content://downloads/document/primary%3AMusic%2Fsirius.m3u");

        assertEquals("sirius.m3u", source.getName());
    }

    @Test
    void theNameOfAPageIsTheNameOfTheServerAndThePath() {
        ImportSource source = ImportSource.ofUrl("https://example.com/lists/main.m3u");

        assertEquals("example.com/lists/main.m3u", source.getName());
    }

    @Test
    void theNameOfAnXtreamServerIsTheNameOfTheServer() {
        ImportSource source = ImportSource.ofXtream("http://provider.example.com:8080", "user");

        assertEquals("provider.example.com", source.getName());
    }

    @Test
    void twoAccountsOfTheSameServerHaveDifferentFolders() {
        ImportSource one = ImportSource.ofXtream("http://provider.example.com", "user-one");
        ImportSource other = ImportSource.ofXtream("http://provider.example.com", "user-two");

        assertNotEquals(one.getFolderId(), other.getFolderId());
    }

    @Test
    void theSameAccountOfTheSameServerAlwaysHasTheSameFolder() {
        ImportSource one = ImportSource.ofXtream("http://provider.example.com", "user");
        ImportSource other = ImportSource.ofXtream("http://provider.example.com", "user");

        assertEquals(one.getFolderId(), other.getFolderId());
    }
}
