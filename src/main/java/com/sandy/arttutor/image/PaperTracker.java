package com.sandy.arttutor.image;

import com.sandy.arttutor.core.Homography ;
import com.sandy.arttutor.core.Pt ;
import com.sandy.arttutor.core.Quad ;

import java.awt.image.BufferedImage ;
import java.util.ArrayList ;
import java.util.Arrays ;
import java.util.List ;
import java.util.Random ;
import java.util.stream.IntStream ;

/**
 * Finds the paper in one video frame from its corners in another. The
 * camera or the board moves a little during a video while the painting
 * itself keeps changing, so this follows many small distinctive patches on
 * and around the paper (tape, board, pencil lines), then takes the one
 * perspective mapping most of them agree on. Patches that were painted over
 * or hidden by a hand simply don't agree and drop out.
 */
public final class PaperTracker {

    private static final int    MAX_WIDTH     = 1920 ;   // larger videos are tracked at this width
    private static final int    R             = 9 ;      // patches are 2R + 1 pixels square
    private static final int    CELLS_X = 26, CELLS_Y = 18 ;
    private static final double MARGIN        = 0.13 ;   // how far round the paper to look, as a share of its size
    private static final float  MIN_MATCH     = 0.80f ;  // correlation
    private static final int    MIN_AGREEING  = 24 ;

    /**
     * Where the paper is.
     *
     * @param motion   how the first frame's points move to this one
     * @param reliable false if too few patches agreed; the quad is then only the best guess
     * @param agreeing how many patches agreed
     */
    public record Result( Quad quad, Homography motion, boolean reliable, int agreeing ) {}

    /** A frame made ready for tracking: brightness only, at full, half and quarter size. */
    public static final class Prepared {
        private final Plane[] levels = new Plane[3] ;
        private final double  scale ;       // from frame pixels to the full-size level

        public Prepared( BufferedImage frame ) {
            BufferedImage small = Pictures.toWidth( Pictures.rgb( frame ), MAX_WIDTH ) ;
            scale     = small.getWidth() / (double) frame.getWidth() ;
            levels[0] = Plane.of( small ) ;
            levels[1] = levels[0].half() ;
            levels[2] = levels[1].half() ;
        }
    }

    private record Match( Pt from, Pt to ) {}

    private final Prepared  anchor ;
    private final Quad      quad ;                       // in frame pixels
    private final List<Pt>[] features ;                  // per level, in that level's pixels

    /** @param quad the paper's corners in the anchor frame */
    @SuppressWarnings( "unchecked" )
    public PaperTracker( Prepared anchor, Quad quad ) {
        this.anchor = anchor ;
        this.quad   = quad ;
        features = new List[]{ pick( 0 ), null, pick( 2 ) } ;
    }

    /**
     * Finds the paper in another frame.
     *
     * @param guess the motion found for a frame next to this one, or the identity
     */
    public Result find( Prepared frame, Homography guess ) {
        Homography g = guess.scaled( anchor.scale ) ;
        // Quarter size first, looking further afield only if the paper isn't near the guess
        Homography h = null ;
        for( int reach : new int[]{ 8, 28 } ) {
            h = agree( follow( 2, frame, g, reach ), 1.2, 4 ) ;
            if( h != null ) break ;
        }
        if( h == null ) return new Result( guess.map( quad ), guess, false, 0 ) ;
        List<Match> kept = new ArrayList<>() ;
        for( int reach : new int[]{ 6, 2 } ) {
            List<Match> m = follow( 0, frame, h, reach ) ;
            Homography better = agree( m, 1.5, 1 ) ;
            if( better == null ) break ;
            h = better ;
            kept = agreeing( m, h, 1.5 ) ;
        }
        Homography motion = h.scaled( 1 / anchor.scale ) ;
        Quad found = motion.map( quad ) ;
        double size = found.width() / quad.width() ;
        boolean ok = kept.size() >= MIN_AGREEING && spread( kept ) && found.isUsable() && size > 0.4 && size < 2.5 ;
        return new Result( ok ? found : guess.map( quad ), ok ? motion : guess, ok, kept.size() ) ;
    }

