package com.sandy.arttutor.ui.wizard;

import com.sandy.arttutor.core.Tutorial ;
import com.sandy.arttutor.create.Draft ;
import com.sandy.arttutor.io.Workspace ;
import org.junit.Before ;
import org.junit.Rule ;
import org.junit.Test ;
import org.junit.rules.TemporaryFolder ;

import javax.imageio.ImageIO ;
import javax.swing.AbstractButton ;
import javax.swing.SwingUtilities ;
import java.awt.Component ;
import java.awt.Container ;
import java.awt.image.BufferedImage ;

import static org.junit.Assert.* ;

/** Choosing all frames, none, and going back. */
public class FramesStepTest {

    @Rule public TemporaryFolder folder = new TemporaryFolder() ;

    private Draft      draft ;
    private FramesStep step ;

    @Before
    public void setUp() throws Exception {
        draft = new Draft( folder.getRoot(), "Test", new Tutorial.Source( "https://x.y", "Art", "source/v.mp4", 60 ) ) ;
        assertTrue( draft.thumbDir().mkdirs() ) ;
        for( int i = 0; i < 6; i++ ) ImageIO.write( new BufferedImage( 32, 18, BufferedImage.TYPE_INT_RGB ), "jpg", draft.thumb( i ) ) ;
        draft.toggleReference( draft.frame( 0 ) ) ;
        draft.toggleFinished( draft.frame( 1 ) ) ;
        SwingUtilities.invokeAndWait( () -> {
            step = new FramesStep( new WizardStep.Wizard() {
                @Override public Workspace workspace()          { return null ; }
                @Override public Draft draft()                  { return draft ; }
                @Override public void setDraft( Draft d )       { }
                @Override public void changed()                 { }
                @Override public void busy( String w, double s ) { }
                @Override public void idle( String problem )    { }
                @Override public void finished()                { }
            } ) ;
            step.enter() ;
        } ) ;
    }

    private static AbstractButton find( Container c, String text ) {
        for( Component x : c.getComponents() ) {
            if( x instanceof AbstractButton b && text.equals( b.getText() ) ) return b ;
            AbstractButton b = x instanceof Container y ? find( y, text ) : null ;
            if( b != null ) return b ;
        }
        return null ;
    }

    private boolean isOn( String button ) {
        return find( step.component(), button ).isEnabled() ;
    }

    private void press( String button ) throws Exception {
        assertTrue( button, isOn( button ) ) ;
        SwingUtilities.invokeAndWait( () -> find( step.component(), button ).doClick( 0 ) ) ;
    }

    private String kept() {
        StringBuilder s = new StringBuilder() ;
        draft.kept().forEach( f -> s.append( f.index ) ) ;
        return s.toString() ;
    }

    @Test
    public void allNoneAndBack() throws Exception {
        assertFalse( isOn( "Unselect all" ) ) ;
        assertFalse( isOn( "Undo" ) ) ;
        press( "Select all" ) ;
        assertEquals( "not the original or the final painting", "2345", kept() ) ;
        assertFalse( isOn( "Select all" ) ) ;
        press( "Unselect all" ) ;
        assertEquals( "", kept() ) ;
        assertTrue( draft.frame( 0 ).reference && draft.frame( 1 ).finished ) ;
        press( "Undo" ) ;
        assertEquals( "2345", kept() ) ;
        assertFalse( isOn( "Undo" ) ) ;
    }

    @Test
    public void ownChoiceComesBack() throws Exception {
        draft.frame( 3 ).keep = draft.frame( 5 ).keep = true ;
        press( "Select all" ) ;
        press( "Undo" ) ;
        assertEquals( "35", kept() ) ;
    }

    @Test
    public void onlyFramesShownAreSelected() throws Exception {
        draft.frame( 3 ).keep = true ;
        press( "Show only chosen frames" ) ;
        assertFalse( "all those shown are chosen", isOn( "Select all" ) ) ;
        press( "Unselect all" ) ;
        assertEquals( "", kept() ) ;
        press( "Undo" ) ;
        assertEquals( "3", kept() ) ;
    }

    @Test
    public void framesAtTheSameMomentAreAllUnselected() throws Exception {
        draft.frame( 4 ).moveTo( draft.frame( 3 ).time ) ;
        press( "Select all" ) ;
        press( "Unselect all" ) ;
        assertEquals( "", kept() ) ;
    }

    @Test
    public void theSketchStaysWhenAllAreUnselected() throws Exception {
        draft.toggleSketch( draft.frame( 2 ) ) ;
        press( "Select all" ) ;
        assertEquals( "345", kept() ) ;
        press( "Unselect all" ) ;
        assertEquals( 1, draft.stages().size() ) ;
        assertSame( draft.frame( 2 ), draft.sketch() ) ;
    }
}
