package com.sandy.arttutor.ui.stack;

import com.sandy.arttutor.image.GlassPane ;
import com.sandy.arttutor.ui.theme.UiKeys ;

import javax.swing.JComponent ;
import javax.swing.UIManager ;
import java.awt.Color ;
import java.awt.Cursor ;
import java.awt.Dimension ;
import java.awt.FontMetrics ;
import java.awt.Graphics ;
import java.awt.Graphics2D ;
import java.awt.Polygon ;
import java.awt.RenderingHints ;
import java.awt.event.MouseAdapter ;
import java.awt.event.MouseEvent ;
import java.util.Objects ;

/**
 * The deck seen from the edge, the paper at the left: a bar for each pane, as
 * high as it has paint, in its usual colour. The orange marker is where the
 * user stands, and the grey one the lowest pane that is there.
 */
final class DeckBar extends JComponent {

    private static final int NAMES = 15, MARKS = 9, SIDE = 9 ;

    private final StackView view ;
    private boolean bottom ;                  // the grey marker is being dragged

    DeckBar( StackView view ) {
        this.view = view ;
        setPreferredSize( new Dimension( 300, 62 ) ) ;
        setToolTipText( "" ) ;
        setCursor( Cursor.getPredefinedCursor( Cursor.HAND_CURSOR ) ) ;
        MouseAdapter m = new MouseAdapter() {
            @Override
            public void mousePressed( MouseEvent e ) {
                if( e.isPopupTrigger() || e.getButton() != MouseEvent.BUTTON1 || view.getPanes().isEmpty() ) return ;
                bottom = Math.abs( e.getX() - x( view.getFloor() ) ) <= 7 && e.getY() > getHeight() - MARKS - 6 ;
                if( e.isShiftDown() && !bottom ) {
                    view.chooseTo( cell( e.getX() ) ) ;
                    return ;
                }
                if( !bottom ) view.choose( -1 ) ;
                drag( e ) ;
            }

            @Override
            public void mouseDragged( MouseEvent e ) {
                if( e.isShiftDown() && !bottom ) {
                    view.chooseTo( cell( e.getX() ) ) ;
                    return ;
                }
                if( ( e.getModifiersEx() & MouseEvent.BUTTON1_DOWN_MASK ) != 0 && !view.getPanes().isEmpty() ) drag( e ) ;
            }

            @Override public void mouseMoved( MouseEvent e )  { view.setHover( cell( e.getX() ) ) ; }
            @Override public void mouseExited( MouseEvent e ) { view.setHover( -1 ) ; }
        } ;
        addMouseListener( m ) ;
        addMouseMotionListener( m ) ;
    }

    private void drag( MouseEvent e ) {
        if( bottom ) {
            view.setFloor( (int) Math.round( ( e.getX() - x( 0 ) ) / wide() ) ) ;
            return ;
        }
        int i = Math.max( -1, Math.min( view.getPanes().size() - 1, (int) Math.floor( ( e.getX() - x( 0 ) ) / wide() ) ) ) ;
        if( i + 1 != view.standing() || e.getID() == MouseEvent.MOUSE_PRESSED ) view.standAt( i ) ;
    }

    /** The paper's place is as wide as a pane's. */
    private double wide() {
        return ( getWidth() - 2.0 * SIDE ) / ( view.getPanes().size() + 1 ) ;
    }

    /** Where a pane begins. */
    private int x( int i ) {
        return (int) Math.round( SIDE + wide() * ( i + 1 ) ) ;
    }

    /** The pane at a place along the bar; -1 for none. */
    int cell( int at ) {
        int i = (int) Math.floor( ( at - x( 0 ) ) / wide() ) ;
        return i < 0 || i >= view.getPanes().size() ? -1 : i ;
    }

    @Override
    public String getToolTipText( MouseEvent e ) {
        int i = cell( e.getX() ) ;
        if( Math.abs( e.getX() - x( view.getFloor() ) ) <= 7 && e.getY() > getHeight() - MARKS - 6 ) return "Drag to take off the lowest panes" ;
        return i < 0 ? "The paper" : "Pane " + ( i + 1 ) + " · " + view.about( i ) + " (⇧-click to choose several)" ;
    }

