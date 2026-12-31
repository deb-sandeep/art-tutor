package com.sandy.arttutor.ui.display;

import com.sandy.arttutor.ui.common.ImageStore ;
import com.sandy.arttutor.ui.display.PictureInPicture.Place ;
import com.sandy.arttutor.ui.display.ZoomView.Look ;
import org.junit.Test ;

import javax.swing.JPanel ;
import java.awt.Component ;
import java.awt.Point ;
import java.awt.Rectangle ;
import java.awt.event.InputEvent ;
import java.awt.event.MouseEvent ;
import java.awt.image.BufferedImage ;

import static org.junit.Assert.* ;

/** Zooming and moving the picture, and the picture-in-picture window. */
public class DisplayTest {

    private static final BufferedImage PICTURE = new BufferedImage( 200, 100, BufferedImage.TYPE_INT_RGB ) ;

    // ---------------- Zoom ----------------

    private static ZoomView view() {
        ZoomView v = new ZoomView( new ImageStore( 0, 2 ), () -> {} ) ;
        v.setImage( PICTURE ) ;
        v.setSize( 800, 600 ) ;
        return v ;
    }

    @Test
    public void zoomKeepsThePointUnderThePointer() {
        ZoomView v = view() ;
        assertEquals( new Rectangle( 0, 100, 800, 400 ), v.picture() ) ;
        Point at = new Point( 600, 300 ) ;
        v.zoomBy( 4, at ) ;
        Rectangle r = v.picture() ;
        assertEquals( 3200, r.width ) ;
        assertEquals( 0.75, ( at.x - r.x ) / 3200.0, 0.001 ) ;
        assertEquals( 0.5, ( at.y - r.y ) / 1600.0, 0.001 ) ;
        v.zoom( 50 ) ;
        assertEquals( ZoomView.MAX, v.getLook().zoom(), 0 ) ;
        v.zoom( -50 ) ;
        assertEquals( new Rectangle( 0, 100, 800, 400 ), v.picture() ) ;
    }

    @Test
    public void panningStopsAtTheEdges() {
        ZoomView v = view() ;
        drag( v, 10, 10, 300, 300 ) ;
        assertEquals( "nothing to move at 100%", Look.WHOLE, v.getLook() ) ;
        v.zoomBy( 2, new Point( 400, 300 ) ) ;
        Rectangle before = v.picture() ;
        drag( v, 400, 300, 350, 280 ) ;
        assertEquals( before.x - 50, v.picture().x ) ;
        assertEquals( before.y - 20, v.picture().y ) ;
        drag( v, 0, 0, 5000, 5000 ) ;
        assertEquals( new Point( 0, 0 ), v.picture().getLocation() ) ;
        v.setPanning( false ) ;
        drag( v, 400, 300, 100, 100 ) ;
        assertEquals( "held still", new Point( 0, 0 ), v.picture().getLocation() ) ;
    }

    // ---------------- Picture in picture ----------------

    private int moved ;

    private PictureInPicture pip( Place p, int w, int h ) {
        JPanel panel = new JPanel( null ) ;
        panel.setSize( w, h ) ;
        PictureInPicture v = new PictureInPicture( new ImageStore( 0, 2 ), p, () -> moved++, () -> {} ) ;
        v.setImage( PICTURE ) ;
        panel.add( v ) ;
        v.setBounds( p.in( w, h, 2 ) ) ;
        return v ;
    }

    @Test
    public void movesAndStaysInside() {
        PictureInPicture v = pip( new Place( 0, 0, 0.5 ), 800, 600 ) ;
        assertEquals( new Rectangle( 0, 0, 400, 200 ), v.getBounds() ) ;
        drag( v, 200, 100, 260, 130 ) ;
        assertEquals( new Rectangle( 60, 30, 400, 200 ), v.getBounds() ) ;
        assertEquals( "the place says the same", v.getBounds(), v.getPlace().in( 800, 600, 2 ) ) ;
        assertEquals( 1, moved ) ;
        drag( v, 200, 100, 5000, 5000 ) ;
        assertEquals( new Rectangle( 400, 400, 400, 200 ), v.getBounds() ) ;
        assertEquals( "still in the corner of a smaller panel", new Rectangle( 200, 300, 200, 100 ), v.getPlace().in( 400, 400, 2 ) ) ;
    }

    @Test
    public void resizesInProportionFromAnyCorner() {
        PictureInPicture v = pip( new Place( 0.5, 0.5, 0.5 ), 800, 600 ) ;
        Rectangle b = v.getBounds() ;
        drag( v, b.width - 2, b.height - 2, b.width - 102, b.height - 52 ) ;
        assertEquals( new Rectangle( b.x, b.y, 300, 150 ), v.getBounds() ) ;
        drag( v, 2, 2, -98, -48 ) ;
        assertEquals( "the far corner stays put", new Rectangle( b.x - 100, b.y - 50, 400, 200 ), v.getBounds() ) ;
        drag( v, 2, 100, -5000, 100 ) ;
        assertEquals( "no wider than the room there is", 0, v.getX() ) ;
        assertEquals( 2, v.getWidth() / (double) v.getHeight(), 0.02 ) ;
        drag( v, 2, 2, 5000, 5000 ) ;
        assertTrue( "still big enough to grab", v.getWidth() >= 100 ) ;
        assertEquals( v.getBounds(), v.getPlace().in( 800, 600, 2 ) ) ;
    }

    private static void drag( Component c, int x, int y, int toX, int toY ) {
        Point at = c.getLocation() ;
        send( c, MouseEvent.MOUSE_PRESSED, x, y ) ;
        send( c, MouseEvent.MOUSE_DRAGGED, toX, toY ) ;
        send( c, MouseEvent.MOUSE_RELEASED, toX + at.x - c.getX(), toY + at.y - c.getY() ) ;
    }

    private static void send( Component c, int id, int x, int y ) {
        c.dispatchEvent( new MouseEvent( c, id, 0, InputEvent.BUTTON1_DOWN_MASK, x, y, 1, false, MouseEvent.BUTTON1 ) ) ;
    }
}
