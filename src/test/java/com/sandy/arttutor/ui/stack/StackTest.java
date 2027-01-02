package com.sandy.arttutor.ui.stack;

import com.sandy.arttutor.image.GlassPane ;
import com.sandy.arttutor.ui.stack.Deck.Pane ;
import com.sandy.arttutor.ui.stack.Renderer.Layer ;
import org.junit.Test ;

import java.util.Arrays ;
import java.util.List ;

import static org.junit.Assert.* ;

public class StackTest {

    private static final List<Integer> SIX = List.of( 0, 1, 2, 3, 4, 5 ) ;

    private static String group( int i ) {
        return i == 0 ? "sketch" : i < 3 ? "sky" : i == 3 ? "sea" : "sky" ;
    }

    private static String text( Deck d ) {
        StringBuilder s = new StringBuilder() ;
        for( Pane p : d.getPanes() ) s.append( p.from() ).append( '-' ).append( p.to() ).append( ' ' ) ;
        return s.toString().strip() ;
    }

    @Test
    public void panesAreOpenedAndJoined() {
        Deck d = new Deck( SIX, StackTest::group ) ;
        assertEquals( "0-1 1-2 2-3 3-4 4-5", text( d ) ) ;
        d.byGroup() ;
        assertEquals( "a group come back to is another pane", "0-2 2-3 3-5", text( d ) ) ;
        assertEquals( List.of( 1, 2 ), d.steps( d.getPanes().get( 0 ) ) ) ;
        assertFalse( "there is only the paper below", d.canJoin( d.getPanes().get( 0 ) ) ) ;
        d.open( d.getPanes().get( 2 ) ) ;
        assertEquals( "0-2 2-3 3-4 4-5", text( d ) ) ;
        d.join( d.getPanes().get( 1 ) ) ;
        assertEquals( "0-3 3-4 4-5", text( d ) ) ;
        Deck e = new Deck( SIX, StackTest::group ) ;
        e.setEnds( d.getEnds() ) ;
        assertEquals( text( d ), text( e ) ) ;
        e.setEnds( List.of( 0, 2, 9 ) ) ;
        assertEquals( "0-2 2-5", text( e ) ) ;
    }

    @Test
    public void findsThePaneAStageIsOn() {
        Deck d = new Deck( SIX, StackTest::group ).byGroup() ;
        assertEquals( List.of( -1, 0, 0, 1, 2, 2 ), SIX.stream().map( d::at ).toList() ) ;
        Deck few = new Deck( List.of( 0, 2, 5 ), StackTest::group ) ;
        assertEquals( "0-2 2-5", text( few ) ) ;
        assertEquals( 1, few.at( 3 ) ) ;
        assertEquals( -1, new Deck( List.of(), StackTest::group ).at( 3 ) ) ;
    }

    @Test
    public void pointsOnTheScreenAreFoundOnThePane() {
        Camera c = new Camera( 1000, 600, 0.7, -0.3, 3000, 0.8, 400, 300, 100 ) ;
        double[] m = c.toScreen( 350 ), p = Camera.apply( m, 123, 456 ), q = c.dotAt( 350, p[0], p[1] ) ;
        assertEquals( 123, q[0], 1e-6 ) ;
        assertEquals( 456, q[1], 1e-6 ) ;
        double[] f = new Camera( 1000, 600, 0, 0, 3000, 1, 500, 300, 0 ).corners( 0 ) ;
        assertArrayEquals( new double[]{ 0, 0, 1000, 0, 1000, 600, 0, 600 }, f, 1e-6 ) ;
    }

    /** A pane that halves the red of the left half, and has white at the right edge. */
    private static Sheet glass() {
        int w = 40, h = 30 ;
        int[] a = new int[w * h], b = new int[w * h] ;
        Arrays.fill( a, 0x808080 ) ;
        Arrays.fill( b, 0x808080 ) ;
        for( int y = 0; y < h; y++ ) for( int x = 0; x < w; x++ ) {
            if( x < 12 )  b[y * w + x] = 0x408080 ;
            if( x >= 32 ) b[y * w + x] = 0xF0F0F0 ;
        }
        return Sheet.glass( GlassPane.between( a, b, w, h ) ) ;
    }

