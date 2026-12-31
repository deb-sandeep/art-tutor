package com.sandy.arttutor.ui.display;

import com.sandy.arttutor.ui.common.ImageStore ;
import com.sandy.arttutor.ui.common.PictureView ;

import java.awt.Color ;
import java.awt.Cursor ;
import java.awt.Graphics ;
import java.awt.Graphics2D ;
import java.awt.Point ;
import java.awt.Rectangle ;
import java.awt.event.MouseAdapter ;
import java.awt.event.MouseEvent ;
import java.awt.event.MouseWheelEvent ;
import java.awt.geom.Area ;
import java.util.function.Consumer ;

/**
 * The picture on display, which can be zoomed in from its fitted size and
 * moved about by dragging or scrolling. The part in view stays the same when
 * another picture is shown, so that a detail can be followed through the stages.
 * The user can also draw a focus zone: then that part is all there is to see.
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

        String toText() {
            return zoom + "," + x + "," + y ;
        }

        /** @return WHOLE if the text isn't a look */
        static Look parse( String text ) {
            try {
                String[] p = text.split( "," ) ;
                return new Look( Double.parseDouble( p[0] ), Double.parseDouble( p[1] ), Double.parseDouble( p[2] ) ) ;
            }
            catch( RuntimeException e ) {
                return WHOLE ;
            }
        }
    }

    static final double MAX = 8, STEP = 1.25 ;

    private final Runnable onLook ;
    private Look    look = Look.WHOLE ;
    private boolean panning = true ;
    private Point   from ;
    private Rectangle was ;
    private final Consumer<Zone> onZone ;
    private boolean   selecting ;
    private Rectangle band ;              // the zone being drawn

    /**
     * @param onLook called when the user zooms or moves the picture
     * @param onZone takes the zone the user has drawn; null to zoom in on it
     */
    ZoomView( ImageStore store, Runnable onLook, Consumer<Zone> onZone ) {
        super( store ) ;
        this.onZone = onZone != null ? onZone : this::lookAt ;
        this.onLook = onLook ;
        MouseAdapter m = new MouseAdapter() {
            @Override
            public void mousePressed( MouseEvent e ) {
                if( e.isPopupTrigger() || e.getButton() != MouseEvent.BUTTON1 || !selecting && !( canPan() && pansFrom( e.getPoint() ) ) ) return ;
                from = e.getPoint() ;
                was  = picture() ;
            }

            @Override
            public void mouseDragged( MouseEvent e ) {
                if( from == null ) return ;
                if( selecting ) {
                    band = new Rectangle( from ) ;
                    band.add( e.getPoint() ) ;
                    band = band.intersection( picture() ) ;
                    repaint() ;
                }
                else moveTo( was.x + e.getX() - from.x, was.y + e.getY() - from.y ) ;
            }

            @Override
            public void mouseReleased( MouseEvent e ) {
                from = null ;
                Rectangle b = band, r = picture() ;
                band = null ;
                repaint() ;
                if( !selecting || b == null || b.width < 12 || b.height < 12 ) return ;      // a click, not a zone
                setSelecting( false ) ;
                Zone z = getZone() ;
                ZoomView.this.onZone.accept( new Zone( z.x() + z.width()  * ( b.x - r.x ) / r.width, z.y() + z.height() * ( b.y - r.y ) / r.height,
                                         z.width() * b.width / r.width, z.height() * b.height / r.height ) ) ;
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
        setCursor( Cursor.getPredefinedCursor( selecting ? Cursor.CROSSHAIR_CURSOR : canPan() ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR ) ) ;
        repaint() ;
        onLook.run() ;
    }

    /** Zooms in until this part of the picture, as the user drew it, fills the view as far as its shape allows. */
    void lookAt( Zone part ) {
        Zone z = getZone() ;
        double w = part.width() / z.width(), h = part.height() / z.height() ;
        setLook( new Look( Math.min( 1 / w, 1 / h ), ( part.x() - z.x() ) / z.width() + w / 2, ( part.y() - z.y() ) / z.height() + h / 2 ) ) ;
    }

    /** Lets the user draw a focus zone with the next drag, or stops that. */
    void setSelecting( boolean b ) {
        selecting = b ;
        from      = null ;
        band      = null ;
        setLook( look ) ;
    }

    boolean isSelecting() {
        return selecting ;
    }

    @Override
    protected void paintComponent( Graphics g0 ) {
        super.paintComponent( g0 ) ;
        if( band == null ) return ;
        Graphics2D g = (Graphics2D) g0.create() ;
        Area outside = new Area( picture() ) ;
        outside.subtract( new Area( band ) ) ;
        g.setColor( new Color( 0, 0, 0, 110 ) ) ;
        g.fill( outside ) ;
        g.setColor( Color.WHITE ) ;
        g.draw( band ) ;
        g.dispose() ;
    }

    /** Whether dragging and scrolling move the picture; off to hold it still. */
    void setPanning( boolean b ) {
        panning = b ;
        setLook( look ) ;
    }

    boolean isPanning() {
        return panning ;
    }

    boolean canPan() {
        return panning && look.zoom() > 1 ;
    }

    /** Whether a drag that starts here moves the picture. */
    boolean pansFrom( Point p ) {
        return true ;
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
        if( z < 1.0001 ) z = 1 ;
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
