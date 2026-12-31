package com.sandy.arttutor.image;

import com.sandy.arttutor.core.Quad ;

import java.awt.image.BufferedImage ;
import java.io.File ;
import java.io.IOException ;
import java.io.UncheckedIOException ;
import java.util.ArrayList ;
import java.util.Arrays ;
import java.util.List ;
import java.util.concurrent.CancellationException ;
import java.util.concurrent.atomic.AtomicInteger ;
import java.util.function.BooleanSupplier ;
import java.util.function.DoubleConsumer ;
import java.util.stream.IntStream ;

/**
 * Tells which samples of a video show the painting with no hand or brush
 * over it. A first pass compares each sample with the middle value of those
 * around it, which is roughly the bare painting. A second compares it with
 * the clear samples before and after: the painting goes from one to the
 * other, so a clear sample looks like either, or something in between, and a
 * hand looks like neither. Only things reaching in from the paper's edge
 * count, as fresh paint seldom does.
 */
public final class HandFinder {

    /** @param quad the painting's corners, in the picture's own pixels */
    public record Sample( double time, File picture, Quad quad ) {}

    private static final int    W          = 240 ;     // samples are compared at this width
    private static final int    AROUND     = 6 ;       // how many samples on each side make up the middle value
    private static final int    SIDE       = 2 ;       // clear samples compared with, on each side
    private static final double DIFFERENT  = 22 ;      // in Lab, each part 0–255
    private static final double CLEAR      = 0.001 ;   // the share of the painting that may be covered
    private static final double REPAINTED  = 14 ;      // a smaller difference is enough to be new paint

    private final double[]  times ;
    private final byte[][]  looks ;                    // each sample straightened, as Lab, three bytes a pixel
    private final double[]  covered ;
    private final int       h ;

    private HandFinder( double[] times, byte[][] looks, int h ) {
        this.times = times ;
        this.looks = looks ;
        this.h     = h ;
        covered    = new double[times.length] ;
    }

    /**
     * @param samples in time order
     * @param progress takes 0–1, on other threads
     */
    public static HandFinder look( List<Sample> samples, DoubleConsumer progress, BooleanSupplier cancelled ) throws IOException {
        int n = samples.size() ;
        if( n == 0 ) throw new IOException( "There are no frames to look at" ) ;
        Quad q = samples.get( 0 ).quad() ;
        int h = (int) Math.max( 40, Math.min( 2 * W, Math.round( W * q.height() / q.width() ) ) ) ;
        HandFinder f = new HandFinder( samples.stream().mapToDouble( Sample::time ).toArray(), new byte[n][], h ) ;
        AtomicInteger done = new AtomicInteger() ;
        try {
            IntStream.range( 0, n ).parallel().forEach( i -> {
                check( cancelled ) ;
                try {
                    f.looks[i] = f.lab( Pictures.read( samples.get( i ).picture() ), samples.get( i ).quad() ) ;
                }
                catch( IOException e ) {
                    throw new UncheckedIOException( e ) ;
                }
                progress.accept( done.incrementAndGet() / ( n * 2.0 ) ) ;
            } ) ;
        }
        catch( UncheckedIOException e ) {
            throw e.getCause() ;
        }
        double[] first = new double[n] ;
        IntStream.range( 0, n ).parallel().forEach( i -> {
            check( cancelled ) ;
            first[i] = f.share( f.looks[i], List.of( f.middle( i ) ) ) ;
            progress.accept( done.incrementAndGet() / ( n * 2.0 ) ) ;
        } ) ;
        System.arraycopy( first, 0, f.covered, 0, n ) ;
        for( int round = 0; round < 2; round++ ) {
            check( cancelled ) ;
            double[] again = new double[n] ;
            IntStream.range( 0, n ).parallel().forEach( i -> {
                List<byte[]> near = f.clearAround( f.times[i], i ) ;
                again[i] = near.size() < 2 ? f.covered[i] : f.share( f.looks[i], near ) ;
            } ) ;
            System.arraycopy( again, 0, f.covered, 0, n ) ;
        }
        return f ;
    }

    private static void check( BooleanSupplier cancelled ) {
        if( cancelled.getAsBoolean() ) throw new CancellationException() ;
    }

    public int size() {
        return times.length ;
    }

    public double time( int i ) {
        return times[i] ;
    }

    /** The share of the painting something lies over, 0–1. */
    public double covered( int i ) {
        return covered[i] ;
    }

    public boolean isClear( int i ) {
        return covered[i] < CLEAR ;
    }

    /** The same for any other picture from the video. */
    public boolean isClear( BufferedImage picture, Quad quad, double time ) {
        List<byte[]> near = clearAround( time, -1 ) ;
        return !near.isEmpty() && share( lab( picture, quad ), near ) < CLEAR ;
    }