    @Test
    public void lightComesThroughThePanes() {
        int[] paper = new int[1200], out = new int[1200] ;
        Arrays.fill( paper, 0xC8C8C8 ) ;
        List<Layer> l = List.of( new Layer( Sheet.paper( paper, 40, 30 ), 0, 1, 0 ), new Layer( glass(), 0, 1, 0 ) ) ;
        Camera front = new Camera( 40, 30, 0, 0, 120, 1, 20, 15, 0 ) ;
        for( boolean fine : new boolean[]{ true, false } ) {
            Renderer.draw( l, front, 0, 1, fine, out, 40, 30 ) ;
            int left = out[15 * 40 + 4], middle = out[15 * 40 + 20], right = out[15 * 40 + 37] ;
            assertEquals( 100, left >> 16 & 255, 5 ) ;
            assertEquals( 200, left & 255, 3 ) ;
            assertEquals( 0xC8C8C8, middle ) ;
            assertEquals( 240, right & 255, 6 ) ;
        }
        Renderer.draw( List.of( l.get( 0 ), new Layer( glass(), 0, 0, 0 ) ), front, 0, 1, true, out, 40, 30 ) ;
        assertEquals( "one that isn't there", 0xC8C8C8, out[15 * 40 + 4] ) ;
    }

    @Test
    public void fadesForAsLongAsAsked() {
        assertEquals( 0, StackView.faded( 0, 2 ), 0 ) ;
        assertTrue( StackView.faded( 1.9, 2 ) < 1 ) ;
        assertEquals( 1, StackView.faded( 2, 2 ), 0 ) ;
        assertEquals( 1, StackView.faded( 9, 2 ), 0 ) ;
        assertEquals( "at once", 1, StackView.faded( 0, 0 ), 0 ) ;
    }

    @Test
    public void theAxesPointWhereTheStackDoes() {
        for( double[] t : new double[][]{ { 0, 0 }, { 0.7, 0.2 }, { -1.2, -0.9 }, { 1.3, 1 } } ) {
            Camera c = new Camera( 1000, 600, t[0], t[1], 1e7, 1, 0, 0, 0 ) ;        // from afar, without perspective
            double[] o = Camera.apply( c.toScreen( 0 ), 500, 300 ), x = Camera.apply( c.toScreen( 0 ), 600, 300 ),
                     y = Camera.apply( c.toScreen( 0 ), 500, 200 ), z = Camera.apply( c.toScreen( 100 ), 500, 300 ) ;
            for( AxisControl.End e : AxisControl.ends( t[0], t[1] ) ) {
                double[] p = switch( e.axis() ) { case RIGHT -> x ; case TOP -> y ; case FRONT -> z ; default -> null ; } ;
                if( p == null ) continue ;
                assertEquals( e.axis() + " x", ( p[0] - o[0] ) / 100, e.x(), 1e-3 ) ;
                assertEquals( e.axis() + " y", ( p[1] - o[1] ) / 100, e.y(), 1e-3 ) ;
            }
        }
        List<AxisControl.End> l = AxisControl.ends( Math.toRadians( -80 ), 0 ) ;
        assertEquals( AxisControl.Axis.RIGHT, l.get( l.size() - 1 ).axis() ) ;
        l = AxisControl.ends( 0, Math.toRadians( -65 ) ) ;
        assertEquals( AxisControl.Axis.TOP, l.get( l.size() - 1 ).axis() ) ;
    }

