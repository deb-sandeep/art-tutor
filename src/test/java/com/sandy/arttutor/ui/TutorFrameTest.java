package com.sandy.arttutor.ui;

import com.sandy.arttutor.core.Tutorial ;
import com.sandy.arttutor.core.Tutorial.Picture ;
import com.sandy.arttutor.io.TutorialFile ;
import com.sandy.arttutor.model.TutorModel ;
import com.sandy.arttutor.ui.Panes.Pane ;
import com.sandy.arttutor.ui.Panes.State ;
import com.sandy.arttutor.ui.display.DisplayPanel ;
import com.sandy.arttutor.ui.library.LibraryPanel ;
import com.sandy.arttutor.ui.paintings.PaintingsPanel ;
import com.sandy.arttutor.ui.theme.ThemeManager ;
import com.sandy.arttutor.ui.theme.ThemeManager.Theme ;
import org.junit.After ;
import org.junit.Assume ;
import org.junit.Before ;
import org.junit.Rule ;
import org.junit.Test ;
import org.junit.rules.TemporaryFolder ;

import javax.swing.JButton ;
import javax.swing.JSplitPane ;
import javax.swing.SwingUtilities ;
import javax.swing.plaf.basic.BasicSplitPaneDivider ;
import javax.swing.plaf.basic.BasicSplitPaneUI ;
import java.awt.BorderLayout ;
import java.awt.Component ;
import java.awt.Container ;
import java.awt.GraphicsEnvironment ;
import java.awt.event.InputEvent ;
import java.awt.event.MouseEvent ;
import java.io.File ;
import java.util.List ;

import static org.junit.Assert.* ;

/**
 * The window's layout and settings survive hiding panels, switching theme and
 * starting again. Split panes lay themselves out differently in a window that
 * is really showing: check that too, with {@code mvn test -Donscreen=true}.
 */
public class TutorFrameTest {

    @Rule public final TemporaryFolder tmp = new TemporaryFolder() ;

    private final ThemeManager themes = new ThemeManager() ;
    private TutorModel model ;
    private TutorFrame frame ;

    @Before
    public void open() throws Exception {
        Assume.assumeFalse( GraphicsEnvironment.isHeadless() ) ;
        File t = tmp.newFolder( "tutorials", "barn" ) ;
        TutorialFile.write( t, new Tutorial( "Barn", null, null, null,
                List.of( new Picture( "1.png", 1, null ), new Picture( "2.png", 2, null ), new Picture( "3.png", 3, null ) ) ) ) ;
        SwingUtilities.invokeAndWait( themes::install ) ;
        start() ;
    }

    private void start() throws Exception {
        SwingUtilities.invokeAndWait( () -> {
            model = new TutorModel() ;
            frame = new TutorFrame( model, themes ) ;
            frame.setSize( 1400, 800 ) ;
            if( Boolean.getBoolean( "onscreen" ) ) frame.setVisible( true ) ;
            else frame.addNotify() ;
            frame.validate() ;
        } ) ;
        settle() ;
        SwingUtilities.invokeAndWait( () -> frame.openAtStart( tmp.getRoot() ) ) ;
        settle() ;
    }

    @Test
    public void paintingsKeepTheirShareWhenOtherPanelsComeAndGo() throws Exception {
        drag( 180 ) ;
        double share = share() ;
        assertTrue( "dragged wider: " + share, share > 0.4 ) ;
        run( () -> frame.togglePane( Pane.LIBRARY ) ) ;
        assertEquals( "without the tutorials", share, share(), 0.01 ) ;
        run( () -> frame.togglePane( Pane.LIBRARY ) ) ;
        assertEquals( "with them again", share, share(), 0.01 ) ;
        run( frame::toggleMaximized ) ;
        run( frame::toggleMaximized ) ;
        assertEquals( "after the display was maximized", share, share(), 0.01 ) ;
        run( () -> frame.togglePane( Pane.PAINTINGS ) ) ;
        run( () -> frame.togglePane( Pane.PAINTINGS ) ) ;
        assertEquals( "after hiding them", share, share(), 0.01 ) ;
        run( () -> frame.setSize( 1100, 700 ) ) ;
        run( frame::validate ) ;
        assertEquals( "in a smaller window", share, share(), 0.01 ) ;
        run( () -> themes.setTheme( themes.getTheme() == Theme.DARK ? Theme.LIGHT : Theme.DARK ) ) ;
        run( () -> SwingUtilities.updateComponentTreeUI( frame ) ) ;
        run( frame::validate ) ;
        assertEquals( "in the other theme", share, share(), 0.01 ) ;
        drag( -100 ) ;
        double less = share() ;
        assertTrue( "still draggable in the other theme", less < share - 0.05 ) ;
        run( () -> frame.togglePane( Pane.LIBRARY ) ) ;
        assertEquals( less, share(), 0.01 ) ;
        run( () -> frame.togglePane( Pane.LIBRARY ) ) ;
    }

