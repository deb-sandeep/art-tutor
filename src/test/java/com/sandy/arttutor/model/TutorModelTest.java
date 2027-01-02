package com.sandy.arttutor.model;

import com.sandy.arttutor.core.Tutorial ;
import com.sandy.arttutor.core.Tutorial.Picture ;
import com.sandy.arttutor.io.BookmarkFile ;
import com.sandy.arttutor.io.GroupsFile ;
import com.sandy.arttutor.io.PaintingsFile ;
import com.sandy.arttutor.io.Stages ;
import com.sandy.arttutor.io.TutorialFile ;
import com.sandy.arttutor.io.Workspace.Entry ;
import com.sandy.arttutor.io.Workspace.State ;
import org.junit.Before ;
import org.junit.Test ;

import java.io.File ;
import java.util.List ;
import java.util.Set ;

import static org.junit.Assert.* ;

public class TutorModelTest {

    private final TutorModel m = new TutorModel() ;

    @Before
    public void open() {
        m.open( entry( new Picture( "f.png", 9, null ) ) ) ;
    }

    private static Entry entry( Picture fin ) {
        Tutorial t = new Tutorial( "T", null, new Picture( "o.png", 0, null ), fin,
                List.of( new Picture( "1.png", 1, null ), new Picture( "2.png", 2, null ), new Picture( "3.png", 3, null ) ) ) ;
        return new Entry( new File( "/t" ), State.READY, "T", t, null ) ;
    }

    @Test
    public void movesWithinTheStages() {
        m.previous() ;
        assertEquals( 0, m.getStage() ) ;
        assertFalse( m.canGoBack() ) ;
        m.next() ; m.next() ; m.next() ;
        assertEquals( 2, m.getStage() ) ;
        assertFalse( m.canGoForward() ) ;
        m.first() ;
        assertEquals( new File( "/t/1.png" ), m.displayedFile().get() ) ;
    }

    @Test
    public void originalAndFinalComeAndGo() {
        m.next() ;
        m.show( Shown.REFERENCE ) ;
        assertEquals( new File( "/t/o.png" ), m.displayedFile().get() ) ;
        m.show( Shown.FINAL ) ;
        assertEquals( Shown.FINAL, m.getShown() ) ;
        m.show( Shown.FINAL ) ;
        assertEquals( Shown.STAGE, m.getShown() ) ;
        assertEquals( 1, m.getStage() ) ;
        m.show( Shown.REFERENCE ) ;
        m.next() ;
        assertEquals( "back to the same stage", 1, m.getStage() ) ;
        m.open( entry( null ) ) ;
        m.show( Shown.FINAL ) ;
        assertEquals( "there is none", Shown.STAGE, m.getShown() ) ;
    }

    @Test
    public void playing() {
        m.togglePlay() ;
        assertTrue( m.isPlaying() ) ;
        m.next() ;
        assertTrue( m.isPlaying() ) ;
        m.show( Shown.FINAL ) ;
        assertFalse( "pauses for the final painting", m.isPlaying() ) ;
        m.togglePlay() ;
        assertEquals( 1, m.getStage() ) ;
        assertTrue( m.isPlaying() ) ;
        m.next() ;
        assertFalse( "stops at the end", m.isPlaying() ) ;
        m.togglePlay() ;
        assertEquals( "starts over", 0, m.getStage() ) ;
        assertTrue( m.isPlaying() ) ;
    }

    @Test
    public void speeds() {
        assertEquals( 1.5, m.getSecondsPerPicture(), 0 ) ;
        m.faster() ; m.faster() ;
        assertEquals( 0.75, m.getSecondsPerPicture(), 0 ) ;
        for( int i = 0; i < 20; i++ ) m.faster() ;
        assertEquals( 0.25, m.getSecondsPerPicture(), 0 ) ;
        assertFalse( m.canSpeed() ) ;
        for( int i = 0; i < 20; i++ ) m.slower() ;
        assertEquals( 5, m.getSecondsPerPicture(), 0 ) ;
    }

