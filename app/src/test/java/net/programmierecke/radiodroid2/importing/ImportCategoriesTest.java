package net.programmierecke.radiodroid2.importing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The categories of an import.
 *
 * <p>The categories of a playlist become the folders of the import, so that
 * the stations of an import can be browsed the way the playlist groups them
 * and do not all lie in one pile - and never in the favourites of the
 * user.</p>
 */
class ImportCategoriesTest {

    @Test
    void aStationWithoutAGroupHasNoCategory() {
        assertEquals("", ImportCategories.categoryName(null));
        assertEquals("", ImportCategories.categoryName(""));
        assertEquals("", ImportCategories.categoryName("   "));
    }

    @Test
    void theNameOfTheCategoryIsTheNameOfTheGroup() {
        assertEquals("Top Vote", ImportCategories.categoryName("Top Vote"));
        assertEquals("Changed Lately", ImportCategories.categoryName("Changed Lately"));
    }

    @Test
    void theSpacesAroundTheGroupAreNotPartOfItsName() {
        assertEquals("Top Vote", ImportCategories.categoryName("  Top Vote  "));
        assertEquals("Top Vote", ImportCategories.categoryName("Top\tVote"));
        assertEquals("Top Vote", ImportCategories.categoryName("Top \n Vote"));
    }

    @Test
    void aVeryLongNameIsCutOff() {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < 500; i++) {
            builder.append('x');
        }

        String name = ImportCategories.categoryName(builder.toString());

        assertEquals(ImportCategories.MAX_NAME_LENGTH, name.length());
    }

    @Test
    void theSameCategoryAlwaysHasTheSameFolder() {
        String one = ImportCategories.categoryFolderId("imported-playlists:abc", "Top Vote");
        String other = ImportCategories.categoryFolderId("imported-playlists:abc", "Top Vote");

        assertEquals(one, other);
    }

    @Test
    void twoCategoriesHaveTwoFolders() {
        String one = ImportCategories.categoryFolderId("imported-playlists:abc", "Top Vote");
        String other = ImportCategories.categoryFolderId("imported-playlists:abc", "Changed Lately");

        assertNotEquals(one, other);
    }

    @Test
    void theCategoriesOfTwoSourcesStayApart() {
        String one = ImportCategories.categoryFolderId("imported-playlists:abc", "Top Vote");
        String other = ImportCategories.categoryFolderId("imported-playlists:xyz", "Top Vote");

        assertNotEquals(one, other);
    }

    @Test
    void theFolderOfACategoryLivesUnderTheFolderOfTheSource() {
        String folderId = ImportCategories.categoryFolderId("imported-playlists:abc", "Top Vote");

        assertTrue(folderId.startsWith("imported-playlists:abc"));
    }

    @Test
    void theFoldersOfTheImportAreRecognised() {
        String source = "imported-playlists:abc";

        assertTrue(ImportCategories.isFolderOfSource(source, source));
        assertTrue(ImportCategories.isFolderOfSource(
                ImportCategories.categoryFolderId(source, "Top Vote"), source));
    }

    @Test
    void aFolderOfTheUserIsNotAFolderOfTheImport() {
        String source = "imported-playlists:abc";

        assertFalse(ImportCategories.isFolderOfSource(null, source));
        assertFalse(ImportCategories.isFolderOfSource("my-own-folder", source));
        assertFalse(ImportCategories.isFolderOfSource("imported-playlists:other", source));
    }
}