    @Test
    public void everythingIsBackAfterARestartWithoutExit() throws Exception {
        drag( 120 ) ;
        double share = share() ;
        run( () -> { model.showStage( 1 ) ; model.faster() ; model.faster() ; frame.togglePane( Pane.LIBRARY ) ; } ) ;
        double speed = model.getSecondsPerPicture() ;
        Thread.sleep( 700 ) ;               // saved shortly after the last change
        run( frame::dispose ) ;             // stopped, not exited
        start() ;
        assertEquals( share, share(), 0.01 ) ;
        assertEquals( 1, model.getStage() ) ;
        assertEquals( speed, model.getSecondsPerPicture(), 0 ) ;
        assertEquals( "tutorials still hidden", 1, count( frame.getContentPane() ) ) ;
        run( () -> frame.togglePane( Pane.LIBRARY ) ) ;
        Thread.sleep( 700 ) ;
    }

    /** Every pane's own buttons, pressed as a user would. */
    @Test
    public void headerButtons() throws Exception {
        for( Pane p : Pane.values() ) {
            press( p, 0 ) ;
            assertEquals( State.MINIMIZED, panes().state( p ) ) ;
            assertTrue( "still there as a strip", panes().isSeen( p ) ) ;
            run( () -> panes().set( p, State.NORMAL ) ) ;
            press( p, 1 ) ;
            for( Pane o : Pane.values() ) assertEquals( p == o, panes().isSeen( o ) ) ;
            press( p, 1 ) ;
            for( Pane o : Pane.values() ) assertTrue( "all back", panes().isSeen( o ) ) ;
            press( p, 2 ) ;
            assertFalse( panes().isSeen( p ) ) ;
            run( () -> frame.togglePane( p ) ) ;
            assertEquals( State.NORMAL, panes().state( p ) ) ;
        }
    }

    @Test
    public void paneStatesAndSizesSurviveEveryCombination() throws Exception {
        drag( 90 ) ;
        double share = share() ;
        for( State l : State.values() ) for( State p : State.values() ) for( State d : State.values() ) {
            run( () -> {
                panes().set( Pane.LIBRARY, l ) ;
                panes().set( Pane.PAINTINGS, p ) ;
                panes().set( Pane.DISPLAY, d ) ;
            } ) ;
            assertEquals( l, panes().state( Pane.LIBRARY ) ) ;
        }
        run( () -> panes().set( Pane.LIBRARY, State.MINIMIZED ) ) ;
        Thread.sleep( 700 ) ;
        run( frame::dispose ) ;
        start() ;
        assertEquals( State.MINIMIZED, panes().state( Pane.LIBRARY ) ) ;
        assertEquals( State.HIDDEN, panes().state( Pane.DISPLAY ) ) ;
        run( frame::showAllPanes ) ;
        assertEquals( share, share(), 0.01 ) ;
        Thread.sleep( 700 ) ;
    }

    @After
    public void close() throws Exception {
        if( frame != null ) SwingUtilities.invokeAndWait( frame::dispose ) ;
    }

    // ---------------- Helpers ----------------

    private Panes panes() {
        return (Panes) ( (BorderLayout) frame.getContentPane().getLayout() ).getLayoutComponent( BorderLayout.CENTER ) ;
    }

    /** Presses one of the three buttons at the end of a pane's header: minimise, maximise or restore, hide. */
    private void press( Pane p, int button ) throws Exception {
        run( () -> {
            Class<?> type = p == Pane.LIBRARY ? LibraryPanel.class : p == Pane.PAINTINGS ? PaintingsPanel.class : DisplayPanel.class ;
            Container header = (Container) ( (Container) find( panes(), type ) ).getComponent( 0 ) ;
            Container group  = (Container) header.getComponent( header.getComponentCount() - 1 ) ;
            ( (JButton) group.getComponent( button ) ).doClick( 0 ) ;
        } ) ;
    }

    private double share() {
        JSplitPane s = split() ;
        return s.getDividerLocation() / (double) s.getWidth() ;
    }

    private JSplitPane split() {
        return (JSplitPane) SwingUtilities.getAncestorOfClass( JSplitPane.class, find( frame.getContentPane(), PaintingsPanel.class ) ) ;
    }

    private static Component find( Container c, Class<?> type ) {
        for( Component k : c.getComponents() ) {
            if( type.isInstance( k ) ) return k ;
            Component f = k instanceof Container d ? find( d, type ) : null ;
            if( f != null ) return f ;
        }
        return null ;
    }

    private static int count( Container c ) {
        int n = c instanceof JSplitPane ? 1 : 0 ;
        for( Component k : c.getComponents() ) if( k instanceof Container d ) n += count( d ) ;
        return n ;
    }

    private void drag( int by ) throws Exception {
        BasicSplitPaneDivider d = ( (BasicSplitPaneUI) split().getUI() ).getDivider() ;
        run( () -> mouse( d, MouseEvent.MOUSE_PRESSED, 4 ) ) ;
        run( () -> mouse( d, MouseEvent.MOUSE_DRAGGED, 4 + by ) ) ;
        run( frame::validate ) ;
        run( () -> mouse( d, MouseEvent.MOUSE_RELEASED, 4 ) ) ;     // the divider is under the pointer again
    }

    private static void mouse( Component c, int id, int x ) {
        c.dispatchEvent( new MouseEvent( c, id, 0, InputEvent.BUTTON1_DOWN_MASK, x, 50, 1, false, MouseEvent.BUTTON1 ) ) ;
    }

    private static void run( Runnable r ) throws Exception {
        SwingUtilities.invokeAndWait( r ) ;
        settle() ;
    }

    private static void settle() throws Exception {
        for( int i = 0; i < 3; i++ ) SwingUtilities.invokeAndWait( () -> {} ) ;
    }
}
