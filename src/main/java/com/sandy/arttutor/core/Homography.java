package com.sandy.arttutor.core;

import java.util.List ;

/** A perspective mapping of the plane: how a flat sheet moves between two camera views. */
public final class Homography {

    public static final Homography IDENTITY = new Homography( new double[]{ 1, 0, 0, 0, 1, 0, 0, 0, 1 } ) ;

    private final double[] m ;   // row by row

    private Homography( double[] m ) {
        this.m = m ;
    }

    /** The mapping that takes one quad's corners to the other's. */
    public static Homography between( Quad from, Quad to ) {
        Homography h = fit( from.corners(), to.corners() ) ;
        if( h == null ) throw new IllegalArgumentException( "the corners don't make a usable shape" ) ;
        return h ;
    }

    /**
     * The least-squares mapping from one set of points to another (four pairs
     * or more); null if the points don't determine one (e.g. all in a line).
     */
    public static Homography fit( List<Pt> from, List<Pt> to ) {
        int n = from.size() ;
        if( n < 4 || to.size() != n ) return null ;
        double[] a = normaliser( from ), b = normaliser( to ) ;
        double[][] ata = new double[8][9] ;
        double[] r = new double[9] ;
        for( int i = 0; i < n; i++ ) {
            double x = ( from.get( i ).x() - a[0] ) * a[2], y = ( from.get( i ).y() - a[1] ) * a[2] ;
            double u = ( to.get( i ).x() - b[0] ) * b[2],   v = ( to.get( i ).y() - b[1] ) * b[2] ;
            set( r, x, y, 1, 0, 0, 0, -u * x, -u * y, u ) ;
            accumulate( ata, r ) ;
            set( r, 0, 0, 0, x, y, 1, -v * x, -v * y, v ) ;
            accumulate( ata, r ) ;
        }
        double[] h = solve( ata ) ;
        if( h == null ) return null ;
        Homography core = new Homography( new double[]{ h[0], h[1], h[2], h[3], h[4], h[5], h[6], h[7], 1 } ) ;
        Homography in   = new Homography( new double[]{ a[2], 0, -a[0] * a[2], 0, a[2], -a[1] * a[2], 0, 0, 1 } ) ;
        Homography out  = new Homography( new double[]{ 1 / b[2], 0, b[0], 0, 1 / b[2], b[1], 0, 0, 1 } ) ;
        return in.then( core ).then( out ) ;
    }

    /** This mapping followed by the next. */
    public Homography then( Homography next ) {
        double[] a = next.m, r = new double[9] ;
        for( int i = 0; i < 3; i++ ) {
            for( int j = 0; j < 3; j++ ) {
                r[3 * i + j] = a[3 * i] * m[j] + a[3 * i + 1] * m[3 + j] + a[3 * i + 2] * m[6 + j] ;
            }
        }
        return new Homography( r ) ;
    }

    public Pt map( double x, double y ) {
        double w = m[6] * x + m[7] * y + m[8] ;
        return new Pt( ( m[0] * x + m[1] * y + m[2] ) / w, ( m[3] * x + m[4] * y + m[5] ) / w ) ;
    }

    public Pt map( Pt p ) {
        return map( p.x(), p.y() ) ;
    }

    public Quad map( Quad q ) {
        return new Quad( map( q.topLeft() ), map( q.topRight() ), map( q.bottomRight() ), map( q.bottomLeft() ) ) ;
    }

    /** The same mapping between copies of the two pictures that are both scaled by s. */
    public Homography scaled( double s ) {
        return new Homography( new double[]{ m[0], m[1], m[2] * s, m[3], m[4], m[5] * s, m[6] / s, m[7] / s, m[8] } ) ;
    }

    // ---------------- Internals ----------------

    /** Centre x, centre y and the scale that brings the points to about unit size, for a stable solution. */
    private static double[] normaliser( List<Pt> pts ) {
        double cx = 0, cy = 0, d = 0 ;
        for( Pt p : pts ) { cx += p.x() ; cy += p.y() ; }
        cx /= pts.size() ;
        cy /= pts.size() ;
        for( Pt p : pts ) d += Math.hypot( p.x() - cx, p.y() - cy ) ;
        d /= pts.size() ;
        return new double[]{ cx, cy, d < 1e-9 ? 1 : 1 / d } ;
    }

    private static void set( double[] r, double... v ) {
        System.arraycopy( v, 0, r, 0, 9 ) ;
    }

    private static void accumulate( double[][] ata, double[] r ) {
        for( int i = 0; i < 8; i++ ) for( int j = 0; j < 9; j++ ) ata[i][j] += r[i] * r[j] ;
    }

    /** Gaussian elimination with pivoting on an 8 × 9 system; null if it is singular. */
    private static double[] solve( double[][] a ) {
        int n = a.length ;
        for( int c = 0; c < n; c++ ) {
            int p = c ;
            for( int r = c + 1; r < n; r++ ) if( Math.abs( a[r][c] ) > Math.abs( a[p][c] ) ) p = r ;
            if( Math.abs( a[p][c] ) < 1e-11 ) return null ;
            double[] t = a[p] ; a[p] = a[c] ; a[c] = t ;
            for( int r = 0; r < n; r++ ) {
                if( r == c ) continue ;
                double f = a[r][c] / a[c][c] ;
                for( int k = c; k <= n; k++ ) a[r][k] -= f * a[c][k] ;
            }
        }
        double[] x = new double[n] ;
        for( int i = 0; i < n; i++ ) x[i] = a[i][n] / a[i][i] ;
        return x ;
    }
}
