package com.sandy.arttutor.ui.common;

import com.sandy.arttutor.ui.theme.UiKeys ;

import javax.swing.JComponent ;
import java.awt.BasicStroke ;
import java.awt.Cursor ;
import java.awt.Dimension ;
import java.awt.FontMetrics ;
import java.awt.Graphics ;
import java.awt.Graphics2D ;
import java.awt.Rectangle ;
import java.awt.RenderingHints ;
import java.awt.event.MouseAdapter ;
import java.awt.event.MouseEvent ;
import java.awt.image.BufferedImage ;
import java.io.File ;

/**
 * Shows one picture file as large as fits, in proportion and centred. While
 * the next picture is being read the last one stays, so nothing flashes.
 */
public class PictureView extends JComponent {

    /** Draws over the picture; the graphics' origin is its top-left corner. */
    @FunctionalInterface
    public interface Overlay {
        void paint( Graphics2D g, int width, int height ) ;
    }

    private static final int OUTLINE = 3, GAP = 2 ;

    private final ImageStore store ;
    private BufferedImage image ;
    private String        message ;
    private File          file ;
    private Overlay       overlay ;
    private boolean       chosen, hovered ;
    private Runnable      onClick ;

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

    /** Outlines the picture. */
    public void setChosen( boolean b ) {
        chosen = b ;
        repaint() ;
    }

    /** Makes the picture clickable. */
    public void setOnClick( Runnable r ) {
        onClick = r ;
        setCursor( Cursor.getPredefinedCursor( Cursor.HAND_CURSOR ) ) ;
        MouseAdapter m = new MouseAdapter() {
            @Override public void mousePressed( MouseEvent e ) {
                if( e.getButton() == MouseEvent.BUTTON1 && !e.isPopupTrigger() && picture().contains( e.getPoint() ) ) onClick.run() ;
            }
            @Override public void mouseEntered( MouseEvent e ) { hovered = true ;  repaint() ; }
            @Override public void mouseExited( MouseEvent e )  { hovered = false ; repaint() ; }
        } ;
        addMouseListener( m ) ;
    }

    /** Width over height of the picture; a guess until it is read. */
    public double aspect() {
        return image == null ? 1.7 : image.getWidth() / (double) image.getHeight() ;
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
            g.drawImage( image, r.x, r.y, r.width, r.height, null ) ;
            if( overlay != null ) {
                Graphics2D o = (Graphics2D) g.create( r.x, r.y, r.width, r.height ) ;
                overlay.paint( o, r.width, r.height ) ;
                o.dispose() ;
            }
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