    @Test
    public void smallWindows() {
        assertTrue( m.getPins().isEmpty() ) ;
        m.setPinShowing( true ) ;
        assertEquals( "the final painting to begin with", List.of( new File( "/t/f.png" ) ), pinned() ) ;
        m.pin( new Pin( Shown.STAGE, 1 ) ) ;
        m.pin( new Pin( Shown.STAGE, 1 ) ) ;
        m.pin( new Pin( Shown.STAGE, 99 ) ) ;
        m.next() ;
        assertEquals( "they stay while the stages change", List.of( new File( "/t/f.png" ), new File( "/t/2.png" ), new File( "/t/2.png" ) ), pinned() ) ;
        List<Integer> ids = List.copyOf( m.getPins().keySet() ) ;
        m.setPin( ids.get( 1 ), new Pin( Shown.REFERENCE, 0 ) ) ;
        assertEquals( "only that one", List.of( new File( "/t/f.png" ), new File( "/t/o.png" ), new File( "/t/2.png" ) ), pinned() ) ;
        m.unpin( ids.get( 0 ) ) ;
        List<Pin> left = Pin.parseAll( Pin.toText( m.getPins().values() ) ) ;
        assertEquals( List.of( new Pin( Shown.REFERENCE, 0 ), new Pin( Shown.STAGE, 1 ) ), left ) ;
        m.unpin( ids.get( 1 ) ) ;
        m.unpin( ids.get( 2 ) ) ;
        assertFalse( "the last one closed", m.isPinShowing() ) ;
        m.open( entry( null ), 2, List.of( Pin.FINAL, new Pin( Shown.STAGE, 0 ) ) ) ;
        assertEquals( "it has no final painting", List.of( new File( "/t/1.png" ) ), pinned() ) ;
        m.open( entry( null ), 0, Pin.parseAll( "nonsense;" ) ) ;
        m.setPinShowing( true ) ;
        assertEquals( "the last stage instead", List.of( new File( "/t/3.png" ) ), pinned() ) ;
    }

    @Test
    public void aWindowFollowsTheStage() {
        m.pin( Pin.FOLLOWING ) ;
        m.showStage( 2 ) ;
        assertEquals( List.of( new File( "/t/3.png" ) ), pinned() ) ;
        m.showStage( 0 ) ;
        assertEquals( List.of( new File( "/t/1.png" ) ), pinned() ) ;
        assertEquals( List.of( Pin.FOLLOWING ), Pin.parseAll( Pin.toText( m.getPins().values() ) ) ) ;
    }

    private List<File> pinned() {
        return m.getPins().values().stream().map( p -> m.file( p ).get() ).toList() ;
    }

    @Test
    public void bookmarks() {
        m.toggleBookmark( 0 ) ;
        m.toggleBookmark( 2 ) ;
        m.setListing( Listing.ONLY_BOOKMARKS ) ;
        assertEquals( List.of( 0, 2 ), m.getListed() ) ;
        m.next() ;
        assertEquals( "passes over the rest", 2, m.getStage() ) ;
        assertFalse( m.canGoForward() ) ;
        m.togglePlay() ;
        assertEquals( "starts over", 0, m.getStage() ) ;
        m.next() ;
        assertFalse( "stops at the last bookmark", m.isPlaying() ) ;
        m.showStage( 1 ) ;
        m.previous() ;
        assertEquals( "from one that isn't listed", 0, m.getStage() ) ;
        m.toggleBookmark( 0 ) ;
        assertFalse( "one alone can't be played", m.canPlay() ) ;
        m.toggleBookmark( 2 ) ;
        assertEquals( Listing.ALL, m.getListing() ) ;
        m.toggleBookmark( 1 ) ;
        assertEquals( "all are listed again", 3, m.getListed().size() ) ;
    }

    @Test
    public void bookmarkingSeveralAtOnce() {
        m.toggleBookmark( 0 ) ;
        m.bookmark( List.of( 1 ), false ) ;
        assertEquals( List.of( 0, 1 ), m.getBookmarks() ) ;
        m.bookmark( List.of( 2 ), true ) ;
        assertEquals( List.of( 2 ), m.getBookmarks() ) ;
    }

    @Test
    public void bookmarksAreKeptWithTheTutorial() throws Exception {
        File dir = java.nio.file.Files.createTempDirectory( "marks" ).toFile() ;
        assertEquals( Set.of(), BookmarkFile.read( dir ) ) ;
        BookmarkFile.write( dir, Set.of( "3.png", "gone.png" ) ) ;
        Entry e = entry( null ) ;
        m.setListing( Listing.ONLY_BOOKMARKS ) ;
        m.open( new Entry( dir, e.state(), e.title(), e.tutorial(), null ) ) ;
        assertEquals( List.of( 2 ), m.getBookmarks() ) ;
        File f = new File( dir, BookmarkFile.NAME ), bak = new File( dir, BookmarkFile.NAME + ".bak" ) ;
        java.nio.file.Files.writeString( f.toPath(), "{ broken" ) ;
        m.open( new Entry( dir, e.state(), e.title(), e.tutorial(), null ) ) ;
        assertEquals( List.of(), m.getBookmarks() ) ;
        BookmarkFile.write( dir, Set.of( "1.png" ) ) ;
        assertEquals( Set.of( "1.png" ), BookmarkFile.read( dir ) ) ;
        assertEquals( "{ broken", java.nio.file.Files.readString( bak.toPath() ) ) ;
        assertTrue( f.delete() && bak.delete() && dir.delete() ) ;
    }