    // ---------------- Patches ----------------

    /** The most distinctive point (a corner, not just an edge) in each cell of a grid over the paper and its surroundings. */
    private List<Pt> pick( int level ) {
        Plane p = anchor.levels[level] ;
        double s = anchor.scale / ( 1 << level ) ;
        double x0 = 1e9, y0 = 1e9, x1 = -1e9, y1 = -1e9 ;
        for( Pt c : quad.corners() ) {
            x0 = Math.min( x0, c.x() * s ) ; x1 = Math.max( x1, c.x() * s ) ;
            y0 = Math.min( y0, c.y() * s ) ; y1 = Math.max( y1, c.y() * s ) ;
        }
        double mx = ( x1 - x0 ) * MARGIN, my = ( y1 - y0 ) * MARGIN ;
        int edge = R + 2 ;
        int ax = (int) Math.max( edge, x0 - mx ), bx = (int) Math.min( p.w - edge - 1, x1 + mx ) ;
        int ay = (int) Math.max( edge, y0 - my ), by = (int) Math.min( p.h - edge - 1, y1 + my ) ;
        if( bx - ax < CELLS_X || by - ay < CELLS_Y ) return List.of() ;
        float[] strength = p.cornerStrength( ax, ay, bx, by ) ;
        int w = bx - ax ;
        List<Pt> l = new ArrayList<>() ;
        for( int cy = 0; cy < CELLS_Y; cy++ ) {
            for( int cx = 0; cx < CELLS_X; cx++ ) {
                float best = 6f ;                       // flat paper has nothing to follow
                int   at   = -1 ;
                for( int y = ( by - ay ) * cy / CELLS_Y; y < ( by - ay ) * ( cy + 1 ) / CELLS_Y; y++ ) {
                    for( int x = w * cx / CELLS_X; x < w * ( cx + 1 ) / CELLS_X; x++ ) {
                        if( strength[y * w + x] > best ) {
                            best = strength[y * w + x] ;
                            at   = y * w + x ;
                        }
                    }
                }
                if( at >= 0 ) l.add( new Pt( ax + at % w, ay + at / w ) ) ;
            }
        }
        return l ;
    }

    /**
     * Looks for each patch in the frame, up to reach pixels (at this level)
     * from where the motion h puts it. The patch is turned and scaled by h
     * first, so a tilted paper still matches.
     *
     * @return the matches found, in full-size level pixels
     */
    private List<Match> follow( int level, Prepared frame, Homography h, int reach ) {
        double f = 1 << level ;
        Homography m = h.scaled( 1 / f ) ;
        Plane a = anchor.levels[level], b = frame.levels[level] ;
        List<Pt> pts = features[level] ;
        Match[] out = new Match[pts.size()] ;
        IntStream.range( 0, out.length ).parallel().forEach( i -> {
            Pt p = pts.get( i ), q = m.map( p ) ;
            int side = 2 * reach + 1, n = ( 2 * R + 1 ) * ( 2 * R + 1 ) ;
            int qx = (int) Math.round( q.x() ), qy = (int) Math.round( q.y() ) ;
            // The anchor's patch as it would look in the frame, by sampling back through the motion
            double e = 1 ;
            Pt dx = m.map( p.x() + e, p.y() ), dy = m.map( p.x(), p.y() + e ) ;
            double ta = dx.x() - q.x(), tb = dy.x() - q.x(), tc = dx.y() - q.y(), td = dy.y() - q.y(), det = ta * td - tb * tc ;
            if( Math.abs( det ) < 0.05 ) return ;
            float[] t = new float[n] ;
            double mean = 0 ;
            for( int y = -R, k = 0; y <= R; y++ ) {
                for( int x = -R; x <= R; x++, k++ ) {
                    double ux = ( td * x - tb * y ) / det, uy = ( -tc * x + ta * y ) / det ;
                    mean += t[k] = a.at( p.x() + ux, p.y() + uy ) ;
                }
            }
            mean /= n ;
            double norm = 0 ;
            for( int k = 0; k < n; k++ ) { t[k] -= (float) mean ; norm += t[k] * t[k] ; }
            if( norm < n ) return ;
            float[] score = new float[side * side] ;
            int best = -1 ;
            for( int sy = -reach; sy <= reach; sy++ ) {
                for( int sx = -reach; sx <= reach; sx++ ) {
                    int k = ( sy + reach ) * side + sx + reach ;
                    score[k] = b.correlate( t, norm, qx + sx, qy + sy, R ) ;
                    if( best < 0 || score[k] > score[best] ) best = k ;
                }
            }
            int bx = best % side, by = best / side ;
            if( score[best] < MIN_MATCH || bx == 0 || by == 0 || bx == side - 1 || by == side - 1 ) return ;   // at the rim: not a peak
            double px = qx + bx - reach + peak( score[best - 1], score[best], score[best + 1] ) ;
            double py = qy + by - reach + peak( score[best - side], score[best], score[best + side] ) ;
            // Pixel (x, y) of a level covers f pixels of the full-size one: line their centres up
            out[i] = new Match( full( p, f ), full( new Pt( px, py ), f ) ) ;
        } ) ;
        return Arrays.stream( out ).filter( x -> x != null ).toList() ;
    }

