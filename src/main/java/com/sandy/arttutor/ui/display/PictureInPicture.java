package com.sandy.arttutor.ui.display;

import com.sandy.arttutor.ui.common.Icons ;
import com.sandy.arttutor.ui.common.Icons.Glyph ;
import com.sandy.arttutor.ui.common.ImageStore ;

import javax.swing.UIManager ;
import java.awt.AlphaComposite ;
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
import java.awt.geom.Rectangle2D ;

/**
 * A small picture floating over the one on display, to compare it with. It
 * is moved by dragging and resized, in proportion, from any edge or corner.
 * Its place and size are kept relative to the panel, so they hold when the
 * panel is resized.
 *
 * <p>While the pointer is over it a bar shows at the top, with buttons to
 * zoom, reset and close. The picture can be zoomed and moved about like the
 * one on display; once it is zoomed in, a drag on it does that, and the
 * window is moved by the bar.
 */
class PictureInPicture extends ZoomView {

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

    private static final int EDGE = 9, BUTTON = 24, BAR = 28, SMALLEST = 130 ;

    private enum Button {
        AREA( Glyph.CROP, "Zoom to an area: drag a box over it" ),
        ZOOM_OUT( Glyph.ZOOM_OUT, "Zoom out" ), ZOOM_IN( Glyph.ZOOM_IN, "Zoom in" ), RESET( Glyph.RESET, "Reset view" ), CLOSE( Glyph.CLOSE, "Close" ) ;

        final Glyph  glyph ;
        final String label ;

        Button( Glyph glyph, String label ) {
            this.glyph = glyph ;
            this.label = label ;
        }
    }

    private final Runnable onMoved, onClose ;
    private Place     place ;
    private boolean   hovered ;
    private int       zoneX, zoneY ;           // which edges are being dragged: -1 left/top, 0 none, 1 right/bottom
    private Point     from ;                   // where the drag began, on the panel
    private Rectangle was ;

    /**
     * @param onMoved called when the user has moved or resized it
     * @param onLook  called when the user has zoomed or moved the picture in it
     * @param onClose called when its close button is pressed
     */
    PictureInPicture( ImageStore store, Place place, Runnable onMoved, Runnable onLook, Runnable onClose ) {
        super( store, onLook, null ) ;             // an area drawn on it is zoomed to
        this.place   = place ;
        this.onMoved = onMoved ;
        this.onClose = onClose ;
        MouseAdapter m = new MouseAdapter() {
            @Override
            public void mousePressed( MouseEvent e ) {
                if( e.isPopupTrigger() || e.getButton() != MouseEvent.BUTTON1 ) return ;
                Button b = button( e.getPoint() ) ;
                if( b != null ) {
                    press( b ) ;
                    return ;
                }
                setEdges( e.getPoint() ) ;
                if( ( canPan() || isSelecting() ) && pansFrom( e.getPoint() ) ) return ;       // the picture moves, not the window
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
                setEdges( e.getPoint() ) ;
                Button b = button( e.getPoint() ) ;
                boolean inside = pansFrom( e.getPoint() ) ;
                if( isSelecting() && inside ) {
                    setCursor( Cursor.getPredefinedCursor( Cursor.CROSSHAIR_CURSOR ) ) ;
                    return ;
                }
                boolean hand = b != null || canPan() && inside ;
                setCursor( Cursor.getPredefinedCursor( hand ? Cursor.HAND_CURSOR : cursor() ) ) ;
                setToolTipText( b == null ? null : b.label ) ;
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

    private void press( Button b ) {
        switch( b ) {
            case AREA     -> setSelecting( !isSelecting() ) ;
            case ZOOM_OUT -> zoom( -1 ) ;
            case ZOOM_IN  -> zoom( 1 ) ;
            case RESET    -> setLook( Look.WHOLE ) ;
            case CLOSE    -> onClose.run() ;
        }
    }

    /** The button under a point; null for none. */
    private Button button( Point p ) {
        for( Button b : Button.values() ) if( box( b ).contains( p ) ) return b ;
        return null ;
    }

    private Rectangle box( Button b ) {
        return new Rectangle( getWidth() - 4 - BUTTON * ( Button.values().length - b.ordinal() ), 2, BUTTON, BUTTON ) ;
    }

    /** Away from the bar and the edges, which are for the window. */
    @Override
    boolean pansFrom( Point p ) {
        return p.y >= BAR && p.y < getHeight() - EDGE && p.x >= EDGE && p.x < getWidth() - EDGE ;
    }

    private Point onPanel( MouseEvent e ) {
        return new Point( e.getX() + getX(), e.getY() + getY() ) ;
    }

    private void setEdges( Point p ) {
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
            g.setColor( new Color( 0, 0, 0, 165 ) ) ;
            g.fillRect( 0, 0, getWidth(), BAR ) ;
            for( Button b : Button.values() ) {
                boolean on = b == Button.CLOSE || b == Button.AREA || ( b == Button.ZOOM_IN ? getLook().zoom() < MAX : getLook().zoom() > 1 ) ;
                g.setComposite( AlphaComposite.SrcOver.derive( on ? 1f : 0.35f ) ) ;
                Rectangle c = box( b ) ;
                Icons.of( b.glyph, Color.WHITE ).paintIcon( this, g, c.x + 4, c.y + 4 ) ;
            }
            g.setComposite( AlphaComposite.SrcOver ) ;
            if( getWidth() > 190 ) {
                g.setRenderingHint( RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON ) ;
                g.setFont( UIManager.getFont( "Label.font" ) ) ;
                g.setColor( Color.WHITE ) ;
                g.drawString( Math.round( getLook().zoom() * 100 ) + "%", 10, 19 ) ;
            }
        }
        g.dispose() ;
    }
}