    @Test
    public void paintAddedIsSeenByItself() {
        int w = 60, h = 40 ;
        int[] before = new int[w * h], after = new int[w * h] ;
        Arrays.fill( before, 0xC0C0C0 ) ;
        for( int i = 0; i < after.length; i++ ) after[i] = i % w < 20 ? 0x3050A0 : 0xC0C0C0 ;
        com.sandy.arttutor.image.GlassPane p = com.sandy.arttutor.image.GlassPane.between( before, after, w, h ) ;
        java.awt.image.BufferedImage white = AddedPaint.picture( Sheet.paper( before, w, h ), p, false ), over = AddedPaint.picture( Sheet.paper( before, w, h ), p, true ) ;
        assertEquals( "untouched", 0xFFFFFFFF, white.getRGB( 45, 20 ) ) ;
        int blue = white.getRGB( 8, 20 ), grey = over.getRGB( 45, 20 ) ;
        assertTrue( "blue paint", ( blue & 255 ) > ( blue >> 16 & 255 ) + 80 ) ;
        assertTrue( "grey where nothing was added", ( grey & 255 ) == ( grey >> 16 & 255 ) && ( grey & 255 ) < 255 ) ;
        assertEquals( "no paint at all", 0xFFFFFFFF, AddedPaint.picture( Sheet.paper( before, w, h ), null, false ).getRGB( 8, 20 ) ) ;
    }

    private static String places( int standing, boolean sections, int most, Integer... hidden ) {
        return places( standing, sections, most, false, hidden ) ;
    }

    private static String places( int standing, boolean sections, int most, boolean growing, Integer... hidden ) {
        List<String> groups = Arrays.asList( "sky", "sky", "sky", "sea", "sea", null, null, "sky" ) ;
        StringBuilder s = new StringBuilder() ;
        for( int p : Merging.places( groups, i -> !Arrays.asList( hidden ).contains( i ), standing, sections, most, growing ) ) s.append( p < 0 ? "-" : p ) ;
        return s.toString() ;
    }

    @Test
    public void panesAreOneForNow() {
        assertEquals( "01234567", places( 8, false, 0 ) ) ;
        assertEquals( "on its last pane the section is still open", "01234567", places( 3, true, 0 ) ) ;
        assertEquals( "past it", "00012345", places( 4, true, 0 ) ) ;
        assertEquals( "without a group they stay, and a group come back to is another", "00011234", places( 8, true, 0 ) ) ;
        assertEquals( "three apart and one behind them", "00123456", places( 5, false, 3 ) ) ;
        assertEquals( "01234567", places( 4, false, 3 ) ) ;
        assertEquals( "two to come, two apart", "00001234", places( 6, false, 3 ) ) ;
        assertEquals( "00000012", places( 7, false, 3 ) ) ;
        assertEquals( "all one at the end", "00000000", places( 8, false, 3 ) ) ;
        assertEquals( "but not before the last is all there", "00000001", places( 8, false, 3, true ) ) ;
        assertEquals( "a hidden one isn't to come", "0000000-", places( 7, false, 3, 7 ) ) ;
        assertEquals( "a merged section counts as one", "00000123", places( 6, true, 1 ) ) ;
        assertEquals( "00000000", places( 8, true, 3 ) ) ;
        assertEquals( "one that is hidden", "0-012345", places( 4, true, 0, 1 ) ) ;
    }

    @Test
    public void severalPanesAreMerged() {
        Deck d = new Deck( SIX, StackTest::group ) ;
        d.join( d.getPanes().get( 1 ), d.getPanes().get( 3 ) ) ;
        assertEquals( "0-1 1-4 4-5", text( d ) ) ;
        d.open( d.getPanes().get( 1 ) ) ;
        assertEquals( "0-1 1-2 2-3 3-4 4-5", text( d ) ) ;
    }

    @Test
    public void nothingIsDrawnBesideASheet() {
        int[] paper = new int[1200], out = new int[100 * 60] ;
        Renderer.draw( List.of( new Layer( Sheet.paper( paper, 40, 30 ), 20, 1, 0 ) ), new Camera( 40, 30, 1.2, 0.5, 120, 1, 50, 30, 0 ), 0xABCDEF, 1, true, out, 100, 60 ) ;
        long dark = Arrays.stream( out ).filter( c -> c == 0 ).count() ;
        assertEquals( 0xABCDEF, out[0] ) ;
        assertTrue( "narrower as it is turned: " + dark, dark > 200 && dark < 1000 ) ;
    }
}