    @Test
    public void hidingBookmarks() {
        m.toggleBookmark( 1 ) ;
        m.setListing( Listing.WITHOUT_BOOKMARKS ) ;
        assertEquals( List.of( 0, 2 ), m.getListed() ) ;
        m.next() ;
        assertEquals( 2, m.getStage() ) ;
        m.toggleBookmark( 0 ) ;
        m.toggleBookmark( 2 ) ;
        assertEquals( "never an empty list", 3, m.getListed().size() ) ;
    }

    @Test
    public void removingStages() throws Exception {
        java.nio.file.Path dir = java.nio.file.Files.createTempDirectory( "stages" ) ;
        Tutorial t = entry( new Picture( "2.png", 9, null ) ).tutorial() ;
        TutorialFile.write( dir.toFile(), t ) ;
        for( int i = 1; i <= 3; i++ ) java.nio.file.Files.writeString( dir.resolve( i + ".png" ), "x" ) ;
        m.open( new Entry( dir.toFile(), State.READY, "T", t, null ) ) ;
        m.showStage( 1 ) ;
        m.toggleBookmark( 1 ) ;
        m.toggleBookmark( 2 ) ;
        m.setListing( Listing.ONLY_BOOKMARKS ) ;
        for( int i = 0; i < 3; i++ ) m.pin( new Pin( Shown.STAGE, i ) ) ;
        m.pin( Pin.FOLLOWING ) ;
        List<String> gone = new java.util.ArrayList<>() ;
        Stages.Removed r = Stages.remove( dir.toFile(), Set.of( "1.png" ), f -> gone.add( f.getName() ) ) ;
        m.stagesRemoved( r.tutorial() ) ;
        assertEquals( List.of( "1.png" ), gone ) ;
        assertEquals( "the same picture on display", new File( dir.toFile(), "2.png" ), m.displayedFile().get() ) ;
        assertEquals( List.of( new Pin( Shown.STAGE, 0 ), new Pin( Shown.STAGE, 1 ), Pin.FOLLOWING ), List.copyOf( m.getPins().values() ) ) ;
        assertEquals( List.of( 0, 1 ), m.getBookmarks() ) ;
        r = Stages.remove( dir.toFile(), Set.of( "2.png" ), f -> gone.add( f.getName() ) ) ;
        m.stagesRemoved( r.tutorial() ) ;
        assertEquals( "the final painting uses that file", List.of( "1.png" ), gone ) ;
        assertEquals( "the next one", new File( dir.toFile(), "3.png" ), m.displayedFile().get() ) ;
        assertEquals( Set.of( "3.png" ), m.getBookmarkedImages() ) ;
        assertThrows( java.io.IOException.class, () -> Stages.remove( dir.toFile(), Set.of( "3.png" ), f -> gone.add( "all" ) ) ) ;
        assertEquals( r.tutorial(), TutorialFile.read( dir.toFile() ) ) ;
        assertEquals( 1, gone.size() ) ;
        for( File f : dir.toFile().listFiles() ) assertTrue( f.delete() ) ;
        assertTrue( dir.toFile().delete() ) ;
    }

    private List<String> paintings() {
        return m.getPaintings().stream().map( p -> p.title() + ( m.isPaintingVisible( p ) ? "" : " hidden" ) ).toList() ;
    }

