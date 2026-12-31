package com.sandy.arttutor.image;

import java.awt.image.BufferedImage ;
import java.util.stream.IntStream ;

/** Pictures as CIE Lab colours, in which equal distances look about equally different: three bytes a pixel, slightly softened. */
final class Lab {

    private Lab() {}

    static byte[] of( BufferedImage rgb ) {
        int w = rgb.getWidth(), h = rgb.getHeight() ;
        int[] px = Pictures.pixels( rgb ) ;
        float[] v = new float[px.length * 3] ;
        for( int i = 0; i < px.length; i++ ) {
            double r = LINEAR[px[i] >> 16 & 255], g = LINEAR[px[i] >> 8 & 255], b = LINEAR[px[i] & 255] ;
            double x = root( ( 0.4125 * r + 0.3576 * g + 0.1804 * b ) / 0.9505 ), y = root( 0.2127 * r + 0.7152 * g + 0.0722 * b ),
                   z = root( ( 0.0193 * r + 0.1192 * g + 0.9503 * b ) / 1.089 ) ;
            v[i * 3]     = (float) ( ( 116 * y - 16 ) * 2.55 ) ;
            v[i * 3 + 1] = (float) ( 500 * ( x - y ) + 128 ) ;
            v[i * 3 + 2] = (float) ( 200 * ( y - z ) + 128 ) ;
        }
        v = blur( blur( v, w, true ), w, false ) ;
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

    /** Softens along rows or columns, so that grain and pencil lines a hair out of place don't count. */
    private static float[] blur( float[] v, int w, boolean rows ) {
        int step = rows ? 1 : w, length = rows ? w : v.length / 3 / w ;
        float[] out = new float[v.length] ;
        for( int p = 0; p < v.length / 3; p++ ) {
            int at = rows ? p % w : p / w ;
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
