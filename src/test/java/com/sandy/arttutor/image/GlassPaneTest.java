package com.sandy.arttutor.image;

import org.junit.Test ;

import java.io.File ;
import java.nio.file.Files ;
import java.nio.file.Path ;
import java.util.Random ;

import static org.junit.Assert.* ;

public class GlassPaneTest {

    private static final int W = 120, H = 80 ;

    private final Random dice = new Random( 1 ) ;

    /** Paper with a wash on the left half and noise all over. */
    private int[] picture( int paper, int wash, int noise ) {
        int[] d = new int[W * H] ;
        for( int i = 0; i < d.length; i++ ) d[i] = rough( i % W < W / 2 ? wash : paper, noise ) ;
        return d ;
    }

    private int rough( int c, int noise ) {
        int o = 0 ;
        for( int s = 0; s < 24; s += 8 ) o |= Math.max( 0, Math.min( 255, ( c >> s & 255 ) + ( noise == 0 ? 0 : dice.nextInt( 2 * noise + 1 ) - noise ) ) ) << s ;
        return o ;
    }

    private static void box( int[] d, int x, int y, int w, int h, int c ) {
        for( int j = y; j < y + h; j++ ) for( int i = x; i < x + w; i++ ) d[j * W + i] = c ;
    }

    private static int over( GlassPane p, int[] under, int x, int y ) {
        int i = y * W + x, o = 0 ;
        for( int s = 0; s < 24; s += 8 ) {
            int v = Math.round( ( under[i] >> s & 255 ) * ( p.getThrough()[i] >> s & 255 ) / (float) GlassPane.CLEAR ) + ( p.getOpaque() == null ? 0 : p.getOpaque()[i] >> s & 255 ) ;
            o |= Math.min( 255, v ) << s ;
        }
        return o ;
    }

    private static void assertNear( int want, int is, int by ) {
        for( int s = 0; s < 24; s += 8 ) assertEquals( Integer.toHexString( want ) + " " + Integer.toHexString( is ), want >> s & 255, is >> s & 255, by ) ;
    }

    @Test
    public void onlyTheNewPaintIsOnIt() {
        int[] a = picture( 0xE0E0E0, 0xA0B0D0, 3 ), b = a.clone() ;
        box( b, 20, 20, 30, 30, 0x506080 ) ;
        GlassPane p = GlassPane.between( a, b, W, H ) ;
        assertTrue( p.isPainted( 35, 35 ) ) ;
        for( int[] x : new int[][]{ { 5, 5 }, { 90, 40 }, { 55, 70 } } ) assertFalse( p.isPainted( x[0], x[1] ) ) ;
        assertNear( 0x506080, over( p, a, 35, 35 ), 4 ) ;
        assertNull( "dark paint only filters", p.getOpaque() ) ;
        assertEquals( 900.0 / W / H * 0.5, p.getCover(), 0.03 ) ;
    }

    @Test
    public void noiseAndAnotherLightAreNotPaint() {
        int[] a = picture( 0xE0E0E0, 0xA0B0D0, 0 ), b = new int[a.length] ;
        for( int i = 0; i < a.length; i++ ) {
            int c = a[i] ;
            b[i] = rough( (int) ( ( c >> 16 ) * 0.97 ) << 16 | (int) ( ( c >> 8 & 255 ) * 0.97 ) << 8 | (int) ( ( c & 255 ) * 0.97 ), 4 ) ;
        }
        GlassPane p = GlassPane.between( a, b, W, H ) ;
        int painted = 0 ;
        for( int y = 0; y < H; y++ ) for( int x = 0; x < W; x++ ) if( p.isPainted( x, y ) ) painted++ ;
        assertEquals( 0, painted ) ;
    }

    @Test
    public void whitePaintHidesWhatIsUnderIt() {
        int[] a = picture( 0xE0E0E0, 0x405070, 2 ), b = a.clone() ;
        box( b, 20, 30, 20, 6, 0xF4F4F4 ) ;
        GlassPane p = GlassPane.between( a, b, W, H ) ;
        assertNotNull( p.getOpaque() ) ;
        assertNear( 0xF4F4F4, over( p, a, 30, 33 ), 4 ) ;
        int[] red = a.clone() ;
        box( red, 20, 30, 20, 6, 0xC03020 ) ;
        assertNear( 0xF4F4F4, over( p, red, 30, 33 ), 12 ) ;
    }

    @Test
    public void isKeptInAFile() throws Exception {
        int[] a = picture( 0xE0E0E0, 0x405070, 2 ), b = a.clone() ;
        box( b, 20, 30, 20, 6, 0xF4F4F4 ) ;
        box( b, 70, 30, 20, 20, 0x804020 ) ;
        GlassPane p = GlassPane.between( a, b, W, H ) ;
        Path dir = Files.createTempDirectory( "panes" ) ;
        File f = new File( dir.toFile(), "sub/1_2.pane" ) ;
        PaneFile.write( f, "these", p ) ;
        GlassPane q = PaneFile.read( f, "these" ) ;
        assertArrayEquals( p.getThrough(), q.getThrough() ) ;
        assertArrayEquals( p.getOpaque(), q.getOpaque() ) ;
        assertEquals( p.getColour(), q.getColour() ) ;
        assertNull( "made of other pictures", PaneFile.read( f, "others" ) ) ;
        byte[] all = Files.readAllBytes( f.toPath() ) ;
        Files.write( f.toPath(), java.util.Arrays.copyOf( all, all.length / 2 ) ) ;
        assertNull( "cut short", PaneFile.read( f, "these" ) ) ;
        assertEquals( "nothing left lying about", 1, f.getParentFile().list().length ) ;
        Files.delete( f.toPath() ) ;
        Files.delete( f.getParentFile().toPath() ) ;
        Files.delete( dir ) ;
    }
}
