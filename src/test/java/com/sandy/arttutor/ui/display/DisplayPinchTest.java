package com.sandy.arttutor.ui.display;

import com.sandy.arttutor.ui.TutorActionsForTest ;
import org.junit.Test ;

import javax.swing.SwingUtilities ;
import java.awt.Component ;
import java.awt.Container ;
import java.awt.Point ;

import static org.junit.Assert.* ;

public class DisplayPinchTest {

    @Test
    public void zoomsThePictureUnderThePointer() throws Exception {
        SwingUtilities.invokeAndWait( () -> {
            DisplayPanel d = TutorActionsForTest.displayPanel() ;
            d.setSize( 900, 700 ) ;
            layOut( d ) ;
            ZoomView large = find( d, ZoomView.class ), small = named( d, "picture" ) ;
            small.setVisible( true ) ;
            d.pinch( 1.5, SwingUtilities.convertPoint( small, new Point( 40, 40 ), d ) ) ;
            assertEquals( 1.5, small.getLook().zoom(), 1e-6 ) ;
            assertEquals( 1, large.getLook().zoom(), 0 ) ;
            d.pinch( 2, SwingUtilities.convertPoint( large, new Point( 40, 40 ), d ) ) ;
            assertEquals( 2, large.getLook().zoom(), 1e-6 ) ;
            assertEquals( 1.5, small.getLook().zoom(), 1e-6 ) ;
            d.pinch( 2, new Point( 10, 10 ) ) ;       // the header
            d.pinch( 2, null ) ;
            for( int i = 0; i < 20; i++ ) d.pinch( 1.005, SwingUtilities.convertPoint( small, new Point( 40, 40 ), d ) ) ;
            assertTrue( "a slow pinch adds up", small.getLook().zoom() > 1.6 ) ;
            assertEquals( 2, large.getLook().zoom(), 1e-6 ) ;
        } ) ;
    }

    private static void layOut( Container c ) {
        c.doLayout() ;
        for( Component k : c.getComponents() ) if( k instanceof Container d ) layOut( d ) ;
    }

    private static ZoomView named( Container c, String name ) {
        for( Component k : c.getComponents() ) {
            if( name.equals( k.getName() ) && k instanceof ZoomView v ) return v ;
            ZoomView v = k instanceof Container d ? named( d, name ) : null ;
            if( v != null ) return v ;
        }
        return null ;
    }

    private static <T> T find( Container c, Class<T> type ) {
        for( Component k : c.getComponents() ) {
            if( k.getClass() == type ) return type.cast( k ) ;
            T t = k instanceof Container d ? find( d, type ) : null ;
            if( t != null ) return t ;
        }
        return null ;
    }
}
