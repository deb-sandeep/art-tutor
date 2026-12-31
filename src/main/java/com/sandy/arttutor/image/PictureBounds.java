package com.sandy.arttutor.image;

import com.sandy.arttutor.core.Quad ;

import java.awt.image.BufferedImage ;

/** Finds the picture in a title card: the area inside a plain black border, and inside a pale mount if it has one. */
public final class PictureBounds {

    private static final int DARK = 24 ;   // brightest channel of a "black" border pixel, allowing for video noise

    private PictureBounds() {}

    /** The picture's edges; the whole frame if it has no border. */
    public static Quad find( BufferedImage frame ) {
        Quad q = insideBlack( frame ) ;
        return MountFinder.find( frame, (int) q.topLeft().x(), (int) q.topLeft().y(), (int) q.bottomRight().x(), (int) q.bottomRight().y() ) ;
    }

    /** True if the frame is a picture shown on black, rather than a view of the painting being made. */
    public static boolean isTitleCard( BufferedImage frame ) {
        return !insideBlack( frame ).equals( Quad.rect( 0, 0, frame.getWidth(), frame.getHeight() ) ) ;
    }

    /** The area inside a black border; the whole frame if it has none. A caption under the picture is left out. */
    static Quad insideBlack( BufferedImage frame ) {
        BufferedImage in = Pictures.rgb( frame ) ;
        int[] px = Pictures.pixels( in ) ;
        int w = in.getWidth(), h = in.getHeight() ;
        int[] rows = new int[h] ;
        for( int y = 0; y < h; y++ ) for( int x = 0; x < w; x++ ) if( lit( px[y * w + x] ) ) rows[y]++ ;
        int[] ys = longestRun( rows, w / 5 ) ;                 // a caption lights too little of its rows to count
        if( ys == null ) return Quad.rect( 0, 0, w, h ) ;
        int[] cols = new int[w] ;
        for( int y = ys[0]; y < ys[1]; y++ ) for( int x = 0; x < w; x++ ) if( lit( px[y * w + x] ) ) cols[x]++ ;
        int[] xs = longestRun( cols, ( ys[1] - ys[0] ) / 5 ) ;
        if( xs == null || xs[1] - xs[0] < w / 8 || ys[1] - ys[0] < h / 8 ) return Quad.rect( 0, 0, w, h ) ;
        return Quad.rect( xs[0], ys[0], xs[1] - xs[0], ys[1] - ys[0] ) ;
    }

    private static boolean lit( int c ) {
        return Math.max( c >> 16 & 255, Math.max( c >> 8 & 255, c & 255 ) ) > DARK ;
    }

    /** Start and end of the longest stretch above the threshold, bridging short gaps; null if there is none. */
    private static int[] longestRun( int[] n, int threshold ) {
        int[] best = null ;
        int start = -1, last = -1 ;
        for( int i = 0; i < n.length; i++ ) {
            if( n[i] <= threshold ) continue ;
            if( start < 0 || i - last > 6 ) start = i ;
            last = i ;
            if( best == null || last + 1 - start > best[1] - best[0] ) best = new int[]{ start, last + 1 } ;
        }
        return best ;
    }
}
