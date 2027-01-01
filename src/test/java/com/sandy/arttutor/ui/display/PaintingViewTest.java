package com.sandy.arttutor.ui.display;

import com.sandy.arttutor.ui.common.ImageStore ;
import org.junit.Before ;
import org.junit.Test ;

import java.awt.Point ;
import java.awt.event.InputEvent ;
import java.awt.event.MouseEvent ;
import java.awt.image.BufferedImage ;

import static org.junit.Assert.* ;

/** Which clicks and drags on a painting are for zooming, and which for the panel. */
public class PaintingViewTest {

    private final PaintingView v = new PaintingView( new ImageStore( 0, 1 ), () -> {} ) ;
    private int clicks ;

    @Before
    public void setUp() {
        v.setImage( new BufferedImage( 300, 200, BufferedImage.TYPE_INT_RGB ) ) ;
        v.setSize( 300, 200 ) ;
        v.setOnClick( () -> clicks++ ) ;
    }

    private void drag( int x, int y, int toX, int toY ) {
        send( MouseEvent.MOUSE_PRESSED, x, y ) ;
        if( x != toX || y != toY ) send( MouseEvent.MOUSE_DRAGGED, toX, toY ) ;
        send( MouseEvent.MOUSE_RELEASED, toX, toY ) ;
    }

    private void send( int id, int x, int y ) {
        v.dispatchEvent( new MouseEvent( v, id, 0, id == MouseEvent.MOUSE_RELEASED ? 0 : InputEvent.BUTTON1_DOWN_MASK, x, y, 1, false,
                                         id == MouseEvent.MOUSE_DRAGGED ? 0 : MouseEvent.BUTTON1 ) ) ;
    }

    /** @param fromRight 0 for the last button */
    private void press( int fromRight ) {
        int x = 300 - 4 - 24 * fromRight - 12 ;
        drag( x, 12, x, 12 ) ;
    }

    @Test
    public void theBarZoomsAndResets() {
        press( 1 ) ;
        press( 1 ) ;
        assertEquals( 1.5625, v.getLook().zoom(), 1e-9 ) ;
        press( 2 ) ;
        assertEquals( 1.25, v.getLook().zoom(), 1e-9 ) ;
        press( 0 ) ;
        assertFalse( v.isZoomed() ) ;
        assertEquals( "buttons aren't clicks on the picture", 0, clicks ) ;
    }

    @Test
    public void dragsMoveThePictureOnlyWhenZoomedIn() {
        assertFalse( v.isDragOwn( new Point( 150, 100 ) ) ) ;
        v.zoomBy( 2, new Point( 150, 100 ) ) ;
        assertTrue( v.isDragOwn( new Point( 150, 100 ) ) ) ;
        assertFalse( "the bar moves it in the panel", v.isDragOwn( new Point( 20, 10 ) ) ) ;
        double x = v.getLook().x() ;
        drag( 150, 100, 110, 100 ) ;
        assertTrue( v.getLook().x() > x ) ;
        assertEquals( 0, clicks ) ;
        drag( 150, 100, 150, 100 ) ;
        assertEquals( 1, clicks ) ;
    }

    @Test
    public void zoomsToAnArea() {
        press( 3 ) ;
        drag( 75, 60, 225, 160 ) ;
        assertEquals( 2, v.getLook().zoom(), 0.05 ) ;
        assertEquals( 0, clicks ) ;
        v.chooseArea() ;
        assertTrue( v.stopChoosing() ) ;
        assertFalse( v.stopChoosing() ) ;
    }
}