    private static Pt full( Pt p, double f ) {
        return new Pt( ( p.x() + 0.5 ) * f - 0.5, ( p.y() + 0.5 ) * f - 0.5 ) ;
    }

    /** Where between pixels the top of a parabola through three scores lies: −0.5 to 0.5. */
    private static double peak( float l, float c, float r ) {
        double d = l - 2 * c + r ;
        return d >= -1e-9 ? 0 : Math.max( -0.5, Math.min( 0.5, 0.5 * ( l - r ) / d ) ) ;
    }

    // ---------------- Agreement ----------------

    /** The motion the most matches agree on (RANSAC, then least squares over those); null if there is no convincing one. */
    private static Homography agree( List<Match> m, double tolerance, double unit ) {
        int n = m.size() ;
        double tol = tolerance * unit ;
        if( n < 12 ) return null ;
        Random rnd = new Random( 7 ) ;                 // the same frames always give the same result
        List<Match> best = List.of() ;
        for( int i = 0; i < 600; i++ ) {
            List<Match> s = new ArrayList<>( 4 ) ;
            while( s.size() < 4 ) {
                Match c = m.get( rnd.nextInt( n ) ) ;
                if( !s.contains( c ) ) s.add( c ) ;
            }
            Homography h = fit( s ) ;
            if( h == null ) continue ;
            List<Match> in = agreeing( m, h, tol ) ;
            if( in.size() > best.size() ) best = in ;
        }
        for( int i = 0; i < 4 && best.size() >= 8; i++ ) {
            Homography h = fit( best ) ;
            if( h == null ) return null ;
            best = agreeing( m, h, tol ) ;
        }
        return best.size() >= Math.max( 10, n / 6 ) ? fit( best ) : null ;
    }

    private static Homography fit( List<Match> m ) {
        return Homography.fit( m.stream().map( Match::from ).toList(), m.stream().map( Match::to ).toList() ) ;
    }

    private static List<Match> agreeing( List<Match> m, Homography h, double tolerance ) {
        List<Match> l = new ArrayList<>() ;
        for( Match x : m ) if( h.map( x.from() ).distance( x.to() ) <= tolerance ) l.add( x ) ;
        return l ;
    }

    /** True if the matches lie on at least three of the paper's four quarters, so that every corner is pinned down. */
    private boolean spread( List<Match> m ) {
        double cx = 0, cy = 0 ;
        for( Pt p : quad.corners() ) { cx += p.x() * anchor.scale / 4 ; cy += p.y() * anchor.scale / 4 ; }
        int[] q = new int[4] ;
        for( Match x : m ) q[( x.from().x() > cx ? 1 : 0 ) + ( x.from().y() > cy ? 2 : 0 )]++ ;
        return Arrays.stream( q ).filter( c -> c >= 3 ).count() >= 3 ;
    }

