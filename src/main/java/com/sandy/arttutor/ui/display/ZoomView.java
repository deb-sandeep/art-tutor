package com.sandy.arttutor.ui.display;

import com.sandy.arttutor.ui.common.ImageStore ;
import com.sandy.arttutor.ui.common.PictureView ;

import java.awt.Cursor ;
import java.awt.Point ;
import java.awt.Rectangle ;
import java.awt.event.MouseAdapter ;
import java.awt.event.MouseEvent ;
import java.awt.event.MouseWheelEvent ;

/**
 * The picture on display, which can be zoomed in from its fitted size and
 * moved about by dragging or scrolling. The part in view stays the same when
 * another picture is shown, so that a detail can be followed through the stages.
 */
class ZoomView extends PictureView {

    /** @param zoom 1 when the whole picture fits; x and y: the point of the picture in the middle of the view, 0–1 */
    record Look( double zoom, double x, double y ) {

        static final Look WHOLE = new Look( 1, 0.5, 0.5 ) ;

        Look {
            zoom = Math.max( 1, Math.min( MAX, zoom ) ) ;
            x    = Math.max( 0, Math.min( 1, x ) ) ;
            y    = Math.max( 0, Math.min( 1, y ) ) ;
        }
    }

    static final double MAX = 8, STEP = 1.25 ;

    private final Runnable onLook ;
    private Look    look = Look.WHOLE ;
    private boolean panning = true ;
    private Point   from ;
    private Rectangle was ;

    /** @param onLook called when the user zooms or moves the picture */
    ZoomView( ImageStore store, Runnable onLook ) {
        super( store ) ;
        this.onLook = onLook ;
        MouseAdapter m = new MouseAdapter() {
            @Override
            public void mousePressed( MouseEvent e ) {
                if( e.isPopupTrigger() || e.getButton() != MouseEvent.BUTTON1 || !canPan() ) return ;
                from = e.getPoint() ;
                was  = picture() ;
            }

            @Override
            public void mouseDragged( MouseEvent e ) {
                if( from != null ) moveTo( was.x + e.getX() - from.x, was.y + e.getY() - from.y ) ;
            }

            @Override
            public void mouseReleased( MouseEvent e ) {
                from = null ;
            }

            @Override
            public void mouseWheelMoved( MouseWheelEvent e ) {
                double by = e.getPreciseWheelRotation() ;
                if( e.isMetaDown() || e.isControlDown() ) zoomBy( Math.pow( STEP, -by / 2 ), e.getPoint() ) ;
                else if( canPan() ) {
                    Rectangle r = picture() ;
                    int d = (int) Math.round( by * 12 ) ;
                    moveTo( r.x - ( e.isShiftDown() ? d : 0 ), r.y - ( e.isShiftDown() ? 0 : d ) ) ;
                }
            }
        } ;
        addMouseListener( m ) ;
        addMouseMotionListener( m ) ;
        addMouseWheelListener( m ) ;
    }

    Look getLook() {
        return look ;
    }

    void setLook( Look l ) {
        look = l ;
        setCursor( Cursor.getPredefinedCursor( canPan() ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR ) ) ;
        repaint() ;
        onLook.run() ;
    }

    /** Whether dragging and scrolling move the picture; off to hold it still. */
    void setPanning( boolean b ) {
        panning = b ;
        setLook( look ) ;
    }

    boolean isPanning() {
        return panning ;
    }

    private boolean canPan() {
        return panning && look.zoom() > 1 ;
    }

    /** Zooms in or out by a number of steps about the middle of the view. */
    void zoom( int steps ) {
        zoomBy( Math.pow( STEP, steps ), new Point( getWidth() / 2, getHeight() / 2 ) ) ;
    }

    /** Zooms, keeping the part of the picture under this point where it is. */
    void zoomBy( double factor, Point at ) {
        Rectangle r = picture() ;
        double u = ( at.x - r.x ) / (double) r.width, v = ( at.y - r.y ) / (double) r.height ;
        double z = Math.max( 1, Math.min( MAX, look.zoom() * factor ) ) ;
        if( z < 1.01 ) z = 1 ;
        Rectangle whole = super.picture() ;
        double w = whole.width * z, h = whole.height * z ;
        look = new Look( z, 0.5, 0.5 ) ;
        moveTo( at.x - u * w, at.y - v * h ) ;
    }

    /** Puts the picture's top-left corner here, or as near as leaves no gap at its edges. */
    private void moveTo( double x, double y ) {
        Rectangle whole = super.picture() ;
        double w = whole.width * look.zoom(), h = whole.height * look.zoom() ;
        setLook( new Look( look.zoom(), ( getWidth() / 2.0 - within( x, w, getWidth() ) ) / w, ( getHeight() / 2.0 - within( y, h, getHeight() ) ) / h ) ) ;
    }

    /** Where a side of this length starts: centred if it fits, else covering the room there is. */
    private static double within( double start, double length, double room ) {
        return length <= room ? ( room - length ) / 2 : Math.max( room - length, Math.min( 0, start ) ) ;
    }

    @Override
    public Rectangle picture() {
        Rectangle whole = super.picture() ;
        if( look.zoom() == 1 ) return whole ;
        double w = whole.width * look.zoom(), h = whole.height * look.zoom() ;
        return new Rectangle( (int) Math.round( within( getWidth()  / 2.0 - look.x() * w, w, getWidth() ) ),
                              (int) Math.round( within( getHeight() / 2.0 - look.y() * h, h, getHeight() ) ),
                              (int) Math.round( w ), (int) Math.round( h ) ) ;
    }
}
