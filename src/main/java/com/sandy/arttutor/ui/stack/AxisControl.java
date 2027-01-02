package com.sandy.arttutor.ui.stack;

import javax.swing.JComponent ;
import java.awt.BasicStroke ;
import java.awt.Color ;
import java.awt.Cursor ;
import java.awt.FontMetrics ;
import java.awt.Graphics ;
import java.awt.Graphics2D ;
import java.awt.Point ;
import java.awt.RenderingHints ;
import java.awt.event.MouseAdapter ;
import java.awt.event.MouseEvent ;
import java.awt.geom.Ellipse2D ;
import java.awt.geom.Line2D ;
import java.util.ArrayList ;
import java.util.Comparator ;
import java.util.List ;

/**
 * The stack's axes in a corner of the view, as 3D programs have them: they
 * turn with the stack, dragging them turns it, and a click on the end of one
 * looks along it. X goes to the right, Y up, and Z through the panes to the
 * one painted last.
 */
final class AxisControl extends JComponent {

    static final int SIZE = 108 ;
    private static final double LONG = 36, BALL = 9, TURN = 0.02 ;     // radians for a dot

    /** The end of an axis. @param near how far it points to the eye, -1 to 1 */
    record End( Axis axis, double x, double y, double near ) {}

    enum Axis {
        RIGHT( "X", 0xD64545, "From the right" ), LEFT( null, 0xD64545, "From the left" ),
        TOP( "Y", 0x3F9142, "From above" ), BOTTOM( null, 0x3F9142, "From below" ),
        FRONT( "Z", 0x2F6FDE, "From the front" ) ;

        private final String label, tip ;
        private final Color  color ;

        Axis( String label, int color, String tip ) {
            this.label = label ;
            this.color = new Color( color ) ;
            this.tip   = tip ;
        }
    }

    private final StackView view ;
    private Axis    over ;
    private boolean inside, held ;

    AxisControl( StackView view ) {
        this.view = view ;
        setSize( SIZE, SIZE ) ;
        setToolTipText( "" ) ;
        setCursor( Cursor.getPredefinedCursor( Cursor.MOVE_CURSOR ) ) ;
        MouseAdapter m = new MouseAdapter() {
            private Point   from ;
            private boolean moved ;

            @Override
            public void mousePressed( MouseEvent e ) {
                if( e.isPopupTrigger() || e.getButton() != MouseEvent.BUTTON1 ) return ;
                from  = e.getPoint() ;
                moved = false ;
                held  = true ;
                repaint() ;
            }

            @Override
            public void mouseDragged( MouseEvent e ) {
                if( from == null || !moved && from.distance( e.getPoint() ) < 3 ) return ;
                moved = true ;
                view.orbit( ( e.getX() - from.x ) * TURN, -( e.getY() - from.y ) * TURN ) ;
                from = e.getPoint() ;
            }

            @Override
            public void mouseReleased( MouseEvent e ) {
                if( from == null ) return ;
                from = null ;
                held = false ;
                repaint() ;
                if( moved ) return ;
                Axis a = at( e.getPoint() ) ;
                if( a != null )                    view.lookFrom( a ) ;
                else if( e.getClickCount() == 2 )  view.resetView() ;
            }

            @Override
            public void mouseMoved( MouseEvent e ) {
                hover( true, at( e.getPoint() ) ) ;
            }

            @Override
            public void mouseExited( MouseEvent e ) {
                hover( false, null ) ;
            }
        } ;
        addMouseListener( m ) ;
        addMouseMotionListener( m ) ;
    }

    private void hover( boolean in, Axis a ) {
        if( in == inside && a == over ) return ;
        inside = in ;
        over   = a ;
        setCursor( Cursor.getPredefinedCursor( a == null ? Cursor.MOVE_CURSOR : Cursor.HAND_CURSOR ) ) ;
        repaint() ;
    }

    /** Only the round part is the control; the stack can be dragged beside it. */
    @Override
    public boolean contains( int x, int y ) {
        return Math.hypot( x - SIZE / 2.0, y - SIZE / 2.0 ) <= SIZE / 2.0 ;
    }

