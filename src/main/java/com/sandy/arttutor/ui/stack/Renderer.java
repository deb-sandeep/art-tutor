package com.sandy.arttutor.ui.stack;

import com.sandy.arttutor.image.GlassPane ;

import java.util.List ;
import java.util.stream.IntStream ;

/**
 * Draws sheets behind each other with the light coming through them. Java2D
 * can neither turn a picture in space nor lay one over another as a filter.
 */
final class Renderer {

    /**
     * A sheet in the stack.
     *
     * @param z     its height
     * @param alpha 0–1, how much of it is there
     * @param tint  the share of light the bare glass takes away
     * @param dried for this sheet, if it is more than for all: 1 when it lies on the sheet it belongs to
     */
    record Layer( Sheet sheet, double z, double alpha, double tint, double dried ) {

        Layer( Sheet sheet, double z, double alpha, double tint ) {
            this( sheet, z, alpha, tint, 0 ) ;
        }
    }

    private Renderer() {}

    /**
     * @param layers the lowest first
     * @param back   what is behind them, 0xRRGGBB
     * @param dried  0–1, how much of the light that paint let through as it dried is seen: it belongs to the whole painting, and would
     *               look like paint of the opposite colour on a pane that stands apart
     * @param fine   false to be faster, for while it moves
     */
    static void draw( List<Layer> layers, Camera eye, int back, double dried, boolean fine, int[] out, int w, int h ) {
        int n = layers.size() ;
        double[][] inv = new double[n][] ;
        int[] level = new int[n] ;
        for( int i = 0; i < n; i++ ) {
            double[] m = eye.toScreen( layers.get( i ).z() ) ;
            inv[i] = Camera.inverse( m ) ;
            double[] a = Camera.apply( m, eye.width() / 2.0, eye.height() / 2.0 ), b = Camera.apply( m, eye.width() / 2.0 + 1, eye.height() / 2.0 ),
                     c = Camera.apply( m, eye.width() / 2.0, eye.height() / 2.0 + 1 ) ;
            double size = Math.sqrt( Math.hypot( b[0] - a[0], b[1] - a[1] ) * Math.hypot( c[0] - a[0], c[1] - a[1] ) ) ;     // of a dot
            level[i] = size > 0.7 ? 0 : size > 0.35 ? 1 : 2 ;
        }
        IntStream.range( 0, h ).parallel().forEach( y -> {
            float[] r = new float[w], g = new float[w], b = new float[w] ;
            java.util.Arrays.fill( r, back >> 16 & 255 ) ;
            java.util.Arrays.fill( g, back >> 8 & 255 ) ;
            java.util.Arrays.fill( b, back & 255 ) ;
            for( int i = 0; i < n; i++ ) row( layers.get( i ), inv[i], level[i], eye.width(), eye.height(), y, w, (float) Math.max( dried, layers.get( i ).dried() ), fine, r, g, b ) ;
            for( int x = 0, o = y * w; x < w; x++ ) out[o + x] = whole( r[x] ) << 16 | whole( g[x] ) << 8 | whole( b[x] ) ;
        } ) ;
    }

    private static int whole( float v ) {
        return v >= 255 ? 255 : (int) ( v + 0.5f ) ;
    }

