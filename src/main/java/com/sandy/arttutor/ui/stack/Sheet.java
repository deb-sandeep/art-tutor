package com.sandy.arttutor.ui.stack;

import com.sandy.arttutor.image.GlassPane ;

/** Something in the stack to draw: a pane or paper, also at smaller sizes for when it is seen from afar or aslant. */
final class Sheet {

    private static final int CLEAR = GlassPane.CLEAR << 16 | GlassPane.CLEAR << 8 | GlassPane.CLEAR ;

    final boolean paper ;             // its dots hide what is behind
    final int[]   w = new int[3], h = new int[3] ;
    final int[][] dots = new int[3][], opaque = new int[3][] ;
    final GlassPane pane ;            // null for paper

    private Sheet( boolean paper, GlassPane pane, int w, int h, int[] dots, int[] opaque ) {
        this.paper = paper ;
        this.pane  = pane ;
        this.w[0] = w ;
        this.h[0] = h ;
        this.dots[0] = dots ;
        this.opaque[0] = opaque ;
        for( int i = 1; i < 3; i++ ) {
            this.w[i] = Math.max( 1, this.w[i - 1] / 2 ) ;
            this.h[i] = Math.max( 1, this.h[i - 1] / 2 ) ;
            this.dots[i]   = half( this.dots[i - 1], this.w[i - 1], this.h[i - 1], this.w[i], this.h[i] ) ;
            this.opaque[i] = opaque == null ? null : half( this.opaque[i - 1], this.w[i - 1], this.h[i - 1], this.w[i], this.h[i] ) ;
        }
    }

    static Sheet glass( GlassPane p ) {
        return new Sheet( false, p, p.getWidth(), p.getHeight(), p.getThrough(), p.getOpaque() ) ;
    }

    static Sheet paper( int[] dots, int w, int h ) {
        return new Sheet( true, null, w, h, dots, null ) ;
    }

    /** A pale grey copy of some paper, to tell where on the painting something is. */
    static Sheet faint( Sheet s ) {
        int[] d = s.dots[0], o = new int[d.length] ;
        for( int i = 0; i < d.length; i++ ) {
            int grey = ( ( d[i] >> 16 & 255 ) * 3 + ( d[i] >> 8 & 255 ) * 6 + ( d[i] & 255 ) ) / 10 ;
            int v = 178 + grey * 70 / 255 ;
            o[i] = v << 16 | v << 8 | v ;
        }
        return paper( o, s.w[0], s.h[0] ) ;
    }

    static boolean isClear( int dot ) {
        return dot == CLEAR ;
    }

    private static int[] half( int[] v, int w, int h, int w2, int h2 ) {
        int[] o = new int[w2 * h2] ;
        for( int y = 0; y < h2; y++ ) for( int x = 0; x < w2; x++ ) {
            int y0 = Math.min( h - 1, 2 * y ) * w, y1 = Math.min( h - 1, 2 * y + 1 ) * w, x0 = Math.min( w - 1, 2 * x ), x1 = Math.min( w - 1, 2 * x + 1 ) ;
            int a = v[y0 + x0], b = v[y0 + x1], c = v[y1 + x0], d = v[y1 + x1] ;
            if( a == b && a == c && a == d ) o[y * w2 + x] = a ;
            else o[y * w2 + x] = ( ( a >> 16 & 255 ) + ( b >> 16 & 255 ) + ( c >> 16 & 255 ) + ( d >> 16 & 255 ) + 2 >> 2 ) << 16
                               | ( ( a >> 8 & 255 ) + ( b >> 8 & 255 ) + ( c >> 8 & 255 ) + ( d >> 8 & 255 ) + 2 >> 2 ) << 8
                               | ( a & 255 ) + ( b & 255 ) + ( c & 255 ) + ( d & 255 ) + 2 >> 2 ;
        }
        return o ;
    }
}