    @Test
    public void paintingsAreAddedHiddenAndRemoved() {
        assertEquals( List.of( "Original", "Final painting" ), paintings() ) ;
        m.addPainting( 2 ) ;
        m.addPainting( 1 ) ;
        m.addPainting( 1 ) ;
        m.setSketch( 0 ) ;
        assertEquals( List.of( "Original", "Sketch", "Final painting", "0:02", "0:03" ), paintings() ) ;
        m.setPaintingVisible( m.getPaintings().get( 0 ), false ) ;
        m.setPaintingVisible( m.paintingOf( 2 ).get(), false ) ;
        assertEquals( List.of( "Original hidden", "Sketch", "Final painting", "0:02", "0:03 hidden" ), paintings() ) ;
        m.setSketch( 1 ) ;
        assertEquals( "one sketch, listed once", List.of( "Original hidden", "Sketch", "Final painting", "0:03 hidden" ), paintings() ) ;
        m.removePainting( 2 ) ;
        m.addPainting( 2 ) ;
        assertTrue( "added again, it is seen", m.isPaintingVisible( m.paintingOf( 2 ).get() ) ) ;
        m.setSketch( -1 ) ;
        assertEquals( List.of( "Original hidden", "Final painting", "0:03" ), paintings() ) ;
    }

    @Test
    public void paintingThatIsAStageComesAndGoes() {
        m.setSketch( 0 ) ;
        m.showStage( 2 ) ;
        Painting sketch = m.paintingOf( 0 ).get() ;
        m.show( sketch ) ;
        assertEquals( 0, m.getStage() ) ;
        assertTrue( m.isOnDisplay( sketch ) ) ;
        m.show( sketch ) ;
        assertEquals( "back to where it was", 2, m.getStage() ) ;
        m.show( sketch ) ;
        m.next() ;
        m.previous() ;
        m.show( sketch ) ;
        assertEquals( "moved on since: nowhere to go back to", 0, m.getStage() ) ;
    }

    @Test
    public void paintingsAreKeptAndFollowRemovedStages() throws Exception {
        java.nio.file.Path dir = java.nio.file.Files.createTempDirectory( "paintings" ) ;
        Tutorial t = entry( null ).tutorial() ;
        TutorialFile.write( dir.toFile(), t ) ;
        m.open( new Entry( dir.toFile(), State.READY, "T", t, null ) ) ;
        PaintingsFile.write( dir.toFile(), m.getPaintingsChoice() ) ;
        assertFalse( "nothing to say", new File( dir.toFile(), PaintingsFile.NAME ).exists() ) ;
        m.setSketch( 0 ) ;
        m.addPainting( 2 ) ;
        m.setPaintingVisible( m.paintingOf( 2 ).get(), false ) ;
        m.movePainting( m.paintingOf( 2 ).get(), m.getPaintings().get( 0 ), false ) ;
        PaintingsFile.write( dir.toFile(), m.getPaintingsChoice() ) ;
        m.open( null ) ;
        assertEquals( List.of(), m.getPaintings() ) ;
        m.open( new Entry( dir.toFile(), State.READY, "T", t, null ) ) ;
        assertEquals( List.of( "0:03 hidden", "Original", "Sketch" ), paintings() ) ;
        m.stagesRemoved( Stages.remove( dir.toFile(), Set.of( "1.png" ), f -> true ).tutorial() ) ;
        assertEquals( List.of( "0:03 hidden", "Original" ), paintings() ) ;
        assertEquals( 1, m.getPaintings().get( 0 ).stage() ) ;
        for( File f : dir.toFile().listFiles() ) assertTrue( f.delete() ) ;
        assertTrue( dir.toFile().delete() ) ;
    }

    @Test
    public void paintingsCanBeArranged() {
        m.addPainting( 1 ) ;
        assertFalse( m.isPaintingsArranged() ) ;
        m.movePainting( m.getPaintings().get( 2 ), m.getPaintings().get( 0 ), false ) ;
        assertEquals( List.of( "0:02", "Original", "Final painting" ), paintings() ) ;
        m.movePainting( m.getPaintings().get( 0 ), m.getPaintings().get( 1 ), true ) ;
        assertEquals( List.of( "Original", "0:02", "Final painting" ), paintings() ) ;
        m.addPainting( 0 ) ;
        assertEquals( "a new one comes last", List.of( "Original", "0:02", "Final painting", "0:01" ), paintings() ) ;
        m.setSketch( 1 ) ;
        assertEquals( "it keeps its place", List.of( "Original", "Sketch", "Final painting", "0:01" ), paintings() ) ;
        m.resetPaintingsOrder() ;
        assertEquals( List.of( "Original", "Sketch", "Final painting", "0:01" ), paintings() ) ;
        assertFalse( m.isPaintingsArranged() ) ;
    }

