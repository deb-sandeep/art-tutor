package com.sandy.arttutor.ui.display;

import com.sandy.arttutor.ui.common.ImageStore ;
import com.sandy.arttutor.ui.common.PictureView ;

import java.awt.BasicStroke ;
import java.awt.Color ;
import java.awt.Cursor ;
import java.awt.Dimension ;
import java.awt.Graphics ;
import java.awt.Graphics2D ;
import java.awt.Point ;
import java.awt.Rectangle ;
import java.awt.RenderingHints ;
import java.awt.event.MouseAdapter ;
import java.awt.event.MouseEvent ;
import java.awt.geom.Line2D ;
import java.awt.geom.Rectangle2D ;

/**
 * A small picture floating over the one on display, to compare it with. It
 * is moved by dragging and resized, in proportion, from any edge or corner.
 * Its place and size are kept relative to the panel, so they hold when the
 * panel is resized.
 */
class PictureInPicture extends PictureView {

    /**
     * Where the window is.
     *
     * @param x     0 (left) to 1 (right), of the room there is to move in
     * @param y     0 (top) to 1 (bottom)
     * @param width as a share of the panel's width
     */
    record Place( double x, double y, double width ) {

        static final Place DEFAULT = new Place( 1, 1, 0.32 ) ;

        Place {
            x     = clamp( x, 0, 1 ) ;
            y     = clamp( y, 0, 1 ) ;
            width = clamp( width, 0.05, 1 ) ;
        }

        /** The window's bounds in a panel of this size, for a picture of this shape. */
        Rectangle in( int panelWidth, int panelHeight, double aspect ) {
            int w = fit( panelWidth * width, panelWidth, panelHeight, aspect ), h = height( w, aspect ) ;
            return new Rectangle( (int) Math.round( x * ( panelWidth - w ) ), (int) Math.round( y * ( panelHeight - h ) ), w, h ) ;
        }

        static Place of( Rectangle r, int panelWidth, int panelHeight ) {
            return new Place( r.x / Math.max( 1.0, panelWidth - r.width ), r.y / Math.max( 1.0, panelHeight - r.height ),
                              r.width / Math.max( 1.0, panelWidth ) ) ;
        }
    }

    private static final int EDGE = 9, CLOSE = 22, SMALLEST = 110 ;

    private final Runnable onMoved, onClose ;
    private Place     place ;
    private boolean   hovered ;
    private int       zoneX, zoneY ;           // which edges are being dragged: -1 left/top, 0 none, 1 right/bottom
    private Point     from ;                   // where the drag began, on the panel
    private Rectangle was ;

    /**
     * @param onMoved called when the user has moved or resized it
     * @param onClose called when its close button is pressed
     */
    PictureInPicture( ImageStore store, Place place, Runnable onMoved, Runnable onClose ) {
        super( store ) ;
        this.place   = place ;
        this.onMoved = onMoved ;
        this.onClose = onClose ;
        MouseAdapter m = new MouseAdapter() {
            @Override
            public void mousePressed( MouseEvent e ) {
                if( e.isPopupTrigger() || e.getButton() != MouseEvent.BUTTON1 ) return ;
                if( closeBox().contains( e.getPoint() ) ) {
                    onClose.run() ;
                    return ;
                }
                setZone( e.getPoint() ) ;
                from = onPanel( e ) ;
                was  = getBounds() ;
            }

            @Override
            public void mouseDragged( MouseEvent e ) {
                if( from == null ) return ;
                Point p = onPanel( e ) ;
                drag( p.x - from.x, p.y - from.y ) ;
            }

            @Override
            public void mouseReleased( MouseEvent e ) {
                if( from == null ) return ;
                boolean changed = !was.equals( getBounds() ) ;
                from = null ;
                if( changed ) PictureInPicture.this.onMoved.run() ;
            }

            @Override
            public void mouseMoved( MouseEvent e ) {
                setZone( e.getPoint() ) ;
                setCursor( Cursor.getPredefinedCursor( closeBox().contains( e.getPoint() ) ? Cursor.HAND_CURSOR : cursor() ) ) ;
            }

            @Override public void mouseEntered( MouseEvent e ) { hovered = true ;  repaint() ; }
            @Override public void mouseExited( MouseEvent e )  { hovered = false ; repaint() ; }
        } ;
        addMouseListener( m ) ;
        addMouseMotionListener( m ) ;
    }

    Place getPlace() {
        return place ;
    }

    private Point onPanel( MouseEvent e ) {
        return new Point( e.getX() + getX(), e.getY() + getY() ) ;
    }

