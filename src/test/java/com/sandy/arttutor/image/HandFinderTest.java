package com.sandy.arttutor.image;

import com.sandy.arttutor.core.Quad ;
import org.junit.Before ;
import org.junit.Rule ;
import org.junit.Test ;
import org.junit.rules.TemporaryFolder ;

import java.awt.Color ;
import java.awt.Graphics2D ;
import java.awt.image.BufferedImage ;
import java.io.File ;
import java.util.ArrayList ;
import java.util.List ;
import java.util.Set ;
import java.util.concurrent.CancellationException ;

import static org.junit.Assert.* ;

/** A made-up video: a painting that gains a patch every ten samples, with a hand over it in some. */
public class HandFinderTest {

    private static final Quad         PAPER = Quad.rect( 60, 40, 360, 200 ) ;
    private static final Set<Integer> HANDS = Set.of( 3, 4, 5, 12, 13, 14, 15, 16, 17, 18, 25, 31 ) ;

    @Rule public final TemporaryFolder tmp = new TemporaryFolder() ;
    private HandFinder finder ;

    @Before
    public void look() throws Exception {
        List<HandFinder.Sample> l = new ArrayList<>() ;
        for( int i = 0; i < 40; i++ ) {
            File f = new File( tmp.getRoot(), i + ".png" ) ;
            Pictures.writePng( picture( i, HANDS.contains( i ) ), f ) ;
            l.add( new HandFinder.Sample( i * 5, f, PAPER ) ) ;
        }
        finder = HandFinder.look( l, p -> {}, () -> false ) ;
    }

    private static BufferedImage picture( int i, boolean hand ) {
        BufferedImage p = new BufferedImage( 480, 270, BufferedImage.TYPE_INT_RGB ) ;
        Graphics2D g = p.createGraphics() ;
        g.setColor( new Color( 90, 80, 70 ) ) ;
        g.fillRect( 0, 0, 480, 270 ) ;
        g.setColor( new Color( 240, 238, 230 ) ) ;
        g.fillRect( 60, 40, 360, 200 ) ;
        g.setColor( new Color( 60, 90, 160 ) ) ;
        for( int k = 0; k <= i / 10; k++ ) g.fillRect( 90 + k * 75, 70, 50, 60 ) ;
        if( hand ) {
            g.setColor( new Color( 190, 130, 110 ) ) ;
            g.fillRect( 180 + i % 3 * 12, 150, 70, 120 ) ;
        }
        g.dispose() ;
        return p ;
    }

    @Test
    public void tellsHandsFromPaint() {
        for( int i = 0; i < finder.size(); i++ ) assertEquals( "sample " + i, !HANDS.contains( i ), finder.isClear( i ) ) ;
    }

    @Test
    public void judgesPicturesBetweenTheSamples() {
        assertTrue(  finder.isClear( picture( 22, false ), PAPER, 111.2 ) ) ;
        assertFalse( finder.isClear( picture( 22, true ),  PAPER, 111.2 ) ) ;
    }

    @Test
    public void suggestsOneClearFrameForEachChange() {
        List<Integer> l = finder.suggest( List.of(), 60 ) ;
        assertEquals( List.of( 0, 10, 20, 30 ), l ) ;
        assertEquals( "nothing like what is kept already", List.of( 0, 10, 30 ), finder.suggest( List.of( 19 ), 60 ).stream().filter( i -> i != 20 ).toList() ) ;
        assertFalse( finder.suggest( List.of( 19, 21 ), 60 ).contains( 22 ) ) ;
    }

    @Test( expected = CancellationException.class )
    public void canBeStopped() throws Exception {
        HandFinder.look( List.of( new HandFinder.Sample( 0, new File( tmp.getRoot(), "0.png" ), PAPER ) ), p -> {}, () -> true ) ;
    }
}
