package com.sandy.arttutor.image;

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

import static org.junit.Assert.assertEquals ;

public class LookAlikesTest {

    @Rule public final TemporaryFolder tmp = new TemporaryFolder() ;

    /** @param painted how many rows of 1000 are painted in each stage */
    private LookAlikes stages( int light, int... painted ) throws Exception {
        List<File> l = new ArrayList<>() ;
        for( int i = 0; i < painted.length; i++ ) {
            int paper = 235 - i * light ;
            BufferedImage p = new BufferedImage( 600 + i % 2, 1000, BufferedImage.TYPE_INT_RGB ) ;     // crops differ by a pixel
            Graphics2D g = p.createGraphics() ;
            g.setColor( new Color( paper, paper, paper ) ) ;
            g.fillRect( 0, 0, 601, 1000 ) ;
            g.setColor( new Color( 60 - i * light, 90 - i * light, 160 - i * light ) ) ;
            g.fillRect( 0, 0, 601, painted[i] ) ;
            g.dispose() ;
            File f = new File( tmp.getRoot(), i + ".png" ) ;
            Pictures.writePng( p, f ) ;
            l.add( f ) ;
        }
        return LookAlikes.compare( l, p -> {}, () -> false ) ;
    }

    @Test
    public void groupsNeighboursThatLookTheSame() throws Exception {
        LookAlikes a = stages( 1, 100, 100, 200, 300, 300, 300, 100 ) ;
        assertEquals( "not the last, which is like the first but far from it", List.of( List.of( 0, 1 ), List.of( 3, 4, 5 ) ), a.groups( 0.001, Set.of() ) ) ;
        assertEquals( "leaving some out", List.of( List.of( 3, 5 ) ), a.groups( 0.001, Set.of( 1, 4 ) ) ) ;
    }

    @Test
    public void manySmallStepsAreNotOneGroup() throws Exception {
        LookAlikes a = stages( 0, 100, 108, 116, 124, 132, 140 ) ;
        assertEquals( List.of(), a.groups( 0.001, Set.of() ) ) ;
        assertEquals( "each pair differs by about 0.8%", List.of( List.of( 0, 1 ), List.of( 2, 3 ), List.of( 4, 5 ) ), a.groups( 0.0125, Set.of() ) ) ;
    }

    @Test
    public void nothingToCompare() throws Exception {
        assertEquals( List.of(), LookAlikes.compare( List.of(), p -> {}, () -> false ).groups( 0.01, Set.of() ) ) ;
    }
}