    @Test
    public void groupsFilterTheStages() {
        m.moveToGroup( List.of( 2 ), "Sea" ) ;
        m.moveToGroup( List.of( 0, 1 ), " Sky " ) ;
        assertEquals( "by first stage", List.of( "Sky", "Sea" ), m.getGroups() ) ;
        m.showStage( 2 ) ;
        m.showGroups( List.of( "Sky" ) ) ;
        assertEquals( List.of( 0, 1 ), m.getListed() ) ;
        assertEquals( "goes to the group", 0, m.getStage() ) ;
        m.next() ;
        assertFalse( m.canGoForward() ) ;
        m.moveToGroup( List.of( 0 ), "sea" ) ;
        assertEquals( "the same group", "Sea", m.groupOf( 0 ) ) ;
        assertEquals( List.of( 1 ), m.getListed() ) ;
        m.moveToGroup( List.of( 1 ), null ) ;
        assertEquals( "nothing left to list", Set.of(), m.getShownGroups() ) ;
        assertEquals( "an empty group stays", List.of( "Sea", "Sky" ), m.getGroups() ) ;
        m.showGroups( List.of( "Sky" ) ) ;
        assertEquals( Set.of(), m.getShownGroups() ) ;
        m.showGroups( List.of( "" ) ) ;
        assertEquals( List.of( 1 ), m.getListed() ) ;
    }

    @Test
    public void groupsAreRenamedAndDeleted() {
        m.moveToGroup( List.of( 0, 1 ), "Sky" ) ;
        m.moveToGroup( List.of( 2 ), "Sea" ) ;
        m.showGroups( List.of( "Sky" ) ) ;
        assertFalse( m.renameGroup( "Sky", "sea" ) ) ;
        assertFalse( m.renameGroup( "Sky", " " ) ) ;
        assertTrue( m.renameGroup( "Sky", "sky" ) ) ;
        assertTrue( m.renameGroup( "sky", "Clouds" ) ) ;
        assertEquals( Set.of( "Clouds" ), m.getShownGroups() ) ;
        assertEquals( List.of( 0, 1 ), m.getListed() ) ;
        m.deleteGroup( "Clouds" ) ;
        assertEquals( List.of( "Sea" ), m.getGroups() ) ;
        assertEquals( List.of( 0, 1, 2 ), m.getListed() ) ;
        assertEquals( 2, m.groupSize( "" ) ) ;
    }

    @Test
    public void bookmarksWithinAGroup() {
        m.moveToGroup( List.of( 0, 1 ), "Sky" ) ;
        m.bookmark( List.of( 1, 2 ), false ) ;
        m.setListing( Listing.ONLY_BOOKMARKS ) ;
        m.showGroups( List.of( "Sky" ) ) ;
        assertEquals( List.of( 1 ), m.getListed() ) ;
        assertEquals( "deleting them keeps to the group", List.of( 1 ), m.getBookmarksInGroup() ) ;
        m.toggleBookmark( 1 ) ;
        assertEquals( "never an empty list", List.of( 0, 1 ), m.getListed() ) ;
        m.showGroups( List.of() ) ;
        assertEquals( List.of( 2 ), m.getListed() ) ;
    }

    @Test
    public void groupsAreKeptAndFollowRemovedStages() throws Exception {
        java.nio.file.Path dir = java.nio.file.Files.createTempDirectory( "groups" ) ;
        Tutorial t = entry( null ).tutorial() ;
        TutorialFile.write( dir.toFile(), t ) ;
        m.open( new Entry( dir.toFile(), State.READY, "T", t, null ) ) ;
        GroupsFile.write( dir.toFile(), m.getGroupsToSave() ) ;
        assertFalse( new File( dir.toFile(), GroupsFile.NAME ).exists() ) ;
        m.moveToGroup( List.of( 0 ), "Sky" ) ;
        m.moveToGroup( List.of( 1, 2 ), "Sea" ) ;
        m.setCollapsed( m.getBlocks().get( 0 ), true ) ;
        m.showGroups( List.of( "Sea" ) ) ;
        GroupsFile.write( dir.toFile(), m.getGroupsToSave() ) ;
        m.open( null ) ;
        assertEquals( List.of(), m.getGroups() ) ;
        m.open( new Entry( dir.toFile(), State.READY, "T", t, null ) ) ;
        assertEquals( Set.of( "Sea" ), m.getShownGroups() ) ;
        assertEquals( List.of( "1.png" ), m.getGroupsToSave().collapsed() ) ;
        assertEquals( List.of( 1, 2 ), m.getListed() ) ;
        m.stagesRemoved( Stages.remove( dir.toFile(), Set.of( "1.png" ), f -> true ).tutorial() ) ;
        assertEquals( List.of( 0, 1 ), m.getListed() ) ;
        assertEquals( 0, m.groupSize( "Sky" ) ) ;
        for( File f : dir.toFile().listFiles() ) assertTrue( f.delete() ) ;
        assertTrue( dir.toFile().delete() ) ;
    }

