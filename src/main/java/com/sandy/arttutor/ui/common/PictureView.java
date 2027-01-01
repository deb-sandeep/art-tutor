package com.sandy.arttutor.ui.common;

import com.sandy.arttutor.ui.theme.UiKeys ;

import javax.swing.JComponent ;
import java.awt.BasicStroke ;
import java.awt.Cursor ;
import java.awt.Dimension ;
import java.awt.FontMetrics ;
import java.awt.Graphics ;
import java.awt.Graphics2D ;
import java.awt.GraphicsConfiguration ;
import java.awt.Rectangle ;
import java.awt.RenderingHints ;
import java.awt.event.MouseAdapter ;
import java.awt.event.MouseEvent ;
import java.awt.image.BufferedImage ;
import java.awt.image.VolatileImage ;
import java.io.File ;

/**
 * Shows one picture file as large as fits, in proportion and centred. While
 * the next picture is being read the last one stays, so nothing flashes.
 */
public class PictureView extends JComponent {

    /** A part of a picture, as shares of its width and height, so that it is the same part of every picture. */
    public record Zone( double x, double y, double width, double height ) {

        public static final Zone ALL = new Zone( 0, 0, 1, 1 ) ;

        public Zone {
            if( !( x >= 0 && y >= 0 && width > 0 && height > 0 && x + width <= 1.000001 && y + height <= 1.000001 ) ) {
                throw new IllegalArgumentException( "not a part of a picture" ) ;
            }
        }

        public String toText() {
            return x + "," + y + "," + width + "," + height ;
        }

        /** @return ALL if the text isn't a zone */
        public static Zone parse( String text ) {
            try {
                String[] p = text.split( "," ) ;
                return new Zone( Double.parseDouble( p[0] ), Double.parseDouble( p[1] ), Double.parseDouble( p[2] ), Double.parseDouble( p[3] ) ) ;
            }
            catch( RuntimeException e ) {
                return ALL ;
            }
        }
    }

    /** Draws over the picture; the graphics' origin is its top-left corner, which a zone may leave out of sight. */
    @FunctionalInterface
    public interface Overlay {
        void paint( Graphics2D g, int width, int height ) ;
    }

    /** Moved further than this while pressed, the mouse is dragging, not clicking. */
    public static final int DRAG = 6 ;
    private static final int OUTLINE = 3, GAP = 2 ;

    private final ImageStore store ;
    private BufferedImage image ;
    private String        message ;
    private File          file ;
    private Overlay       overlay ;
    private Zone          zone = Zone.ALL ;
    private boolean       chosen, hovered, marked ;
    private Runnable      onClick ;
    private boolean       moving ;
    private VolatileImage onCard ;             // the moving picture, in the graphics card's memory

    public PictureView( ImageStore store ) {
        this.store = store ;
        setPreferredSize( new Dimension( 320, 200 ) ) ;
        setMinimumSize( new Dimension( 60, 40 ) ) ;
    }

    /** @param f the picture to show; null for none */
    public void setFile( File f ) {
        file = f ;
        if( f == null ) {
            image   = null ;
            message = null ;
            repaint() ;
            return ;
        }
        ImageStore.Loaded l = store.get( f, () -> { if( f.equals( file ) ) setFile( f ) ; } ) ;
        if( l == null ) return ;
        image   = l.image() ;
        message = l.problem() ;
        revalidate() ;
        repaint() ;
    }

    /** Shows a picture that isn't in a file; null for none. */
    public void setImage( BufferedImage i ) {
        file    = null ;
        message = null ;
        image   = i ;
        repaint() ;
    }

    /**
     * For pictures that change many times a second: the graphics card then
     * does the scaling, several times faster though a little less finely.
     */
    public void setMoving( boolean b ) {
        moving = b ;
        if( !b && onCard != null ) {
            onCard.flush() ;
            onCard = null ;
        }
    }

    private void drawMoving( Graphics2D g, int w, int h ) {
        GraphicsConfiguration c = getGraphicsConfiguration() ;
        g.setRenderingHint( RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR ) ;
        for( int tries = 0; c != null && tries < 3; tries++ ) {
            if( onCard == null || onCard.getWidth() != image.getWidth() || onCard.getHeight() != image.getHeight()
                || onCard.validate( c ) == VolatileImage.IMAGE_INCOMPATIBLE ) {
                if( onCard != null ) onCard.flush() ;
                onCard = c.createCompatibleVolatileImage( image.getWidth(), image.getHeight() ) ;
                onCard.validate( c ) ;
            }
            Graphics2D o = onCard.createGraphics() ;
            o.drawImage( image, 0, 0, null ) ;
            o.dispose() ;
            g.drawImage( onCard, 0, 0, w, h, null ) ;
            if( !onCard.contentsLost() ) return ;
        }
        g.drawImage( image, 0, 0, w, h, null ) ;
    }

    /** Text shown in place of a picture. */
    public void setMessage( String text ) {
        file    = null ;
        image   = null ;
        message = text ;
        repaint() ;
    }