    /** How much of the painting looks different between two samples, 0–1. */
    public double changed( int i, int j ) {
        byte[] a = looks[i], b = looks[j] ;
        int[] shift = shift( a, List.of( b ) ) ;
        int c = 0, n = W * h ;
        for( int p = 0; p < n; p++ ) if( distance( a, b, b, p, shift ) > REPAINTED * REPAINTED ) c++ ;
        return c / (double) n ;
    }

    /**
     * The samples worth keeping as stages: clear ones, each showing new paint
     * since the one before, and the last clear one.
     *
     * @param kept samples kept already: nothing much like them is offered
     * @param most at most about this many
     */
    public List<Integer> suggest( List<Integer> kept, int most ) {
        List<Integer> l = List.of() ;
        for( double step = 0.012; step < 1; step *= 1.25 ) {
            l = pick( kept, step ) ;
            if( l.size() <= most ) break ;
        }
        return l ;
    }

    private List<Integer> pick( List<Integer> kept, double step ) {
        List<Integer> l = new ArrayList<>() ;
        int last = -1, clear = -1 ;
        for( int i = 0; i < times.length; i++ ) {
            if( kept.contains( i ) ) {
                last = i ;
                clear = -1 ;
                continue ;
            }
            if( !isClear( i ) ) continue ;
            clear = i ;
            if( last >= 0 && changed( last, i ) < step ) continue ;
            l.add( last = i ) ;
            clear = -1 ;
        }
        if( clear >= 0 && last >= 0 && changed( last, clear ) > step / 3 ) l.add( clear ) ;
        return l ;
    }

    // ---------------- Comparing ----------------

    /** The nearest clear samples on either side of a time, leaving one out. */
    private List<byte[]> clearAround( double time, int except ) {
        List<byte[]> l = new ArrayList<>() ;
        int at = Arrays.binarySearch( times, time ), from = at >= 0 ? at : -at - 1 ;
        for( int i = from, c = 0; i < times.length && c < SIDE; i++ ) if( i != except && isClear( i ) ) { l.add( looks[i] ) ; c++ ; }
        for( int i = from - 1, c = 0; i >= 0 && c < SIDE; i-- )       if( i != except && isClear( i ) ) { l.add( looks[i] ) ; c++ ; }
        return l ;
    }

    /** Each pixel's middle value over the samples around one. */
    private byte[] middle( int i ) {
        int n = Math.min( times.length, 2 * AROUND + 1 ), a = Math.max( 0, Math.min( i - AROUND, times.length - n ) ) ;
        byte[] out = new byte[W * h * 3] ;
        int[] v = new int[n] ;
        for( int p = 0; p < out.length; p++ ) {
            for( int k = 0; k < n; k++ ) v[k] = looks[a + k][p] & 255 ;
            Arrays.sort( v ) ;
            out[p] = (byte) v[n / 2] ;
        }
        return out ;
    }

    /** The largest thing that reaches in from the edge and looks like none of the others, as a share of the painting. */
    private double share( byte[] a, List<byte[]> others ) {
        int n = W * h ;
        int[] shift = shift( a, others ) ;
        boolean[] m = new boolean[n] ;
        for( int p = 0; p < n; p++ ) {
            double d = Double.MAX_VALUE ;
            for( int i = 0; i < others.size(); i++ ) {
                for( int j = i; j < others.size(); j++ ) d = Math.min( d, distance( a, others.get( i ), others.get( j ), p, shift ) ) ;
            }
            m[p] = d > DIFFERENT * DIFFERENT ;
        }
        m = grow( grow( m, 1, false ), 1, true ) ;       // drops specks
        m = grow( grow( m, 3, true ), 3, false ) ;       // joins a hand to its brush
        return largestFromEdge( m ) / (double) n ;
    }

    /** How much lighter or differently coloured one is as a whole: the light changes during a video. */
    private int[] shift( byte[] a, List<byte[]> others ) {
        int[] s = new int[3] ;
        int n = W * h ;
        for( int c = 0; c < 3; c++ ) {
            int[] count = new int[511] ;
            int total = 0 ;
            for( int p = c; p < n * 3; p += 9 ) {
                int best = 999 ;
                for( byte[] o : others ) {
                    int d = ( a[p] & 255 ) - ( o[p] & 255 ) ;
                    if( Math.abs( d ) < Math.abs( best ) ) best = d ;
                }
                count[best + 255]++ ;
                total++ ;
            }
            int k = 0 ;
            for( int seen = count[0]; seen * 2 < total; ) seen += count[++k] ;
            s[c] = k - 255 ;
        }
        return s ;
    }

    /** The squared distance from a pixel's colour to the nearest colour on the way from b's to c's. */
    private static double distance( byte[] a, byte[] b, byte[] c, int pixel, int[] shift ) {
        int p = pixel * 3 ;
        double ab = 0, bc = 0, dot = 0 ;
        for( int k = 0; k < 3; k++ ) {
            int x = ( a[p + k] & 255 ) - shift[k] - ( b[p + k] & 255 ), y = ( c[p + k] & 255 ) - ( b[p + k] & 255 ) ;
            ab  += x * x ;
            bc  += y * y ;
            dot += x * y ;
        }
        double t = bc == 0 ? 0 : Math.max( 0, Math.min( 1, dot / bc ) ) ;
        return ab - 2 * t * dot + t * t * bc ;
    }

