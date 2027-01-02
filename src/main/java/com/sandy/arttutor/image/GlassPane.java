package com.sandy.arttutor.image;

/**
 * The paint added between two stages, as a pane of painted glass.
 *
 * <p>Transparent paint filters the light that comes through what is under it,
 * so a pane keeps, for every dot, the share of each colour it lets through.
 * Laid over the earlier stage it gives the later one, and on its own over
 * white it shows the new wash. Opaque light paint, like white spray, hides
 * what is under it, so for that the pane has its own colour. Paint that dries
 * paler lets a little more than everything through.
 *
 * <p>The pictures have to fit exactly over each other, as cropped stages do.
 */
public final class GlassPane {

    /** The value that lets a colour through unchanged; larger ones brighten it. */
    public static final int CLEAR = 200 ;

    private static final int    ALL_CLEAR = CLEAR << 16 | CLEAR << 8 | CLEAR ;
    private static final float  LEAST = 0.032f, SURE = 0.045f ;        // of change, in logarithms: nothing below the first, all from their sum
    private static final float  LIGHT = 0.073f, LIGHT_SURE = 0.063f, BRIGHT = 130 ;
    private static final float  DOTS = 0.18f, DOTS_SURE = 0.2f ;       // of a spot's dots: fewer are noise
    private static final int    FEW = 30 ;
    private static final float[] LOG = new float[256], SAFE = new float[256] ;      // the second makes little of changes in the dark, which are mostly noise
    static {
        for( int i = 0; i < 256; i++ ) {
            LOG[i]  = (float) Math.log( ( i + 3 ) / 258.0 ) ;
            SAFE[i] = (float) Math.log( ( i + 24 ) / 279.0 ) ;
        }
    }

    private final int    width, height ;
    private final int[]  through ;            // 0xRRGGBB, CLEAR for all of it
    private final int[]  opaque ;             // 0xRRGGBB to add, black where there is none; null if nowhere
    private final int    colour ;
    private final double cover ;

    private GlassPane( int width, int height, int[] through, int[] opaque, int colour, double cover ) {
        this.width   = width ;
        this.height  = height ;
        this.through = through ;
        this.opaque  = opaque ;
        this.colour  = colour ;
        this.cover   = cover ;
    }

    /** @param before and after: the dots of both stages, 0xRRGGBB */
    public static GlassPane between( int[] before, int[] after, int width, int height ) {
        int n = width * height ;
        float[][] d = new float[3][n], s = new float[3][] ;
        for( int c = 0; c < 3; c++ ) {
            int shift = 16 - 8 * c ;
            float[] dc = d[c], safe = new float[n] ;
            for( int i = 0; i < n; i++ ) {
                int a = after[i] >> shift & 255, b = before[i] >> shift & 255 ;
                dc[i]   = LOG[a] - LOG[b] ;
                safe[i] = SAFE[a] - SAFE[b] ;
            }
            s[c] = blurred( safe, width, height ) ;          // the grain of the paper and the camera's noise aren't paint
        }
        float[] base = light( s, n ) ;                     // the light in the room has changed by this much

        float[] paints = new float[n] ;
        for( int i = 0; i < n; i++ ) {
            float r = s[0][i] - base[0], g = s[1][i] - base[1], b = s[2][i] - base[2] ;
            paints[i] = ramp( Math.max( -Math.min( r, Math.min( g, b ) ), Math.max( r, Math.max( g, b ) ) ), LEAST, SURE ) ;
        }
        float[] spots = box( paints, width, height, 2 ) ;
        int whites = 0 ;

        int[] through = new int[n], opaque = new int[n] ;
        double red = 0, green = 0, blue = 0, covered = 0 ;
        for( int i = 0; i < n; i++ ) {
            float r = s[0][i] - base[0], g = s[1][i] - base[1], b = s[2][i] - base[2] ;
            float paint = paints[i] * ramp( spots[i], DOTS, DOTS_SURE ) ;
            if( paint == 0 ) {
                through[i] = ALL_CLEAR ;
                continue ;
            }
            int a = after[i] ;
            float white = ( ( a >> 16 & 255 ) + ( a >> 8 & 255 ) + ( a & 255 ) ) / 3f < BRIGHT ? 0 : paint * ramp( ( r + g + b ) / 3, LIGHT, LIGHT_SURE ) ;
            float tr = pass( d[0][i] - base[0], paint ), tg = pass( d[1][i] - base[1], paint ), tb = pass( d[2][i] - base[2], paint ) ;
            through[i] = scaled( tr * ( 1 - white ) ) << 16 | scaled( tg * ( 1 - white ) ) << 8 | scaled( tb * ( 1 - white ) ) ;
            if( white > 0 ) {
                opaque[i] = Math.round( ( a >> 16 & 255 ) * white ) << 16 | Math.round( ( a >> 8 & 255 ) * white ) << 8 | Math.round( ( a & 255 ) * white ) ;
                whites++ ;
            }
            double w = Math.max( white, 1 - Math.min( 1, Math.min( tr, Math.min( tg, tb ) ) ) ) ;
            red   += w * ( white * ( a >> 16 & 255 ) + ( 1 - white ) * 255 * Math.min( 1, tr ) ) ;
            green += w * ( white * ( a >> 8  & 255 ) + ( 1 - white ) * 255 * Math.min( 1, tg ) ) ;
            blue  += w * ( white * ( a       & 255 ) + ( 1 - white ) * 255 * Math.min( 1, tb ) ) ;
            covered += w ;
        }
        int colour = covered < 1 ? 0xFFFFFF : (int) ( red / covered ) << 16 | (int) ( green / covered ) << 8 | (int) ( blue / covered ) ;
        return new GlassPane( width, height, through, whites > FEW ? opaque : null, colour, covered / n ) ;
    }