    private List<String> blocks() {
        return m.getBlocks().stream().map( b -> b.group() + b.stages() + ( m.isCollapsed( b ) ? "+" : "" ) ).toList() ;
    }

    @Test
    public void groupsNeverChangeTheOrder() {
        assertEquals( "no dividers without groups", List.of(), blocks() ) ;
        m.moveToGroup( List.of( 0, 2 ), "Sky" ) ;
        assertEquals( "come back to, it is there again", List.of( "Sky[0]", "[1]", "Sky[2]" ), blocks() ) ;
        m.next() ;
        assertEquals( 1, m.getStage() ) ;
        m.next() ;
        assertEquals( 2, m.getStage() ) ;
        m.showGroups( List.of( "Sky" ) ) ;
        assertEquals( "two parts, though what is between isn't listed", List.of( "Sky[0]", "Sky[2]" ), blocks() ) ;
        m.showGroups( List.of() ) ;
        m.moveToGroup( List.of( 1 ), "Sky" ) ;
        assertEquals( List.of( "Sky[0, 1, 2]" ), blocks() ) ;
    }

    @Test
    public void severalGroupsAreListed() {
        m.moveToGroup( List.of( 0 ), "Sky" ) ;
        m.moveToGroup( List.of( 2 ), "Sea" ) ;
        m.setGroupShown( "Sea", true ) ;
        assertEquals( List.of( 2 ), m.getListed() ) ;
        m.setGroupShown( "Sky", true ) ;
        assertEquals( "in the video's order, not as ticked", List.of( 0, 2 ), m.getListed() ) ;
        m.renameGroup( "Sea", "Waves" ) ;
        assertEquals( Set.of( "Sky", "Waves" ), m.getShownGroups() ) ;
        m.bookmark( List.of( 0, 1, 2 ), false ) ;
        assertEquals( List.of( 0, 2 ), m.getBookmarksInGroup() ) ;
        m.deleteGroup( "Waves" ) ;
        assertEquals( List.of( 0 ), m.getListed() ) ;
        m.setGroupShown( "Sky", false ) ;
        assertEquals( "none ticked is all", List.of( 0, 1, 2 ), m.getListed() ) ;
    }

    @Test
    public void blocksCollapseOneByOne() {
        m.moveToGroup( List.of( 0, 2 ), "Sky" ) ;
        m.setCollapsed( m.getBlocks().get( 0 ), true ) ;
        m.renameGroup( "Sky", "Clouds" ) ;
        assertEquals( List.of( "Clouds[0]+", "[1]", "Clouds[2]" ), blocks() ) ;
        assertEquals( "still gone through", List.of( 0, 1, 2 ), m.getListed() ) ;
        m.setAllCollapsed( true ) ;
        assertEquals( List.of( "Clouds[0]+", "[1]+", "Clouds[2]+" ), blocks() ) ;
        m.setAllCollapsed( false ) ;
        assertEquals( List.of(), m.getGroupsToSave().collapsed() ) ;
    }

    @Test
    public void readsGroupsFromBeforeTheyHadBlocks() throws Exception {
        java.nio.file.Path dir = java.nio.file.Files.createTempDirectory( "groups" ), f = dir.resolve( GroupsFile.NAME ) ;
        java.nio.file.Files.writeString( f, "{\"version\":1,\"shown\":\"Sky\",\"collapsed\":[\"Sky\",\"\"],\"groups\":[{\"name\":\"Sky\",\"stages\":[\"1.png\",\"3.png\"]}]}" ) ;
        m.open( new Entry( dir.toFile(), State.READY, "T", entry( null ).tutorial(), null ) ) ;
        assertEquals( Set.of( "Sky" ), m.getShownGroups() ) ;
        m.showGroups( List.of() ) ;
        assertEquals( List.of( "Sky[0]+", "[1]+", "Sky[2]+" ), blocks() ) ;
        java.nio.file.Files.delete( f ) ;
        java.nio.file.Files.delete( dir ) ;
    }
}