    /** The ends of the axes for a turn of the stack, those further away first. They lie as in {@link Camera}. */
    static List<End> ends( double yaw, double pitch ) {
        double cosY = Math.cos( yaw ), sinY = Math.sin( yaw ), cosP = Math.cos( pitch ), sinP = Math.sin( pitch ) ;
        List<End> l = new ArrayList<>( List.of(
            new End( Axis.RIGHT,  cosY,  sinY * sinP,  -sinY * cosP ),
            new End( Axis.LEFT,   -cosY, -sinY * sinP, sinY * cosP ),
            new End( Axis.TOP,    0,     -cosP,        -sinP ),
            new End( Axis.BOTTOM, 0,     cosP,         sinP ),
            new End( Axis.FRONT,  sinY,  -cosY * sinP, cosY * cosP ) ) ) ;
        l.sort( Comparator.comparingDouble( End::near ) ) ;
        return l ;
    }

    private Axis at( Point p ) {
        Axis found = null ;
        for( End e : ends( view.getYaw(), view.getPitch() ) ) {
            if( Math.hypot( p.x - SIZE / 2.0 - e.x() * LONG, p.y - SIZE / 2.0 - e.y() * LONG ) <= BALL + 1 ) found = e.axis() ;      // the nearest is last
        }
        return found ;
    }

    @Override
    public String getToolTipText( MouseEvent e ) {
        Axis a = at( e.getPoint() ) ;
        return a != null ? a.tip : "Drag to turn the stack, click the end of an axis to look along it, double-click to reset the view" ;
    }

    @Override
    protected void paintComponent( Graphics g0 ) {
        Graphics2D g = (Graphics2D) g0 ;
        g.setRenderingHint( RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON ) ;
        g.setRenderingHint( RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON ) ;
        g.setRenderingHint( RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE ) ;
        g.setColor( new Color( 255, 255, 255, inside || held ? 215 : 130 ) ) ;
        g.fill( new Ellipse2D.Double( 1, 1, SIZE - 2, SIZE - 2 ) ) ;
        g.setColor( new Color( 0, 0, 0, inside || held ? 70 : 35 ) ) ;
        g.draw( new Ellipse2D.Double( 1, 1, SIZE - 2, SIZE - 2 ) ) ;
        double c = SIZE / 2.0 ;
        g.setFont( getFont().deriveFont( java.awt.Font.BOLD, 11f ) ) ;
        FontMetrics f = g.getFontMetrics() ;
        for( End e : ends( view.getYaw(), view.getPitch() ) ) {
            Axis a = e.axis() ;
            double x = c + e.x() * LONG, y = c + e.y() * LONG, r = a.label == null ? BALL - 2.5 : BALL ;
            Color in = e.near() < -0.05 ? mix( a.color, 0.35 ) : a.color ;        // paler as it points away
            g.setColor( in ) ;
            if( a.label != null ) {
                g.setStroke( new BasicStroke( 2.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND ) ) ;
                g.draw( new Line2D.Double( c, c, x, y ) ) ;
            }
            Ellipse2D ball = new Ellipse2D.Double( x - r, y - r, 2 * r, 2 * r ) ;
            g.setColor( a.label == null ? mix( a.color, 0.75 ) : in ) ;
            g.fill( ball ) ;
            g.setStroke( new BasicStroke( a == over ? 2.5f : 1.3f ) ) ;
            g.setColor( a == over ? Color.BLACK : in ) ;
            g.draw( ball ) ;
            if( a.label == null ) continue ;
            g.setColor( Color.WHITE ) ;
            g.drawString( a.label, (float) ( x - f.stringWidth( a.label ) / 2.0 ), (float) ( y + ( f.getAscent() - f.getDescent() ) / 2.0 ) ) ;
        }
    }

    private static Color mix( Color c, double white ) {
        return new Color( (int) ( c.getRed() + ( 255 - c.getRed() ) * white ), (int) ( c.getGreen() + ( 255 - c.getGreen() ) * white ), (int) ( c.getBlue() + ( 255 - c.getBlue() ) * white ) ) ;
    }
}
