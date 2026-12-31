package com.sandy.arttutor.ui;

import com.sandy.arttutor.ui.display.GridOptions ;
import org.junit.Test ;

import java.awt.Color ;
import java.awt.image.BufferedImage ;
import java.util.prefs.Preferences ;

import static org.junit.Assert.* ;

public class GridOptionsTest {

    private static final GridOptions ON = new GridOptions( true, 4, Color.GREEN ) ;

    @Test
    public void squaresAreCountedFromTheTopLeft() {
        BufferedImage i = new BufferedImage( 200, 120, BufferedImage.TYPE_INT_RGB ) ;
        ON.paint( i.createGraphics(), 200, 120 ) ;
        StringBuilder x = new StringBuilder(), y = new StringBuilder() ;
        for( int k = 0; k < 200; k++ ) if( i.getRGB( k, 10 ) == Color.GREEN.getRGB() ) x.append( k ).append( ' ' ) ;
        for( int k = 0; k < 120; k++ ) if( i.getRGB( 10, k ) == Color.GREEN.getRGB() ) y.append( k ).append( ' ' ) ;
        assertEquals( "50 100 150 ", x.toString() ) ;
        assertEquals( "50 100 ", y.toString() ) ;
    }

    @Test
    public void savedAndLimited() {
        Preferences p = Preferences.userRoot().node( "grid-test" ) ;
        assertFalse( GridOptions.load( p ).showing() ) ;
        ON.save( p ) ;
        assertEquals( ON, GridOptions.load( p ) ) ;
        assertEquals( GridOptions.MAX_ACROSS, ON.withAcross( 1000 ).across() ) ;
    }
}
