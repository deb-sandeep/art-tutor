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
import java.util.ArrayList ;
import java.util.List ;
import java.util.function.BooleanSupplier ;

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

        String toText() {
            return x + "," + y + "," + width ;
        }

        static Place parse( String text, Place fallback ) {
            try {
                String[] p = text.split( "," ) ;
                return new Place( Double.parseDouble( p[0] ), Double.parseDouble( p[1] ), Double.parseDouble( p[2] ) ) ;
            }
            catch( RuntimeException e ) {
                return fallback ;
            }
        }

        static Place of( Rectangle r, int panelWidth, int panelHeight ) {
            return new Place( r.x / Math.max( 1.0, panelWidth - r.width ), r.y / Math.max( 1.0, panelHeight - r.height ),
                              r.width / Math.max( 1.0, panelWidth ) ) ;
        }
    }

    static final int BAR = 28 ;
    private static final int EDGE = 9, BUTTON = 24, SMALLEST = 130 ;

    /** A button in the bar. @param on whether it can be pressed now */
    record Tool( Glyph glyph, String label, BooleanSupplier on, Runnable press ) {}

    private final List<Tool> own ;
    private final Tool area  = new Tool( Glyph.CROP,     "Zoom to an area: drag a box over it", () -> true, () -> setSelecting( !isSelecting() ) ),
                       out   = new Tool( Glyph.ZOOM_OUT, "Zoom out",   () -> getLook().zoom() > 1,   () -> zoom( -1 ) ),
                       in    = new Tool( Glyph.ZOOM_IN,  "Zoom in",    () -> getLook().zoom() < MAX, () -> zoom( 1 ) ),
                       reset = new Tool( Glyph.RESET,    "Reset view", () -> getLook().zoom() > 1,   () -> setLook( Look.WHOLE ) ),
                       close = new Tool( Glyph.CLOSE,    "Close",      () -> true, () -> PictureInPicture.this.onClose.run() ) ;
    private String label = "" ;
    private Tool   pressed ;                   // the button under a press that hasn't become a drag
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
     * @param own     buttons of its own, before those every small window has
     */
    PictureInPicture( ImageStore store, Place place, Runnable onMoved, Runnable onLook, Runnable onClose, List<Tool> own ) {
        super( store, onLook, null ) ;             // an area drawn on it is zoomed to
        this.own     = own ;
        this.place   = place ;
        this.onMoved = onMoved ;
        this.onClose = onClose ;
        MouseAdapter m = new MouseAdapter() {
            @Override
            public void mousePressed( MouseEvent e ) {
                if( e.isPopupTrigger() || e.getButton() != MouseEvent.BUTTON1 ) return ;
                if( getParent().getComponentZOrder( PictureInPicture.this ) > 0 ) {
                    getParent().setComponentZOrder( PictureInPicture.this, 0 ) ;      // to the front
                    getParent().repaint() ;
                }
                Tool b = button( e.getPoint() ) ;
                pressed = b ;
                setEdges( e.getPoint() ) ;
                if( b != null ) zoneX = zoneY = 0 ;
                if( ( canPan() || isSelecting() ) && pansFrom( e.getPoint() ) ) return ;       // the picture moves, not the window
                from = onPanel( e ) ;
                was  = getBounds() ;
            }

            @Override
            public void mouseDragged( MouseEvent e ) {
                if( from == null ) return ;
                Point p = onPanel( e ) ;
                if( pressed != null && p.distance( from ) < 5 ) return ;
                pressed = null ;                      // the bar was meant, not the button
                drag( p.x - from.x, p.y - from.y ) ;
            }

            @Override
            public void mouseReleased( MouseEvent e ) {
                if( from == null ) return ;
                boolean changed = !was.equals( getBounds() ) ;
                from = null ;
                if( pressed != null && pressed.on().getAsBoolean() ) pressed.press().run() ;
                pressed = null ;
                if( changed ) PictureInPicture.this.onMoved.run() ;
            }

            @Override
            public void mouseMoved( MouseEvent e ) {
                setEdges( e.getPoint() ) ;
                Tool b = button( e.getPoint() ) ;
                boolean inside = pansFrom( e.getPoint() ) ;
                if( isSelecting() && inside ) {
                    setCursor( Cursor.getPredefinedCursor( Cursor.CROSSHAIR_CURSOR ) ) ;
                    return ;
                }
                boolean hand = b != null || canPan() && inside ;
                setCursor( Cursor.getPredefinedCursor( hand ? Cursor.HAND_CURSOR : cursor() ) ) ;
                setToolTipText( b == null ? null : b.label() ) ;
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

    /** Clear of the bar. */
    @Override
    protected int markTop() {
        return hovered ? BAR : 0 ;
    }

    /** Names what it shows, in the bar. */
    void setLabel( String s ) {
        label = s ;
        repaint() ;
    }

    /** The buttons there is room for. A narrow window does without those that are also on the wheel and the right-click menu. */
    private List<Tool> tools() {
        int room = ( getWidth() - 8 ) / BUTTON - 1 ;
        List<Tool> l = new ArrayList<>( own.subList( 0, Math.min( own.size(), room ) ) ) ;
        room -= l.size() ;
        if( room >= 1 ) l.add( area ) ;
        if( room >= 4 ) l.addAll( List.of( out, in ) ) ;
        if( room >= 2 ) l.add( reset ) ;
        l.add( close ) ;
        return l ;
    }

    /** The button under a point; null for none. */
    private Tool button( Point p ) {
        List<Tool> l = tools() ;
        for( int i = 0; i < l.size(); i++ ) if( box( i, l.size() ).contains( p ) ) return l.get( i ) ;
        return null ;
    }

    private Rectangle box( int i, int of ) {
        return new Rectangle( getWidth() - 4 - BUTTON * ( of - i ), 2, BUTTON, BUTTON ) ;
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
            List<Tool> l = tools() ;
            for( int i = 0; i < l.size(); i++ ) {
                g.setComposite( AlphaComposite.SrcOver.derive( l.get( i ).on().getAsBoolean() ? 1f : 0.35f ) ) ;
                Rectangle c = box( i, l.size() ) ;
                Icons.of( l.get( i ).glyph(), Color.WHITE ).paintIcon( this, g, c.x + 4, c.y + 4 ) ;
            }
            g.setComposite( AlphaComposite.SrcOver ) ;
            g.setRenderingHint( RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON ) ;
            g.setFont( UIManager.getFont( "Label.font" ) ) ;
            g.setColor( Color.WHITE ) ;
            String zoom = Math.round( getLook().zoom() * 100 ) + "%" ;
            int room = box( 0, l.size() ).x - 16 ;
            for( String s : label.isEmpty() ? new String[]{ zoom } : getLook().zoom() > 1 ? new String[]{ label + " · " + zoom, zoom } : new String[]{ label } ) {
                if( g.getFontMetrics().stringWidth( s ) > room ) continue ;
                g.drawString( s, 10, 19 ) ;
                break ;
            }
        }
        g.dispose() ;
    }
}