    @Override
    protected void paintComponent( Graphics g0 ) {
        Graphics2D g = (Graphics2D) g0 ;
        g.setRenderingHint( RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON ) ;
        g.setRenderingHint( RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON ) ;
        int n = view.getPanes().size(), foot = getHeight() - MARKS, high = foot - NAMES - 3 ;
        g.setColor( new Color( 0xE9E9E9 ) ) ;
        g.fillRoundRect( SIDE, NAMES, getWidth() - 2 * SIDE, foot - NAMES, 4, 4 ) ;
        if( n == 0 ) return ;
        int top = view.standing() ;
        double most = 0.02 ;
        for( int i = 0; i < n; i++ ) if( view.paint( i ) != null ) most = Math.max( most, view.paint( i ).getCover() ) ;
        g.setFont( UIManager.getFont( "Label.font" ).deriveFont( 10.5f ) ) ;
        FontMetrics f = g.getFontMetrics() ;
        for( int i = 0, start = 0; i < n; i++ ) {
            int a = x( i ), b = x( i + 1 ), gap = b - a > 5 ? 1 : 0 ;
            boolean there = i < top && view.isIn( i ) ;
            GlassPane p = view.paint( i ) ;
            int tall = p == null ? 3 : Math.max( 4, (int) Math.round( high * Math.sqrt( p.getCover() / most ) ) ), c = p == null ? 0xBBBBBB : p.getColour() ;
            g.setColor( new Color( c >> 16 & 255, c >> 8 & 255, c & 255, there ? 255 : 70 ) ) ;
            g.fillRect( a + gap, foot - tall, Math.max( 1, b - a - 2 * gap ), tall ) ;
            if( p != null && there ) {
                g.setColor( new Color( 0, 0, 0, 60 ) ) ;
                g.fillRect( a + gap, foot - tall, Math.max( 1, b - a - 2 * gap ), 1 ) ;        // near-white paint is seen too
            }
            if( i == view.getHover() || view.isChosen( i ) ) {
                g.setColor( UiKeys.color( view.isChosen( i ) ? UiKeys.CHOSEN : UiKeys.REACHED ) ) ;
                g.drawRect( a, NAMES, Math.max( 2, b - a - 1 ), foot - NAMES - 1 ) ;
            }
            String group = view.getPanes().get( i ).group() ;
            if( i + 1 < n && Objects.equals( group, view.getPanes().get( i + 1 ).group() ) ) continue ;
            if( group != null ) {
                int from = x( start ), room = b - from - 4 ;
                String s = group ;
                while( f.stringWidth( s ) > room && s.length() > 1 ) s = s.substring( 0, s.length() - ( s.endsWith( "…" ) ? 2 : 1 ) ) + "…" ;
                g.setColor( UIManager.getColor( "Label.foreground" ) ) ;
                if( f.stringWidth( s ) <= room ) g.drawString( s, from + 3, NAMES - 4 ) ;
                g.setColor( new Color( 128, 128, 128, 160 ) ) ;
                g.fillRect( from, 2, 1, foot - 2 ) ;
            }
            start = i + 1 ;
        }
        int[] at1 = view.isOnly() ? new int[0] : view.places( top ) ;          // a line under those that are one
        g.setColor( UIManager.getColor( "Label.foreground" ) ) ;
        for( int i = 0; i < Math.min( top, at1.length ); i++ ) {
            int end = i ;
            while( end + 1 < top && at1[end + 1] >= 0 && at1[end + 1] == at1[i] ) end++ ;
            if( end > i ) g.fillRect( x( i ) + 1, foot + 1, x( end + 1 ) - x( i ) - 2, 2 ) ;
            i = end ;
        }
        mark( g, x( view.getFloor() ), foot, UIManager.getColor( "Label.disabledForeground" ) ) ;
        int at = x( top ) ;
        g.setColor( UiKeys.color( UiKeys.CHOSEN ) ) ;
        g.fillRect( at - 1, NAMES, 3, foot - NAMES ) ;
        g.fill( new Polygon( new int[]{ at - 6, at + 7, at }, new int[]{ NAMES - 7, NAMES - 7, NAMES + 2 }, 3 ) ) ;
    }

    private void mark( Graphics2D g, int at, int foot, Color c ) {
        g.setColor( c ) ;
        g.fill( new Polygon( new int[]{ at - 6, at + 7, at }, new int[]{ foot + 8, foot + 8, foot }, 3 ) ) ;
    }
}
