package com.sandy.arttutor.ui.wizard;

import com.sandy.arttutor.core.Pt ;
import com.sandy.arttutor.core.Quad ;
import com.sandy.arttutor.ui.theme.UiKeys ;

import javax.swing.JComponent ;
import java.awt.BasicStroke ;
import java.awt.Color ;
import java.awt.Cursor ;
import java.awt.Dimension ;
import java.awt.Graphics ;
import java.awt.Graphics2D ;
import java.awt.RenderingHints ;
import java.awt.event.KeyAdapter ;
import java.awt.event.KeyEvent ;
import java.awt.event.MouseAdapter ;
import java.awt.event.MouseEvent ;
import java.awt.geom.Ellipse2D ;
import java.awt.geom.Path2D ;
import java.awt.image.BufferedImage ;
import java.util.function.Consumer ;

/**
 * A video frame with four corners to drag to the paper's. The corner being
 * worked on is shown enlarged in a round loupe, and the arrow keys move it
 * a pixel at a time.
 */
class CropCanvas extends JComponent {

    private static final int PAD = 10, GRAB = 18, LOUPE = 170, ZOOM = 7 ;

    private final Consumer<Quad> onChange ;
    private BufferedImage image ;
    private Quad          quad ;
    private int           corner = -1 ;   // the one being worked on
    private boolean       dragging, changed ;
    private double        dx, dy ;        // from the pointer to the corner, so that it doesn't jump when grabbed

    /** @param onChange takes the corners after each change by the user (once per drag) */
    CropCanvas( Consumer<Quad> onChange ) {
        this.onChange = onChange ;
        setFocusable( true ) ;
        setPreferredSize( new Dimension( 760, 440 ) ) ;
        MouseAdapter m = new MouseAdapter() {
            @Override
            public void mousePressed( MouseEvent e ) {
                requestFocusInWindow() ;
                if( quad == null || e.getButton() != MouseEvent.BUTTON1 ) return ;
                corner = near( e ) ;
                if( corner >= 0 ) {
                    Pt c = quad.corners().get( corner ) ;
                    dx = c.x() - toImage( e.getX(), left() ) ;
                    dy = c.y() - toImage( e.getY(), top() ) ;
                    dragging = true ;
                }
                repaint() ;
            }

            @Override
            public void mouseDragged( MouseEvent e ) {
                if( !dragging ) return ;
                moveTo( toImage( e.getX(), left() ) + dx, toImage( e.getY(), top() ) + dy ) ;
            }

            @Override
            public void mouseReleased( MouseEvent e ) {
                dragging = false ;
                if( changed ) {
                    changed = false ;
                    onChange.accept( quad ) ;
                }
                repaint() ;
            }

            @Override
            public void mouseMoved( MouseEvent e ) {
                setCursor( Cursor.getPredefinedCursor( quad != null && near( e ) >= 0 ? Cursor.CROSSHAIR_CURSOR : Cursor.DEFAULT_CURSOR ) ) ;
            }
        } ;
        addMouseListener( m ) ;
        addMouseMotionListener( m ) ;
        addKeyListener( new KeyAdapter() {
            @Override
            public void keyPressed( KeyEvent e ) {
                if( corner < 0 || quad == null || dragging ) return ;
                double by = e.isShiftDown() ? 10 : 1 ;
                Pt c = quad.corners().get( corner ) ;
                switch( e.getKeyCode() ) {
                    case KeyEvent.VK_LEFT  -> moveTo( c.x() - by, c.y() ) ;
                    case KeyEvent.VK_RIGHT -> moveTo( c.x() + by, c.y() ) ;
                    case KeyEvent.VK_UP    -> moveTo( c.x(), c.y() - by ) ;
                    case KeyEvent.VK_DOWN  -> moveTo( c.x(), c.y() + by ) ;
                    default -> { return ; }
                }
                e.consume() ;
                if( changed ) {
                    changed = false ;
                    onChange.accept( quad ) ;
                }
            }
        } ) ;
    }

    void show( BufferedImage i, Quad q ) {
        if( i != image ) corner = -1 ;
        image = i ;
        quad  = q ;
        dragging = changed = false ;
        repaint() ;
    }

    private void moveTo( double x, double y ) {
        Quad q = quad.with( corner, new Pt( clamp( x, image.getWidth() ), clamp( y, image.getHeight() ) ) ) ;
        if( !q.isUsable() ) return ;            // corners may not cross
        quad    = q ;
        changed = true ;
        repaint() ;
    }

    private static double clamp( double v, double max ) {
        return Math.max( 0, Math.min( max, v ) ) ;
    }

    private int near( MouseEvent e ) {
        int best = -1 ;
        double d = GRAB ;
        for( int i = 0; i < 4; i++ ) {
            Pt c = quad.corners().get( i ) ;
            double x = Math.hypot( left() + c.x() * scale() - e.getX(), top() + c.y() * scale() - e.getY() ) ;
            if( x < d ) {
                d    = x ;
                best = i ;
            }
        }
        return best ;
    }