    private static void row( Layer l, double[] m, int level, int width, int height, int y, int screen, float dried, boolean fine, float[] r, float[] g, float[] b ) {
        double px = 0.5, py = y + 0.5 ;
        double u = m[0] * px + m[1] * py + m[2], v = m[3] * px + m[4] * py + m[5], q = m[6] * px + m[7] * py + m[8] ;
        // Inside where 0 ≤ u ≤ width·q and 0 ≤ v ≤ height·q, all of them straight lines along the row
        double[] span = { 0, screen } ;
        inside( u, m[0], span ) ;
        inside( v, m[3], span ) ;
        inside( width * q - u, width * m[6] - m[0], span ) ;
        inside( height * q - v, height * m[6] - m[3], span ) ;
        int from = (int) Math.ceil( span[0] ), to = (int) Math.min( screen, Math.floor( span[1] ) + 1 ) ;
        if( from >= to ) return ;

        Sheet s = l.sheet() ;
        int w = s.w[level], h = s.h[level] ;
        int[] dots = s.dots[level], opaque = s.opaque[level] ;
        double sx = (double) w / width, sy = (double) h / height ;
        float alpha = (float) l.alpha(), less = 1 - alpha, glass = (float) ( 1 - l.tint() * l.alpha() ), k = alpha / GlassPane.CLEAR ;
        double du = m[0] * sx, dv = m[3] * sy, dq = m[6] ;
        u = u * sx + from * du ;
        v = v * sy + from * dv ;
        q += from * dq ;
        for( int x = from; x < to; x++, u += du, v += dv, q += dq ) {
            double t = 1 / q ;
            float fu = (float) ( u * t ), fv = (float) ( v * t ) ;
            float r1, g1, b1, r2 = 0, g2 = 0, b2 = 0 ;
            if( fine ) {
                fu -= 0.5f ;
                fv -= 0.5f ;
                int x0 = (int) Math.floor( fu ), y0 = (int) Math.floor( fv ) ;
                float ax = fu - x0, ay = fv - y0 ;
                int xa = clamp( x0, w ), xb = clamp( x0 + 1, w ), ya = clamp( y0, h ) * w, yb = clamp( y0 + 1, h ) * w ;
                int p = dots[ya + xa], p2 = dots[ya + xb], p3 = dots[yb + xa], p4 = dots[yb + xb] ;
                if( p == p2 && p == p3 && p == p4 && !s.paper && Sheet.isClear( p ) && opaque == null ) {
                    r[x] *= glass ;
                    g[x] *= glass ;
                    b[x] *= glass ;
                    continue ;
                }
                float a = ( 1 - ax ) * ( 1 - ay ), c = ax * ( 1 - ay ), d = ( 1 - ax ) * ay, e = ax * ay ;
                r1 = ( p >> 16 & 255 ) * a + ( p2 >> 16 & 255 ) * c + ( p3 >> 16 & 255 ) * d + ( p4 >> 16 & 255 ) * e ;
                g1 = ( p >> 8 & 255 ) * a + ( p2 >> 8 & 255 ) * c + ( p3 >> 8 & 255 ) * d + ( p4 >> 8 & 255 ) * e ;
                b1 = ( p & 255 ) * a + ( p2 & 255 ) * c + ( p3 & 255 ) * d + ( p4 & 255 ) * e ;
                if( opaque != null ) {
                    p = opaque[ya + xa] ; p2 = opaque[ya + xb] ; p3 = opaque[yb + xa] ; p4 = opaque[yb + xb] ;
                    if( ( p | p2 | p3 | p4 ) != 0 ) {
                        r2 = ( p >> 16 & 255 ) * a + ( p2 >> 16 & 255 ) * c + ( p3 >> 16 & 255 ) * d + ( p4 >> 16 & 255 ) * e ;
                        g2 = ( p >> 8 & 255 ) * a + ( p2 >> 8 & 255 ) * c + ( p3 >> 8 & 255 ) * d + ( p4 >> 8 & 255 ) * e ;
                        b2 = ( p & 255 ) * a + ( p2 & 255 ) * c + ( p3 & 255 ) * d + ( p4 & 255 ) * e ;
                    }
                }
            }
            else {
                int at = clamp( (int) fv, h ) * w + clamp( (int) fu, w ), p = dots[at], p2 = opaque == null ? 0 : opaque[at] ;
                if( !s.paper && p2 == 0 && Sheet.isClear( p ) ) {
                    r[x] *= glass ;
                    g[x] *= glass ;
                    b[x] *= glass ;
                    continue ;
                }
                r1 = p >> 16 & 255 ;
                g1 = p >> 8 & 255 ;
                b1 = p & 255 ;
                r2 = p2 >> 16 & 255 ;
                g2 = p2 >> 8 & 255 ;
                b2 = p2 & 255 ;
            }
            if( s.paper ) {
                r[x] = r[x] * less + r1 * alpha ;
                g[x] = g[x] * less + g1 * alpha ;
                b[x] = b[x] * less + b1 * alpha ;
            }
            else {
                if( r1 > GlassPane.CLEAR ) r1 = GlassPane.CLEAR + ( r1 - GlassPane.CLEAR ) * dried ;
                if( g1 > GlassPane.CLEAR ) g1 = GlassPane.CLEAR + ( g1 - GlassPane.CLEAR ) * dried ;
                if( b1 > GlassPane.CLEAR ) b1 = GlassPane.CLEAR + ( b1 - GlassPane.CLEAR ) * dried ;
                r[x] = r[x] * ( less + r1 * k ) * glass + r2 * alpha ;
                g[x] = g[x] * ( less + g1 * k ) * glass + g2 * alpha ;
                b[x] = b[x] * ( less + b1 * k ) * glass + b2 * alpha ;
            }
        }
    }

    private static int clamp( int i, int n ) {
        return i < 0 ? 0 : i >= n ? n - 1 : i ;
    }

    /** Keeps the part of a span where at + step · x isn't below 0. */
    private static void inside( double at, double step, double[] span ) {
        if( Math.abs( step ) < 1e-12 ) {
            if( at < 0 ) span[1] = -1 ;
        }
        else if( step > 0 ) span[0] = Math.max( span[0], -at / step ) ;
        else                span[1] = Math.min( span[1], -at / step ) ;
    }
}
