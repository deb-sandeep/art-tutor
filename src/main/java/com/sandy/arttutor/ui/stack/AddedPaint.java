package com.sandy.arttutor.ui.stack;

import com.sandy.arttutor.image.GlassPane ;
import com.sandy.arttutor.model.TutorModel ;
import com.sandy.arttutor.ui.stack.PaneStore.Key ;

import java.awt.image.BufferedImage ;
import java.awt.image.DataBufferInt ;
import java.io.File ;
import java.util.ArrayList ;
import java.util.List ;

/** The paint added at the stage the user is at, as a flat picture: its glass pane by itself, seen from the front. Event thread only. */
public final class AddedPaint {

    private static final int AHEAD = 4, WHITE = 0xFFFFFF ;

    private final TutorModel model ;
    private final PaneStore  store ;

    /** @param onReady called when a picture that was missing may be there */
    public AddedPaint( TutorModel model, Runnable onReady ) {
        this.model = model ;
        this.store = new PaneStore( onReady ) ;
    }

    /**
     * Has it made, and those of the stages after it, if they aren't there.
     *
     * @param over true to lay it over a faint grey picture of what was there before, false over white
     * @return null while it is being made, or if it can't be
     */
    public BufferedImage get( boolean over ) {
        if( model.getOpen() == null ) return null ;
        store.setTutorial( model.getOpen().folder() ) ;
        int stage = model.getStage(), before = before( stage ) ;
        List<Key> l = new ArrayList<>() ;
        want( stage, l ) ;
        for( int i = stage + 1, n = 0; i < model.getStages().size() && n < AHEAD; i++ ) {
            if( !model.isListedByBookmark( i ) ) continue ;
            want( i, l ) ;
            n++ ;
        }
        store.want( l.stream().distinct().toList() ) ;
        Sheet paper = store.get( new Key( null, file( before ) ) ), glass = before == stage ? null : store.get( new Key( file( before ), file( stage ) ) ) ;
        if( paper == null || glass == null && before != stage ) return null ;
        return picture( paper, glass == null ? null : glass.pane, over ) ;
    }

    /** Whether the one for this stage can't be made, as when its picture can't be read. */
    public boolean isFailed() {
        return store.getMissing() == 0 && store.getFailed() > 0 ;
    }

    private void want( int stage, List<Key> l ) {
        int before = before( stage ) ;
        l.add( new Key( null, file( before ) ) ) ;
        if( before != stage ) l.add( new Key( file( before ), file( stage ) ) ) ;
    }

    /** The stage to compare one with: as in the layer stack, those kept out by the bookmarks are passed over. The first has none but itself. */
    private int before( int stage ) {
        for( int i = stage - 1; i > 0; i-- ) if( model.isListedByBookmark( i ) ) return i ;
        return 0 ;
    }

    private File file( int stage ) {
        return model.getOpen().file( model.getStages().get( stage ) ) ;
    }

    /** @param pane null for no paint */
    static BufferedImage picture( Sheet paper, GlassPane pane, boolean over ) {
        int w = paper.w[0], h = paper.h[0] ;
        BufferedImage i = new BufferedImage( w, h, BufferedImage.TYPE_INT_RGB ) ;
        int[] out = ( (DataBufferInt) i.getRaster().getDataBuffer() ).getData(), faint = over ? Sheet.faint( paper ).dots[0] : null ;
        for( int k = 0; k < out.length; k++ ) {
            int b = over ? faint[k] : WHITE ;
            if( pane == null ) {
                out[k] = b ;
                continue ;
            }
            int t = pane.getThrough()[k], o = pane.getOpaque() == null ? 0 : pane.getOpaque()[k] ;
            out[k] = dot( b, t, o, 16 ) | dot( b, t, o, 8 ) | dot( b, t, o, 0 ) ;
        }
        return i ;
    }

    /** One colour of a dot. Paint that dried paler lets more than everything through; by itself that would look like paint of another colour. */
    private static int dot( int behind, int through, int opaque, int shift ) {
        int v = ( behind >> shift & 255 ) * Math.min( GlassPane.CLEAR, through >> shift & 255 ) / GlassPane.CLEAR + ( opaque >> shift & 255 ) ;
        return Math.min( 255, v ) << shift ;
    }
}
