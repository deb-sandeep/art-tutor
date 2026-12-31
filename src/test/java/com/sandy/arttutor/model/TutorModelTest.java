package com.sandy.arttutor.model;

import com.sandy.arttutor.core.Tutorial ;
import com.sandy.arttutor.core.Tutorial.Picture ;
import com.sandy.arttutor.io.Workspace.Entry ;
import com.sandy.arttutor.io.Workspace.State ;
import org.junit.Before ;
import org.junit.Test ;

import java.io.File ;
import java.util.List ;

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
        for( int i = 0; i < 20; i++ ) m.faster() ;
        assertEquals( 0.25, m.getSecondsPerPicture(), 0 ) ;
        assertFalse( m.canSpeed() ) ;
        for( int i = 0; i < 20; i++ ) m.slower() ;
        assertEquals( 5, m.getSecondsPerPicture(), 0 ) ;
    }

    @Test
    public void pinnedPicture() {
        assertEquals( "the final painting to begin with", new File( "/t/f.png" ), m.pinnedFile().get() ) ;
        assertFalse( m.isPinShowing() ) ;
        m.pin( new Pin( Shown.STAGE, 1 ) ) ;
        m.next() ;
        m.next() ;
        assertTrue( m.isPinShowing() ) ;
        assertEquals( "stays while the stages change", new File( "/t/2.png" ), m.pinnedFile().get() ) ;
        m.pin( new Pin( Shown.STAGE, 99 ) ) ;
        assertEquals( new Pin( Shown.STAGE, 1 ), m.getPin() ) ;
        m.open( entry( null ), 2, Pin.parse( "REFERENCE:0" ) ) ;
        assertEquals( new File( "/t/o.png" ), m.pinnedFile().get() ) ;
        m.open( entry( null ), 0, Pin.parse( "nonsense" ) ) ;
        assertEquals( "no final painting: the last stage", new File( "/t/3.png" ), m.pinnedFile().get() ) ;
    }
}
