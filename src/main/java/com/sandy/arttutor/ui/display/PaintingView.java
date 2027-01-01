package com.sandy.arttutor.ui.display;

import com.sandy.arttutor.ui.common.ImageStore ;
import com.sandy.arttutor.ui.common.PictureView ;

import java.awt.Cursor ;
import java.awt.Point ;
import java.awt.event.MouseAdapter ;
import java.awt.event.MouseEvent ;
import java.util.List ;

/**
 * A picture in the Paintings panel. It can be zoomed and moved about like the
 * small windows over the display. A click that isn't for that is the panel's,
 * and so is a drag while all of the picture is seen, or by its bar.
 */
public final class PaintingView extends BarView {

    private static final String TIP = "Click to show in the display panel; again to go back. Scroll with ⌘, or pinch, to zoom. Drag to another place. Right-click for more." ;

    private Runnable onClick = () -> {} ;

    /** @param onLook called when the user has zoomed or moved the picture */
    public PaintingView( ImageStore store, Runnable onLook ) {
        super( store, onLook, null, List.of() ) ;
        setToolTipText( TIP ) ;
        MouseAdapter m = new MouseAdapter() {
            private Point   from ;
            private Tool    pressed ;
            private boolean choosing ;         // an area, when the button went down

            @Override
            public void mousePressed( MouseEvent e ) {
                from     = e.getButton() == MouseEvent.BUTTON1 && !e.isPopupTrigger() ? e.getPoint() : null ;
                pressed  = from == null ? null : button( from ) ;
                choosing = isSelecting() ;
            }

            @Override
            public void mouseReleased( MouseEvent e ) {
                if( from == null || from.distance( e.getPoint() ) > DRAG ) return ;
                if( pressed != null ) {
                    if( pressed.on().getAsBoolean() ) pressed.press().run() ;
                }
                else if( !choosing && pansFrom( from ) ) onClick.run() ;
            }

            @Override
            public void mouseMoved( MouseEvent e ) {
                Tool b = button( e.getPoint() ) ;
                setToolTipText( b == null ? TIP : b.label() ) ;
                setCursor( Cursor.getPredefinedCursor( b != null ? Cursor.HAND_CURSOR : !pansFrom( e.getPoint() ) ? Cursor.MOVE_CURSOR
                                                       : isSelecting() ? Cursor.CROSSHAIR_CURSOR : Cursor.HAND_CURSOR ) ) ;
            }
        } ;
        addMouseListener( m ) ;
        addMouseMotionListener( m ) ;
    }

    public void setOnClick( Runnable r ) {
        onClick = r ;
    }

    /** Whether a drag that starts here is for the picture, not for the panel. */
    public boolean isDragOwn( Point p ) {
        return pansFrom( p ) && ( isSelecting() || canPan() ) ;
    }

    public boolean isZoomed() {
        return getLook().zoom() > 1 ;
    }

    @Override
    public void zoom( int steps ) {
        super.zoom( steps ) ;
    }

    @Override
    public void zoomBy( double factor, Point at ) {
        super.zoomBy( factor, at ) ;
    }

    @Override
    public void hideBar() {
        super.hideBar() ;
    }

    public void resetView() {
        setLook( Look.WHOLE ) ;
    }

    /** The next drag over the picture marks the area to zoom in on. */
    public void chooseArea() {
        setSelecting( true ) ;
    }

    /** @return true if an area was being chosen */
    public boolean stopChoosing() {
        if( !isSelecting() ) return false ;
        setSelecting( false ) ;
        return true ;
    }

    /** How it is zoomed, to be saved. */
    public String lookText() {
        return getLook().toText() ;
    }

    public void setLookText( String s ) {
        setLook( Look.parse( s ) ) ;
    }
}
