package com.sandy.arttutor.ui.display;

import com.sandy.arttutor.ui.common.Icons.Glyph ;
import com.sandy.arttutor.ui.common.ImageStore ;
import com.sandy.arttutor.ui.common.PictureView.Zone ;
import com.sandy.arttutor.ui.display.PictureInPicture.Place ;
import com.sandy.arttutor.ui.display.PictureInPicture.Tool ;
import com.sandy.arttutor.ui.display.ZoomView.Look ;
import org.junit.Test ;

import javax.swing.JPanel ;
import java.awt.Component ;
import java.awt.Point ;
import java.awt.Rectangle ;
import java.awt.event.InputEvent ;
import java.awt.event.MouseEvent ;
import java.awt.image.BufferedImage ;
import java.util.List ;

import static org.junit.Assert.* ;

/** Zooming and moving the picture, and the picture-in-picture window. */
public class DisplayTest {

    private static final BufferedImage PICTURE = new BufferedImage( 200, 100, BufferedImage.TYPE_INT_RGB ) ;

    // ---------------- Zoom ----------------

    private Zone zone ;

    private ZoomView view() {
        ZoomView v = new ZoomView( new ImageStore( 0, 2 ), () -> {}, z -> zone = z ) ;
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

    @Test
    public void drawsAFocusZone() {
        ZoomView v = view() ;                      // the picture is at 0,100 and 800 × 400
        v.setSelecting( true ) ;
        drag( v, 300, 300, 303, 303 ) ;
        assertNull( "a click is not a zone", zone ) ;
        assertTrue( v.isSelecting() ) ;
        drag( v, 200, 200, 400, 300 ) ;
        assertEquals( 0.25, zone.x(), 0.002 ) ;
        assertEquals( 0.25, zone.y(), 0.002 ) ;
        assertEquals( 0.25, zone.width(), 0.002 ) ;
        assertEquals( 0.25, zone.height(), 0.002 ) ;
        assertFalse( v.isSelecting() ) ;
        v.setSelecting( true ) ;
        drag( v, 700, 400, 5000, 5000 ) ;
        assertEquals( "stops at the picture's edge", 1, zone.x() + zone.width(), 1e-6 ) ;
        assertEquals( zone, Zone.parse( zone.toText() ) ) ;
        assertEquals( Zone.ALL, Zone.parse( "0.5,0.5,0.9,0.9" ) ) ;
    }

    /** Only the zone is painted, it fills the view, and the grid stays where it is on the whole picture. */
    @Test
    public void theZoneFillsTheView() {
        BufferedImage quarters = new BufferedImage( 200, 100, BufferedImage.TYPE_INT_RGB ) ;
        for( int y = 0; y < 100; y++ ) for( int x = 0; x < 200; x++ ) quarters.setRGB( x, y, x < 100 ? 0xFF0000 : y < 50 ? 0x00FF00 : 0x0000FF ) ;
        ZoomView v = view() ;
        v.setImage( quarters ) ;
        v.setZone( new Zone( 0.5, 0.5, 0.5, 0.5 ) ) ;
        v.setOverlay( ( g, w, h ) -> new GridOptions( true, 4, java.awt.Color.WHITE ).paint( g, w, h ) ) ;
        assertEquals( new Rectangle( 0, 100, 800, 400 ), v.picture() ) ;
        BufferedImage out = new BufferedImage( 800, 600, BufferedImage.TYPE_INT_RGB ) ;
        v.paint( out.createGraphics() ) ;
        for( int x : new int[]{ 20, 200, 700 } ) assertEquals( 0x0000FF, out.getRGB( x, 300 ) & 0xFFFFFF ) ;
        assertEquals( "nothing outside it", 0, out.getRGB( 200, 90 ) & 0xFFFFFF ) ;
        assertEquals( "the grid line three quarters across", 0xFFFFFF, out.getRGB( 400, 300 ) & 0xFFFFFF ) ;
        v.zoom( 2 ) ;
        assertTrue( "and it can be zoomed", v.picture().width > 1200 ) ;
    }

    // ---------------- Picture in picture ----------------

    private int moved, closed, pressed ;
    private boolean usable = true ;

    /** A button of its own, which a narrow window keeps while it drops the zoom buttons. */
    @Test
    public void ownButtons() {
        PictureInPicture v = pip( new Place( 0, 0, 0.5 ), 800, 600 ) ;       // 400 × 200
        click( v, 400 - 4 - 132, 14 ) ;
        assertEquals( 1, pressed ) ;
        usable = false ;
        click( v, 400 - 4 - 132, 14 ) ;
        assertEquals( "not now", 1, pressed ) ;
        usable = true ;
        drag( v, 400 - 4 - 132, 14, 400 - 4 - 102, 34 ) ;
        assertEquals( "a drag from a button moves the window", new Point( 30, 20 ), v.getLocation() ) ;
        assertEquals( 1, pressed ) ;
        v.setBounds( 0, 0, 130, 65 ) ;                 // its own, area, reset, close
        click( v, 130 - 4 - 84, 14 ) ;
        assertEquals( 2, pressed ) ;
    }


    private PictureInPicture pip( Place p, int w, int h ) {
        JPanel panel = new JPanel( null ) ;
        panel.setSize( w, h ) ;
        PictureInPicture v = new PictureInPicture( new ImageStore( 0, 2 ), p, () -> moved++, () -> {}, () -> closed++,
                List.of( new Tool( Glyph.FINAL, "Final", () -> usable, () -> pressed++ ) ) ) ;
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

    /** Its buttons, and that a drag moves the picture once zoomed in but the bar still moves the window. */
    @Test
    public void zoomsAndPansInside() {
        PictureInPicture v = pip( new Place( 0, 0, 0.5 ), 800, 600 ) ;       // 400 × 200
        click( v, 400 - 4 - 60, 14 ) ;                 // zoom in
        click( v, 400 - 4 - 60, 14 ) ;
        assertEquals( ZoomView.STEP * ZoomView.STEP, v.getLook().zoom(), 1e-6 ) ;
        Rectangle window = v.getBounds(), picture = v.picture() ;
        drag( v, 200, 100, 170, 90 ) ;
        assertEquals( "the window stays", window, v.getBounds() ) ;
        assertEquals( new Point( picture.x - 30, picture.y - 10 ), v.picture().getLocation() ) ;
        assertEquals( v.getLook(), Look.parse( v.getLook().toText() ) ) ;
        Look look = v.getLook() ;
        drag( v, 100, 14, 150, 44 ) ;
        assertEquals( new Rectangle( 50, 30, 400, 200 ), v.getBounds() ) ;
        assertEquals( "the view stays", look, v.getLook() ) ;
        click( v, 400 - 4 - 84, 14 ) ;                 // zoom out
        assertEquals( ZoomView.STEP, v.getLook().zoom(), 1e-6 ) ;
        click( v, 400 - 4 - 36, 14 ) ;                 // reset
        assertEquals( Look.WHOLE, v.getLook() ) ;
        drag( v, 200, 100, 210, 100 ) ;
        assertEquals( "the whole picture: a drag moves the window again", 60, v.getX() ) ;
        click( v, 400 - 4 - 12, 14 ) ;
        assertEquals( 1, closed ) ;
    }

    /** An area drawn in the small window fills it, and the window itself stays where it is. */
    @Test
    public void zoomsToAnArea() {
        PictureInPicture v = pip( new Place( 0, 0, 0.5 ), 800, 600 ) ;       // 400 × 200
        Rectangle window = v.getBounds() ;
        v.setSelecting( true ) ;
        drag( v, 100, 100, 200, 150 ) ;
        assertEquals( window, v.getBounds() ) ;
        assertFalse( v.isSelecting() ) ;
        assertEquals( 4, v.getLook().zoom(), 0.1 ) ;
        assertEquals( 0.375, v.getLook().x(), 0.01 ) ;
        assertEquals( 0.625, v.getLook().y(), 0.02 ) ;
        v.setLook( Look.WHOLE ) ;
        v.setZone( new Zone( 0.5, 0, 0.5, 0.5 ) ) ;
        v.lookAt( new Zone( 0.5, 0, 0.25, 0.25 ) ) ;             // shares of the whole picture, not of the zone
        assertEquals( new Look( 2, 0.25, 0.25 ), v.getLook() ) ;
    }

    @Test
    public void framesTheVideoHasReached() {
        List<Double> times = List.of( 10.0, 20.0, 30.0 ) ;
        assertEquals( -1, VideoDeck.reached( times, 9 ) ) ;
        assertEquals( "a hair before still counts", 0, VideoDeck.reached( times, 9.97 ) ) ;
        assertEquals( 0, VideoDeck.reached( times, 19.5 ) ) ;
        assertEquals( 2, VideoDeck.reached( times, 99 ) ) ;
        assertEquals( 20, VideoDeck.after( times, 10.02 ), 0 ) ;
        assertEquals( "not the one it is at", 20, VideoDeck.after( times, 9.98 ), 0 ) ;
        assertEquals( Double.MAX_VALUE, VideoDeck.after( times, 30 ), 0 ) ;
    }

    @Test
    public void videoPartForAZoneOfTheStage() {
        var frame = new com.sandy.arttutor.media.Video.Info( 60, 1000, 500, 30 ) ;
        var q = com.sandy.arttutor.core.Quad.rect( 200, 100, 600, 300 ) ;
        Zone all = VideoDeck.within( q, frame, Zone.ALL ), half = VideoDeck.within( q, frame, new Zone( 0.5, 0.5, 0.5, 0.5 ) ) ;
        assertEquals( 0.2, all.x(), 1e-9 ) ;
        assertEquals( 0.6, all.width(), 1e-9 ) ;
        assertEquals( 0.5, half.x(), 1e-9 ) ;
        assertEquals( 0.5, half.y(), 1e-9 ) ;
        assertEquals( 0.3, half.height(), 1e-9 ) ;
    }

    private static void click( Component c, int x, int y ) {
        send( c, MouseEvent.MOUSE_PRESSED, x, y ) ;
        send( c, MouseEvent.MOUSE_RELEASED, x, y ) ;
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
