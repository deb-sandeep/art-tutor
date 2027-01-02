package com.sandy.arttutor.ui.display;

import com.sandy.arttutor.ui.common.Icons ;
import com.sandy.arttutor.ui.common.Icons.Glyph ;
import com.sandy.arttutor.ui.common.ImageStore ;

import javax.swing.UIManager ;
import java.awt.AlphaComposite ;
import java.awt.Color ;
import java.awt.Graphics ;
import java.awt.Graphics2D ;
import java.awt.Point ;
import java.awt.Rectangle ;
import java.awt.RenderingHints ;
import java.awt.event.MouseAdapter ;
import java.awt.event.MouseEvent ;
import java.util.ArrayList ;
import java.util.List ;
import java.util.function.BooleanSupplier ;

/** A picture that can be zoomed and moved about, with a bar of buttons for that at its top while the pointer is over it. */
class BarView extends ZoomView {

    static final int BAR = 28 ;
    private static final int BUTTON = 24 ;

    /** A button in the bar. @param on whether it can be pressed now */
    record Tool( Glyph glyph, String label, BooleanSupplier on, Runnable press ) {}

    private List<Tool> own ;
    private final Tool area  = new Tool( Glyph.CROP,     "Zoom to an area: drag a box over it", () -> true, () -> setSelecting( !isSelecting() ) ),
                       out   = new Tool( Glyph.ZOOM_OUT, "Zoom out",   () -> getLook().zoom() > 1,   () -> zoom( -1 ) ),
                       in    = new Tool( Glyph.ZOOM_IN,  "Zoom in",    () -> getLook().zoom() < MAX, () -> zoom( 1 ) ),
                       reset = new Tool( Glyph.RESET,    "Reset view", () -> getLook().zoom() > 1,   () -> setLook( Look.WHOLE ) ) ;
    private final Tool close ;
    private String  label = "" ;
    private boolean hovered ;

    /**
     * @param onLook  called when the user has zoomed or moved the picture
     * @param onClose called when its close button is pressed; null for no such button
     * @param own     buttons of its own, before the others
     */
    BarView( ImageStore store, Runnable onLook, Runnable onClose, List<Tool> own ) {
        super( store, onLook, null ) ;             // an area drawn on it is zoomed to
        this.own = own ;
        close = onClose == null ? null : new Tool( Glyph.CLOSE, "Close", () -> true, onClose ) ;
        addMouseListener( new MouseAdapter() {
            @Override public void mouseEntered( MouseEvent e ) { hovered = true ;  repaint() ; }
            @Override public void mouseExited( MouseEvent e )  { hovered = false ; repaint() ; }
        } ) ;
    }

    /** Hides the bar until the pointer comes in again; for when it is moved from under the pointer, which isn't told. */
    void hideBar() {
        hovered = false ;
        repaint() ;
    }

    /** Clear of the bar. */
    @Override
    protected int markTop() {
        return hovered ? BAR : 0 ;
    }

    /** Changes the buttons of its own. */
    void setTools( List<Tool> l ) {
        own = l ;
        repaint() ;
    }

    /** Names what it shows, in the bar. */
    void setLabel( String s ) {
        label = s ;
        repaint() ;
    }

    /** The buttons there is room for. A narrow one does without those that are also on the wheel and the right-click menu. */
    private List<Tool> tools() {
        int room = ( getWidth() - 8 ) / BUTTON - ( close == null ? 0 : 1 ) ;
        List<Tool> l = new ArrayList<>( own.subList( 0, Math.max( 0, Math.min( own.size(), room ) ) ) ) ;
        room -= l.size() ;
        if( room >= 1 ) l.add( area ) ;
        if( room >= 4 ) l.addAll( List.of( out, in ) ) ;
        if( room >= 2 ) l.add( reset ) ;
        if( close != null ) l.add( close ) ;
        return l ;
    }

    /** The button under a point; null for none. */
    Tool button( Point p ) {
        List<Tool> l = tools() ;
        for( int i = 0; i < l.size(); i++ ) if( box( i, l.size() ).contains( p ) ) return l.get( i ) ;
        return null ;
    }

    private Rectangle box( int i, int of ) {
        return new Rectangle( getWidth() - 4 - BUTTON * ( of - i ), 2, BUTTON, BUTTON ) ;
    }

    /** The bar is for its buttons, and for moving the whole thing. */
    @Override
    boolean pansFrom( Point p ) {
        return p.y >= BAR ;
    }

    @Override
    protected void paintComponent( Graphics g0 ) {
        super.paintComponent( g0 ) ;
        if( !hovered ) return ;
        Graphics2D g = (Graphics2D) g0.create() ;
        g.setRenderingHint( RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON ) ;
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
        g.dispose() ;
    }
}