    // ---------------- Pixels ----------------

    /** One brightness value per pixel, 0–255. */
    private static final class Plane {
        final int w, h ;
        final float[] v ;

        Plane( int w, int h ) {
            this.w = w ;
            this.h = h ;
            v = new float[w * h] ;
        }

        static Plane of( BufferedImage rgb ) {
            int[] px = Pictures.pixels( rgb ) ;
            Plane p = new Plane( rgb.getWidth(), rgb.getHeight() ) ;
            for( int i = 0; i < px.length; i++ ) {
                p.v[i] = 0.299f * ( px[i] >> 16 & 255 ) + 0.587f * ( px[i] >> 8 & 255 ) + 0.114f * ( px[i] & 255 ) ;
            }
            return p ;
        }

        Plane half() {
            Plane p = new Plane( w / 2, h / 2 ) ;
            for( int y = 0; y < p.h; y++ ) {
                for( int x = 0; x < p.w; x++ ) {
                    int i = 2 * y * w + 2 * x ;
                    p.v[y * p.w + x] = ( v[i] + v[i + 1] + v[i + w] + v[i + w + 1] ) / 4 ;
                }
            }
            return p ;
        }

        float at( double x, double y ) {
            x = Math.max( 0, Math.min( w - 1.001, x ) ) ;
            y = Math.max( 0, Math.min( h - 1.001, y ) ) ;
            int ix = (int) x, iy = (int) y, i = iy * w + ix ;
            float fx = (float) ( x - ix ), fy = (float) ( y - iy ) ;
            return ( v[i] * ( 1 - fx ) + v[i + 1] * fx ) * ( 1 - fy ) + ( v[i + w] * ( 1 - fx ) + v[i + w + 1] * fx ) * fy ;
        }

        /** How well a zero-mean patch matches around (cx, cy): 1 is perfect, −1 also where it runs off the picture. */
        float correlate( float[] t, double norm, int cx, int cy, int r ) {
            if( cx < r || cy < r || cx >= w - r || cy >= h - r ) return -1 ;
            double sum = 0, sq = 0, cross = 0 ;
            int n = t.length ;
            for( int y = -r, k = 0; y <= r; y++ ) {
                int i = ( cy + y ) * w + cx - r ;
                for( int x = -r; x <= r; x++, k++, i++ ) {
                    float s = v[i] ;
                    sum   += s ;
                    sq    += s * s ;
                    cross += s * t[k] ;
                }
            }
            double var = sq - sum * sum / n ;
            return var < n ? -1 : (float) ( cross / Math.sqrt( var * norm ) ) ;
        }

        /** Shi–Tomasi: the smaller eigenvalue of the gradient matrix over a 7 × 7 window, for the area [x0, x1) × [y0, y1). */
        float[] cornerStrength( int x0, int y0, int x1, int y1 ) {
            int cw = x1 - x0, ch = y1 - y0 ;
            float[] out = new float[cw * ch] ;
            IntStream.range( 0, ch ).parallel().forEach( cy -> {
                for( int cx = 0; cx < cw; cx++ ) {
                    float xx = 0, yy = 0, xy = 0 ;
                    for( int y = y0 + cy - 3; y <= y0 + cy + 3; y++ ) {
                        for( int x = x0 + cx - 3; x <= x0 + cx + 3; x++ ) {
                            int i = y * w + x ;
                            float gx = ( v[i + 1] - v[i - 1] ) / 2, gy = ( v[i + w] - v[i - w] ) / 2 ;
                            xx += gx * gx ;
                            yy += gy * gy ;
                            xy += gx * gy ;
                        }
                    }
                    float d = ( xx - yy ) / 2 ;
                    out[cy * cw + cx] = ( ( xx + yy ) / 2 - (float) Math.sqrt( d * d + xy * xy ) ) / 49 * 10 ;
                }
            } ) ;
            return out ;
        }
    }
}