    /** Grows (or shrinks) the marked area by r pixels each way. Beyond the picture counts as marked when shrinking. */
    private boolean[] grow( boolean[] m, int r, boolean more ) {
        boolean[] across = new boolean[m.length], out = new boolean[m.length] ;
        for( int y = 0; y < h; y++ ) for( int x = 0; x < W; x++ ) {
            boolean v = !more ;
            for( int k = Math.max( 0, x - r ); k <= Math.min( W - 1, x + r ); k++ ) if( m[y * W + k] == more ) { v = more ; break ; }
            across[y * W + x] = v ;
        }
        for( int y = 0; y < h; y++ ) for( int x = 0; x < W; x++ ) {
            boolean v = !more ;
            for( int k = Math.max( 0, y - r ); k <= Math.min( h - 1, y + r ); k++ ) if( across[k * W + x] == more ) { v = more ; break ; }
            out[y * W + x] = v ;
        }
        return out ;
    }

    private int largestFromEdge( boolean[] m ) {
        int[] queue = new int[m.length] ;
        int best = 0 ;
        for( int s = 0; s < m.length; s++ ) {
            int sx = s % W, sy = s / W ;
            if( !m[s] || sx > 1 && sx < W - 2 && sy > 1 && sy < h - 2 ) continue ;
            int end = 0 ;
            queue[end++] = s ;
            m[s] = false ;
            for( int i = 0; i < end; i++ ) {
                int p = queue[i], x = p % W ;
                if( x > 0     && m[p - 1] )            { m[p - 1] = false ; queue[end++] = p - 1 ; }
                if( x < W - 1 && m[p + 1] )            { m[p + 1] = false ; queue[end++] = p + 1 ; }
                if( p >= W    && m[p - W] )            { m[p - W] = false ; queue[end++] = p - W ; }
                if( p + W < m.length && m[p + W] )     { m[p + W] = false ; queue[end++] = p + W ; }
            }
            best = Math.max( best, end ) ;
        }
        return best ;
    }

    // ---------------- Colours ----------------

    private byte[] lab( BufferedImage picture, Quad q ) {
        int[] px = Pictures.pixels( PaperCrop.cut( picture, q, W, h ) ) ;
        float[] v = new float[px.length * 3] ;
        for( int i = 0; i < px.length; i++ ) {
            double r = LINEAR[px[i] >> 16 & 255], g = LINEAR[px[i] >> 8 & 255], b = LINEAR[px[i] & 255] ;
            double x = root( ( 0.4125 * r + 0.3576 * g + 0.1804 * b ) / 0.9505 ), y = root( 0.2127 * r + 0.7152 * g + 0.0722 * b ),
                   z = root( ( 0.0193 * r + 0.1192 * g + 0.9503 * b ) / 1.089 ) ;
            v[i * 3]     = (float) ( ( 116 * y - 16 ) * 2.55 ) ;
            v[i * 3 + 1] = (float) ( 500 * ( x - y ) + 128 ) ;
            v[i * 3 + 2] = (float) ( 200 * ( y - z ) + 128 ) ;
        }
        v = blur( blur( v, 1, W ), W, h ) ;
        byte[] out = new byte[v.length] ;
        for( int i = 0; i < v.length; i++ ) out[i] = (byte) Math.max( 0, Math.min( 255, Math.round( v[i] ) ) ) ;
        return out ;
    }

    private static final double[] LINEAR = IntStream.range( 0, 256 ).mapToDouble( i -> {
        double c = i / 255.0 ;
        return c <= 0.04045 ? c / 12.92 : Math.pow( ( c + 0.055 ) / 1.055, 2.4 ) ;
    } ).toArray() ;

    private static double root( double t ) {
        return t > 0.008856 ? Math.cbrt( t ) : 7.787 * t + 16 / 116.0 ;
    }

    /** Softens along rows (step 1) or columns (step W), so that grain and pencil lines a hair out of place don't count. */
    private static float[] blur( float[] v, int step, int length ) {
        float[] out = new float[v.length] ;
        for( int p = 0; p < v.length / 3; p++ ) {
            int at = step == 1 ? p % W : p / W ;
            for( int c = 0; c < 3; c++ ) {
                float s = 0 ;
                for( int k = -2; k <= 2; k++ ) {
                    int o = Math.max( 0, Math.min( length - 1, at + k ) ) - at ;
                    s += v[( p + o * step ) * 3 + c] * ( k == 0 ? 6 : Math.abs( k ) == 1 ? 4 : 1 ) ;
                }
                out[p * 3 + c] = s / 16 ;
            }
        }
        return out ;
    }
}