    public BufferedImage getImage() {
        return image ;
    }

    public void setOverlay( Overlay o ) {
        overlay = o ;
        repaint() ;
    }

    /** Shows only this part of the picture, as if there were no more to it. */
    public void setZone( Zone z ) {
        zone = z ;
        revalidate() ;
        repaint() ;
    }

    public Zone getZone() {
        return zone ;
    }

    /** Marks the picture as bookmarked. */
    public void setMarked( boolean b ) {
        if( b == marked ) return ;
        marked = b ;
        repaint() ;
    }

    /** How far down the bookmark's ribbon hangs from. */
    protected int markTop() {
        return 0 ;
    }

    /** Outlines the picture. */
    public void setChosen( boolean b ) {
        chosen = b ;
        repaint() ;
    }

    /** Makes the picture clickable, or changes what a click does. */
    public void setOnClick( Runnable r ) {
        boolean already = onClick != null ;
        onClick = r ;
        if( already ) return ;
        setCursor( Cursor.getPredefinedCursor( Cursor.HAND_CURSOR ) ) ;
        MouseAdapter m = new MouseAdapter() {
            private java.awt.Point from ;
            @Override public void mousePressed( MouseEvent e ) {
                from = e.getButton() == MouseEvent.BUTTON1 && !e.isPopupTrigger() && picture().contains( e.getPoint() ) ? e.getPoint() : null ;
            }
            @Override public void mouseReleased( MouseEvent e ) {
                if( from != null && from.distance( e.getPoint() ) <= DRAG ) onClick.run() ;
                from = null ;
            }
            @Override public void mouseEntered( MouseEvent e ) { hovered = true ;  repaint() ; }
            @Override public void mouseExited( MouseEvent e )  { hovered = false ; repaint() ; }
        } ;
        addMouseListener( m ) ;
    }

    /** Width over height of what is shown of the picture; a guess until it is read. */
    public double aspect() {
        double whole = image == null ? 1.7 : image.getWidth() / (double) image.getHeight() ;
        return whole * zone.width() / zone.height() ;
    }

    /** Where the picture is drawn. Clickable pictures leave room for the outline. */
    public Rectangle picture() {
        int m = onClick == null ? 0 : OUTLINE + GAP ;
        int w = Math.max( 1, getWidth() - 2 * m ), h = Math.max( 1, getHeight() - 2 * m ) ;
        double a = aspect() ;
        int pw = (int) Math.round( Math.min( w, h * a ) ), ph = (int) Math.round( Math.min( h, w / a ) ) ;
        return new Rectangle( ( getWidth() - pw ) / 2, ( getHeight() - ph ) / 2, Math.max( 1, pw ), Math.max( 1, ph ) ) ;
    }

    @Override
    protected void paintComponent( Graphics g0 ) {
        Graphics2D g = (Graphics2D) g0.create() ;
        try {
            g.setRenderingHint( RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON ) ;
            g.setRenderingHint( RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON ) ;
            if( image == null ) {
                if( message == null ) return ;
                g.setFont( getFont() != null ? getFont() : g.getFont() ) ;
                g.setColor( UiKeys.color( UiKeys.EASEL_TEXT ) ) ;
                FontMetrics f = g.getFontMetrics() ;
                String[] lines = message.split( "\n" ) ;
                int y = ( getHeight() - lines.length * f.getHeight() ) / 2 + f.getAscent() ;
                for( String s : lines ) {
                    g.drawString( s, Math.max( 4, ( getWidth() - f.stringWidth( s ) ) / 2 ), y ) ;
                    y += f.getHeight() ;
                }
                return ;
            }
            Rectangle r = picture() ;
            g.setRenderingHint( RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC ) ;
            Graphics2D o = (Graphics2D) g.create( r.x, r.y, r.width, r.height ) ;       // clips to the zone
            int w = (int) Math.round( r.width / zone.width() ), h = (int) Math.round( r.height / zone.height() ) ;
            o.translate( -(int) Math.round( zone.x() * w ), -(int) Math.round( zone.y() * h ) ) ;
            if( moving ) drawMoving( o, w, h ) ;
            else         o.drawImage( image, 0, 0, w, h, null ) ;
            if( overlay != null ) overlay.paint( o, w, h ) ;
            o.dispose() ;
            Rectangle seen = r.intersection( new Rectangle( getSize() ) ) ;
            if( marked ) Ribbon.paint( g, seen.x + seen.width, seen.y + markTop(), 16 ) ;
            if( chosen || hovered && onClick != null ) {
                g.setColor( UiKeys.color( chosen ? UiKeys.CHOSEN : UiKeys.HOVER ) ) ;
                g.setStroke( new BasicStroke( OUTLINE ) ) ;
                double d = GAP + OUTLINE / 2.0 ;
                g.draw( new java.awt.geom.Rectangle2D.Double( r.x - d, r.y - d, r.width + 2 * d, r.height + 2 * d ) ) ;
            }
        }
        finally {
            g.dispose() ;
        }
    }
}
