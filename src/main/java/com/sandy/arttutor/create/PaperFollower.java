package com.sandy.arttutor.create;

import com.sandy.arttutor.core.Homography ;
import com.sandy.arttutor.core.Quad ;
import com.sandy.arttutor.image.PaperTracker ;
import com.sandy.arttutor.image.PaperTracker.Prepared ;
import com.sandy.arttutor.image.PaperTracker.Result ;
import com.sandy.arttutor.image.Pictures ;

import java.io.File ;
import java.io.IOException ;
import java.util.List ;
import java.util.concurrent.CancellationException ;
import java.util.function.BooleanSupplier ;
import java.util.function.DoubleConsumer ;

/**
 * Carries the paper's corners from the frames where the user set them to all
 * the others. Each frame follows from the nearest one set by hand, going
 * step by step so that slow camera drift adds up safely.
 */
public final class PaperFollower {

    /** @param given the corners set by hand; null to find them */
    public record Item( File picture, Quad given ) {}

    public record Found( Quad quad, boolean unsure ) {}

    private PaperFollower() {}

    /**
     * @param items in time order; at least one must have its corners given
     * @return the corners for each, in the same order
     */
    public static Found[] follow( List<Item> items, DoubleConsumer progress, BooleanSupplier cancelled ) throws IOException {
        int n = items.size() ;
        Found[] out = new Found[n] ;
        int done = 0 ;
        for( int a = 0; a < n; a++ ) {
            if( items.get( a ).given() == null ) continue ;
            out[a] = new Found( items.get( a ).given(), false ) ;
            Prepared start = prepare( items.get( a ) ) ;
            PaperTracker tracker = new PaperTracker( start, items.get( a ).given() ) ;
            for( int dir : new int[]{ -1, 1 } ) {
                Homography   guess = Homography.IDENTITY ;
                Prepared     lastFrame = null ;          // the last frame found, and where its paper was:
                PaperTracker fromLast  = null ;          // a second way in once the painting has changed too much
                Homography   lastMotion = null ;
                for( int i = a + dir; i >= 0 && i < n && nearest( items, i ) == a; i += dir ) {
                    if( cancelled.getAsBoolean() ) throw new CancellationException() ;
                    Prepared f = prepare( items.get( i ) ) ;
                    Result r = tracker.find( f, guess ) ;
                    if( !r.reliable() && lastFrame != null ) {
                        if( fromLast == null ) fromLast = new PaperTracker( lastFrame, lastMotion.map( items.get( a ).given() ) ) ;
                        Result s = fromLast.find( f, Homography.IDENTITY ) ;
                        if( s.reliable() ) r = new Result( s.quad(), lastMotion.then( s.motion() ), true, s.agreeing() ) ;
                    }
                    out[i] = new Found( r.quad(), !r.reliable() ) ;
                    if( r.reliable() ) {
                        guess = lastMotion = r.motion() ;
                        lastFrame = f ;
                        fromLast  = null ;
                    }
                    progress.accept( ++done / (double) n ) ;
                }
            }
        }
        return out ;
    }

    private static Prepared prepare( Item i ) throws IOException {
        return new Prepared( Pictures.read( i.picture() ) ) ;
    }

    /** The place of the closest item with given corners; the earlier of two equally close. −1 if there is none. */
    static int nearest( List<Item> items, int i ) {
        for( int d = 0; d < items.size(); d++ ) {
            if( i - d >= 0           && items.get( i - d ).given() != null ) return i - d ;
            if( i + d < items.size() && items.get( i + d ).given() != null ) return i + d ;
        }
        return -1 ;
    }
}
