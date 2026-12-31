package com.sandy.arttutor.image;

import com.sandy.arttutor.core.Homography ;
import com.sandy.arttutor.core.Pt ;
import com.sandy.arttutor.core.Quad ;

import java.awt.image.BufferedImage ;
import java.util.stream.IntStream ;

/** Cuts a four-cornered area out of a frame and straightens it into a rectangle. */
public final class PaperCrop {

    private PaperCrop() {}

    /** At the area's own size. */
    public static BufferedImage cut( BufferedImage frame, Quad q ) {
        return cut( frame, q, (int) Math.max( 1, Math.round( q.width() ) ), (int) Math.max( 1, Math.round( q.height() ) ) ) ;
    }

    /** At a size of w × h, with Catmull–Rom sampling so that pencil lines stay sharp. */
    public static BufferedImage cut( BufferedImage frame, Quad q, int w, int h ) {
        BufferedImage in = Pictures.rgb( frame ), out = new BufferedImage( w, h, BufferedImage.TYPE_INT_RGB ) ;
        int[] src = Pictures.pixels( in ), dst = Pictures.pixels( out ) ;
        int sw = in.getWidth(), sh = in.getHeight() ;
        Homography m = Homography.between( Quad.rect( 0, 0, w, h ), q ) ;
        IntStream.range( 0, h ).parallel().forEach( y -> {
            double[] wx = new double[4], wy = new double[4] ;
            for( int x = 0; x < w; x++ ) {
                Pt p = m.map( x + 0.5, y + 0.5 ) ;              // pixel centres
                double px = p.x() - 0.5, py = p.y() - 0.5 ;
                int ix = (int) Math.floor( px ), iy = (int) Math.floor( py ) ;
                weights( px - ix, wx ) ;
                weights( py - iy, wy ) ;
                double r = 0, g = 0, b = 0 ;
                for( int j = 0; j < 4; j++ ) {
                    int row = clamp( iy - 1 + j, sh - 1 ) * sw ;
                    double rr = 0, gg = 0, bb = 0 ;
                    for( int i = 0; i < 4; i++ ) {
                        int c = src[row + clamp( ix - 1 + i, sw - 1 )] ;
                        rr += wx[i] * ( c >> 16 & 255 ) ;
                        gg += wx[i] * ( c >> 8 & 255 ) ;
                        bb += wx[i] * ( c & 255 ) ;
                    }
                    r += wy[j] * rr ;
                    g += wy[j] * gg ;
                    b += wy[j] * bb ;
                }
                dst[y * w + x] = to8( r ) << 16 | to8( g ) << 8 | to8( b ) ;
            }
        } ) ;
        return out ;
    }

    private static void weights( double t, double[] w ) {
        double t2 = t * t, t3 = t2 * t ;
        w[0] = ( -t3 + 2 * t2 - t ) / 2 ;
        w[1] = ( 3 * t3 - 5 * t2 + 2 ) / 2 ;
        w[2] = ( -3 * t3 + 4 * t2 + t ) / 2 ;
        w[3] = ( t3 - t2 ) / 2 ;
    }

    private static int clamp( int v, int max ) {
        return v < 0 ? 0 : Math.min( v, max ) ;
    }

    private static int to8( double v ) {
        return v <= 0 ? 0 : v >= 255 ? 255 : (int) ( v + 0.5 ) ;
    }
}
