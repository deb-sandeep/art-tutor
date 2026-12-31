package com.sandy.arttutor.image;

import com.sandy.arttutor.core.Quad ;

import java.awt.image.BufferedImage ;

/**
 * Finds a picture inside a pale mount: a finished painting is often shown
 * on its white paper or a light wall, perhaps with a caption. The picture's
 * edge is a straight line with colour changing across most of its length and
 * only pale tones outside it. The paper's own edge is ragged or faint, so it
 * doesn't count. All four edges must be there: a pale sky along one side is
 * not a mount.
 */
final class MountFinder {

    private static final double SEARCH  = 0.35 ;   // how far in to look for an edge, as a share of the size
    private static final double CLEAR   = 0.60 ;   // how much of an edge must show a change of colour
    private static final double PALE    = 0.85 ;   // how much of what is just outside must be pale
    private static final int    CHANGE  = 22 ;     // a visible change: the sum over the three channels
    private static final int    REACH   = 3 ;

    private final int[] px ;
    private final int   w ;

    private MountFinder( BufferedImage rgb ) {
        px = Pictures.pixels( rgb ) ;
        w  = rgb.getWidth() ;
    }

    /** The picture within this area of a frame; the area itself if it has no mount. */
    static Quad find( BufferedImage frame, int x0, int y0, int x1, int y1 ) {
        Quad all = Quad.rect( x0, y0, x1 - x0, y1 - y0 ) ;
        if( x1 - x0 < 80 || y1 - y0 < 80 ) return all ;
        MountFinder f = new MountFinder( Pictures.rgb( frame ) ) ;
        int l = x0, t = y0, r = x1, b = y1 ;
        // Twice: the first time the ends of each edge aren't known, so only its middle is looked at
        for( int pass = 0; pass < 2; pass++ ) {
            int mx = pass == 0 ? ( x1 - x0 ) / 4 : 0, my = pass == 0 ? ( y1 - y0 ) / 4 : 0 ;
            int nl = f.edge( true,  x0, 1,  (int) ( ( x1 - x0 ) * SEARCH ), t + my, b - my ) ;
            int nr = f.edge( true,  x1, -1, (int) ( ( x1 - x0 ) * SEARCH ), t + my, b - my ) ;
            int nt = f.edge( false, y0, 1,  (int) ( ( y1 - y0 ) * SEARCH ), l + mx, r - mx ) ;
            int nb = f.edge( false, y1, -1, (int) ( ( y1 - y0 ) * SEARCH ), l + mx, r - mx ) ;
            if( nl < 0 || nr < 0 || nt < 0 || nb < 0 ) return all ;
            l = nl ; r = nr ; t = nt ; b = nb ;
        }
        return Quad.rect( l, t, r - l, b - t ) ;
    }

    /**
     * The clearest edge coming in from one side.
     *
     * @param upright true for a left or right edge
     * @param from    the side of the area it is looked for from
     * @param dir     1 to look right or down from there, −1 left or up
     * @param s0      where along the edge to start looking, up to s1
     * @return the boundary's position; −1 if there is none
     */
    private int edge( boolean upright, int from, int dir, int depth, int s0, int s1 ) {
        int best = -1 ;
        double most = CLEAR ;
        for( int d = REACH + 1; d < depth; d++ ) {
            int at = from + dir * d ;                  // the boundary lies before pixel "at" going right or down
            int changed = 0, pale = 0, n = 0 ;
            for( int s = s0; s < s1; s += 2, n++ ) {
                int out = pixel( upright, dir > 0 ? at - REACH : at + REACH - 1, s ) ;
                int in  = pixel( upright, dir > 0 ? at + REACH - 1 : at - REACH, s ) ;
                if( difference( out, in ) >= CHANGE ) changed++ ;
                if( isPale( out ) ) pale++ ;
            }
            if( n > 0 && pale >= PALE * n && changed > most * n ) {
                most = changed / (double) n ;
                best = at ;
            }
        }
        return best < 0 ? -1 : sharpest( upright, best, s0, s1 ) ;
    }

    /** The exact place of an edge known to a few pixels: where neighbouring pixels differ the most. */
    private int sharpest( boolean upright, int near, int s0, int s1 ) {
        int  best = near ;
        long most = -1 ;
        for( int at = near - REACH; at <= near + REACH; at++ ) {
            long sum = 0 ;
            for( int s = s0; s < s1; s += 2 ) sum += difference( pixel( upright, at - 1, s ), pixel( upright, at, s ) ) ;
            if( sum > most ) {
                most = sum ;
                best = at ;
            }
        }
        return best ;
    }

    private int pixel( boolean upright, int across, int along ) {
        return upright ? px[along * w + across] : px[across * w + along] ;
    }

    private static int difference( int a, int b ) {
        return Math.abs( ( a >> 16 & 255 ) - ( b >> 16 & 255 ) ) + Math.abs( ( a >> 8 & 255 ) - ( b >> 8 & 255 ) ) + Math.abs( ( a & 255 ) - ( b & 255 ) ) ;
    }

    private static boolean isPale( int c ) {
        int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255 ;
        int max = Math.max( r, Math.max( g, b ) ), min = Math.min( r, Math.min( g, b ) ) ;
        return min > 165 && max - min < 45 ;
    }
}