    double scale() {
        return image == null ? 1 : Math.max( 0.01, Math.min( ( getWidth() - 2.0 * PAD ) / image.getWidth(), ( getHeight() - 2.0 * PAD ) / image.getHeight() ) ) ;
    }

    double left() { return image == null ? 0 : ( getWidth()  - image.getWidth()  * scale() ) / 2 ; }
    double top()  { return image == null ? 0 : ( getHeight() - image.getHeight() * scale() ) / 2 ; }

    private double toImage( int v, double origin ) {
        return ( v - origin ) / scale() ;
    }

    @Override
    protected void paintComponent( Graphics g0 ) {
        Graphics2D g = (Graphics2D) g0.create() ;
        try {
            g.setColor( UiKeys.color( UiKeys.EASEL ) ) ;
            g.fillRect( 0, 0, getWidth(), getHeight() ) ;
            if( image == null ) return ;
            g.setRenderingHint( RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON ) ;
            g.setRenderingHint( RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE ) ;
            g.setRenderingHint( RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR ) ;
            Graphics2D p = (Graphics2D) g.create() ;
            p.translate( left(), top() ) ;
            p.scale( scale(), scale() ) ;
            p.drawImage( image, 0, 0, null ) ;
            p.dispose() ;
            if( quad == null ) return ;
            Path2D shape = outline( left(), top(), scale() ) ;
            java.awt.geom.Area outside = new java.awt.geom.Area( new java.awt.geom.Rectangle2D.Double(
                    left(), top(), image.getWidth() * scale(), image.getHeight() * scale() ) ) ;
            outside.subtract( new java.awt.geom.Area( shape ) ) ;
            g.setColor( new Color( 0, 0, 0, 110 ) ) ;
            g.fill( outside ) ;
            g.setColor( UiKeys.color( UiKeys.CROP_LINE ) ) ;
            g.setStroke( new BasicStroke( 1.5f ) ) ;
            g.draw( shape ) ;
            for( int i = 0; i < 4; i++ ) {
                Pt c = quad.corners().get( i ) ;
                double r = i == corner ? 8 : 6 ;
                Ellipse2D o = new Ellipse2D.Double( left() + c.x() * scale() - r, top() + c.y() * scale() - r, 2 * r, 2 * r ) ;
                g.setColor( new Color( 255, 255, 255, i == corner ? 60 : 160 ) ) ;
                g.fill( o ) ;
                g.setColor( UiKeys.color( UiKeys.CROP_LINE ) ) ;
                g.setStroke( new BasicStroke( 2f ) ) ;
                g.draw( o ) ;
            }
            if( corner >= 0 ) loupe( g ) ;
        }
        finally {
            g.dispose() ;
        }
    }

    private Path2D outline( double x, double y, double s ) {
        Path2D p = new Path2D.Double() ;
        for( Pt c : quad.corners() ) {
            if( p.getCurrentPoint() == null ) p.moveTo( x + c.x() * s, y + c.y() * s ) ;
            else p.lineTo( x + c.x() * s, y + c.y() * s ) ;
        }
        p.closePath() ;
        return p ;
    }

    /** The corner enlarged, drawn inside the paper next to it, where it hides nothing that matters. */
    private void loupe( Graphics2D g ) {
        Pt c = quad.corners().get( corner ) ;
        double cx = left() + c.x() * scale() + ( corner == 0 || corner == 3 ? 1 : -1 ) * ( LOUPE / 2.0 + 30 ) ;
        double cy = top()  + c.y() * scale() + ( corner < 2 ? 1 : -1 ) * ( LOUPE / 2.0 + 30 ) ;
        Ellipse2D rim = new Ellipse2D.Double( cx - LOUPE / 2.0, cy - LOUPE / 2.0, LOUPE, LOUPE ) ;
        Graphics2D l = (Graphics2D) g.create() ;
        l.clip( rim ) ;
        l.setColor( Color.BLACK ) ;
        l.fill( rim ) ;
        l.setRenderingHint( RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR ) ;
        double z = Math.max( ZOOM, scale() * 3 ) ;
        Graphics2D p = (Graphics2D) l.create() ;
        p.translate( cx - c.x() * z, cy - c.y() * z ) ;
        p.scale( z, z ) ;
        p.drawImage( image, 0, 0, null ) ;
        p.dispose() ;
        l.setColor( UiKeys.color( UiKeys.CROP_LINE ) ) ;
        l.setStroke( new BasicStroke( 1f ) ) ;
        l.draw( outline( cx - c.x() * z, cy - c.y() * z, z ) ) ;
        l.dispose() ;
        g.setColor( Color.WHITE ) ;
        g.setStroke( new BasicStroke( 3f ) ) ;
        g.draw( rim ) ;
    }
}