    /** For one read from a file. */
    static GlassPane of( int width, int height, int[] through, int[] opaque, int colour, double cover ) {
        return new GlassPane( width, height, through, opaque, colour, cover ) ;
    }

    private static float ramp( float v, float from, float over ) {
        return Math.max( 0, Math.min( 1, ( v - from ) / over ) ) ;
    }

    private static float pass( float change, float paint ) {
        return (float) Math.exp( change * paint ) ;
    }

    private static int scaled( float v ) {
        return Math.min( 255, Math.round( v * CLEAR ) ) ;
    }

    /** The commonest change of each colour: that of the parts left alone, which are most of them. */
    private static float[] light( float[][] s, int n ) {
        float[] base = new float[3] ;
        for( int c = 0; c < 3; c++ ) {
            int[] count = new int[401] ;
            for( int i = 0; i < n; i += 3 ) count[Math.max( 0, Math.min( 400, Math.round( s[c][i] * 500 ) + 200 ) )]++ ;
            int best = 200, most = -1 ;
            for( int k = 175; k <= 225; k++ ) {             // more than 5% isn't the light
                int here = 0 ;
                for( int j = k - 5; j <= k + 5; j++ ) here += count[j] ;
                if( here > most || here == most && Math.abs( k - 200 ) < Math.abs( best - 200 ) ) {
                    most = here ;
                    best = k ;
                }
            }
            base[c] = ( best - 200 ) / 500f ;
        }
        return base ;
    }

    /** Two box blurs, 3 dots to each side then 1: near enough to a round one. */
    private static float[] blurred( float[] v, int w, int h ) {
        return box( box( v, w, h, 2 ), w, h, 1 ) ;
    }

    private static float[] box( float[] v, int w, int h, int r ) {
        float[] t = new float[v.length], out = new float[v.length] ;
        float k = 1f / ( 2 * r + 1 ) ;
        for( int y = 0; y < h; y++ ) {
            int o = y * w ;
            float sum = 0 ;
            for( int x = -r; x <= r; x++ ) sum += v[o + Math.max( 0, Math.min( w - 1, x ) )] ;
            for( int x = 0; x < w; x++ ) {
                t[o + x] = sum * k ;
                sum += v[o + Math.min( w - 1, x + r + 1 )] - v[o + Math.max( 0, x - r )] ;
            }
        }
        float[] sums = new float[w] ;
        for( int y = -r; y <= r; y++ ) for( int x = 0, o = Math.max( 0, Math.min( h - 1, y ) ) * w; x < w; x++ ) sums[x] += t[o + x] ;
        for( int y = 0; y < h; y++ ) {
            int o = y * w, in = Math.min( h - 1, y + r + 1 ) * w, gone = Math.max( 0, y - r ) * w ;
            for( int x = 0; x < w; x++ ) {
                out[o + x] = sums[x] * k ;
                sums[x] += t[in + x] - t[gone + x] ;
            }
        }
        return out ;
    }

    public int   getWidth()   { return width ; }
    public int   getHeight()  { return height ; }
    /** What each dot lets through, 0xRRGGBB, {@link #CLEAR} for all. Not to be changed. */
    public int[] getThrough() { return through ; }
    /** What each dot adds, 0xRRGGBB; null for a pane without opaque paint. Not to be changed. */
    public int[] getOpaque()  { return opaque ; }
    /** The paint's usual colour over white. */
    public int   getColour()  { return colour ; }
    /** How much paint there is, 0–1. */
    public double getCover()  { return cover ; }

    /** Whether there is paint to be seen at a dot. */
    public boolean isPainted( int x, int y ) {
        if( x < 0 || y < 0 || x >= width || y >= height ) return false ;
        int t = through[y * width + x] ;
        return Math.min( t >> 16, Math.min( t >> 8 & 255, t & 255 ) ) < CLEAR * 0.94 || opaque != null && opaque[y * width + x] != 0 ;
    }
}
