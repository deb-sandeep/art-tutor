package com.sandy.arttutor.ui.common;

import javax.swing.JComponent ;
import java.lang.reflect.Proxy ;
import java.util.function.DoubleConsumer ;

/**
 * Two-finger pinches on a Mac's trackpad. Swing has no event for them, but
 * Java on macOS reports them through {@code com.apple.eawt.event}, which the
 * launch script opens to the app with {@code --add-exports}. Without that, or
 * on another system, nothing happens and ⌘-scroll still zooms.
 */
public final class Pinch {

    private static final String APPLE = "com.apple.eawt.event." ;

    private Pinch() {}

    /**
     * @param onPinch takes how much to scale by, many times during a pinch:
     *                above 1 as the fingers part, below as they close
     * @return false if pinches aren't available
     */
    public static boolean listen( JComponent c, DoubleConsumer onPinch ) {
        try {
            Class<?> any     = Class.forName( APPLE + "GestureListener" ) ;
            Class<?> magnify = Class.forName( APPLE + "MagnificationListener" ) ;
            var amount  = Class.forName( APPLE + "MagnificationEvent" ).getMethod( "getMagnification" ) ;
            var consume = Class.forName( APPLE + "GestureEvent" ).getMethod( "consume" ) ;
            Object listener = Proxy.newProxyInstance( Pinch.class.getClassLoader(), new Class<?>[]{ magnify }, ( self, m, args ) -> switch( m.getName() ) {
                case "magnify" -> {
                    onPinch.accept( Math.max( 0.2, 1 + (Double) amount.invoke( args[0] ) ) ) ;
                    consume.invoke( args[0] ) ;           // not also for what is behind
                    yield null ;
                }
                case "equals"   -> self == args[0] ;
                case "hashCode" -> System.identityHashCode( self ) ;
                default         -> "Pinch" ;
            } ) ;
            Class.forName( APPLE + "GestureUtilities" ).getMethod( "addGestureListenerTo", JComponent.class, any ).invoke( null, c, listener ) ;
            return true ;
        }
        catch( ReflectiveOperationException | RuntimeException | LinkageError e ) {
            return false ;
        }
    }
}
