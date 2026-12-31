package com.sandy.arttutor.core;

import org.junit.Test ;

import java.util.List ;

import static org.junit.Assert.* ;

public class CoreTest {

    @Test
    public void times() {
        assertEquals( "0:00", TimeCode.label( 0 ) ) ;
        assertEquals( "3:15", TimeCode.label( 195 ) ) ;
        assertEquals( "3:15.4", TimeCode.label( 195.4 ) ) ;
        assertEquals( "1:00", TimeCode.label( 59.97 ) ) ;
        assertEquals( "40-10", TimeCode.fileStem( 2410 ) ) ;
        assertEquals( "03-15-4", TimeCode.fileStem( 195.4 ) ) ;
        assertEquals( 0, TimeCode.round( -3 ), 0 ) ;
    }

    @Test
    public void quadKnowsIfItIsUsable() {
        Quad q = Quad.rect( 10, 20, 100, 50 ) ;
        assertTrue( q.isUsable() ) ;
        assertFalse( "crossed", new Quad( q.topRight(), q.topLeft(), q.bottomRight(), q.bottomLeft() ).isUsable() ) ;
        assertFalse( "too small", Quad.rect( 0, 0, 3, 3 ).isUsable() ) ;
        Quad in = q.inset( 2 ) ;
        assertEquals( 12, in.topLeft().x(), 1e-6 ) ;
        assertEquals( 68, in.bottomRight().y(), 1e-6 ) ;
    }

    @Test
    public void homographyMapsCornersAndComposes() {
        Quad a = Quad.rect( 0, 0, 100, 60 ) ;
        Quad b = Quad.of( List.of( new Pt( 744, 129 ), new Pt( 1835, 170 ), new Pt( 1815, 814 ), new Pt( 715, 776 ) ) ) ;
        Homography h = Homography.between( a, b ) ;
        same( b, h.map( a ), 1e-6 ) ;
        same( a, h.then( Homography.between( b, a ) ).map( a ), 1e-6 ) ;
        List<Pt> from = List.of( new Pt( 0, 0 ), new Pt( 100, 0 ), new Pt( 100, 60 ), new Pt( 0, 60 ), new Pt( 40, 30 ), new Pt( 70, 10 ) ) ;
        same( b, Homography.fit( from, from.stream().map( h::map ).toList() ).map( a ), 1e-4 ) ;
    }

    @Test( expected = IllegalArgumentException.class )
    public void aTutorialNeedsStages() {
        new Tutorial( "x", null, null, null, List.of() ) ;
    }

    private static void same( Quad e, Quad a, double tolerance ) {
        for( int i = 0; i < 4; i++ ) assertEquals( 0, e.corners().get( i ).distance( a.corners().get( i ) ), tolerance ) ;
    }
}