    private void setZone( Point p ) {
        zoneX = p.x < EDGE ? -1 : p.x >= getWidth()  - EDGE ? 1 : 0 ;
        zoneY = p.y < EDGE ? -1 : p.y >= getHeight() - EDGE ? 1 : 0 ;
    }

    private int cursor() {
        if( zoneX == 0 && zoneY == 0 ) return Cursor.MOVE_CURSOR ;
        if( zoneY == 0 )               return zoneX < 0 ? Cursor.W_RESIZE_CURSOR : Cursor.E_RESIZE_CURSOR ;
        if( zoneX == 0 )               return zoneY < 0 ? Cursor.N_RESIZE_CURSOR : Cursor.S_RESIZE_CURSOR ;
        return zoneY < 0 ? ( zoneX < 0 ? Cursor.NW_RESIZE_CURSOR : Cursor.NE_RESIZE_CURSOR )
                         : ( zoneX < 0 ? Cursor.SW_RESIZE_CURSOR : Cursor.SE_RESIZE_CURSOR ) ;
    }

    /** Moves or resizes from where the drag began. The edge opposite the one dragged stays put, and it can't leave the panel. */
    private void drag( int dx, int dy ) {
        Dimension panel = getParent().getSize() ;
        Rectangle r = new Rectangle( was ) ;
        if( zoneX == 0 && zoneY == 0 ) r.translate( dx, dy ) ;
        else {
            double byWidth  = zoneX == 0 ? Double.NEGATIVE_INFINITY : was.width + zoneX * dx ;
            double byHeight = zoneY == 0 ? Double.NEGATIVE_INFINITY : ( was.height + zoneY * dy ) * aspect() ;
            int roomX = zoneX < 0 ? was.x + was.width  : panel.width  - was.x ;
            int roomY = zoneY < 0 ? was.y + was.height : panel.height - was.y ;
            r.width  = fit( Math.max( byWidth, byHeight ), roomX, roomY, aspect() ) ;
            r.height = height( r.width, aspect() ) ;
            if( zoneX < 0 ) r.x = was.x + was.width  - r.width ;
            if( zoneY < 0 ) r.y = was.y + was.height - r.height ;
        }
        r.x = (int) clamp( r.x, 0, panel.width  - r.width ) ;
        r.y = (int) clamp( r.y, 0, panel.height - r.height ) ;
        place = Place.of( r, panel.width, panel.height ) ;
        setBounds( r ) ;
        getParent().repaint() ;
    }

    private static int fit( double width, int roomX, int roomY, double aspect ) {
        double most = Math.min( roomX, roomY * aspect ) ;
        return (int) Math.max( 1, Math.min( most, Math.max( SMALLEST, width ) ) ) ;
    }

    private static int height( int width, double aspect ) {
        return Math.max( 1, (int) Math.round( width / aspect ) ) ;
    }

    private static double clamp( double v, double min, double max ) {
        return Math.max( min, Math.min( Math.max( min, max ), v ) ) ;
    }

    private Rectangle closeBox() {
        return new Rectangle( getWidth() - CLOSE - 5, 5, CLOSE, CLOSE ) ;
    }

    @Override
    protected void paintComponent( Graphics g0 ) {
        super.paintComponent( g0 ) ;
        Graphics2D g = (Graphics2D) g0.create() ;
        g.setRenderingHint( RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON ) ;
        // White inside black: seen against any painting
        g.setStroke( new BasicStroke( 3f ) ) ;
        g.setColor( Color.WHITE ) ;
        g.draw( new Rectangle2D.Double( 1.5, 1.5, getWidth() - 3, getHeight() - 3 ) ) ;
        g.setStroke( new BasicStroke( 1f ) ) ;
        g.setColor( new Color( 0, 0, 0, 170 ) ) ;
        g.draw( new Rectangle2D.Double( 0.5, 0.5, getWidth() - 1, getHeight() - 1 ) ) ;
        if( hovered ) {
            Rectangle c = closeBox() ;
            g.setColor( new Color( 0, 0, 0, 170 ) ) ;
            g.fillOval( c.x, c.y, c.width, c.height ) ;
            g.setColor( Color.WHITE ) ;
            g.setStroke( new BasicStroke( 1.6f ) ) ;
            g.draw( new Line2D.Double( c.x + 7, c.y + 7, c.x + c.width - 7, c.y + c.height - 7 ) ) ;
            g.draw( new Line2D.Double( c.x + c.width - 7, c.y + 7, c.x + 7, c.y + c.height - 7 ) ) ;
        }
        g.dispose() ;
    }
}
