package com.sandy.arttutor.model;

import java.util.Arrays ;
import java.util.Collection ;
import java.util.List ;
import java.util.Objects ;
import java.util.stream.Collectors ;

/**
 * Which picture is shown in a small window over the display.
 *
 * @param stage its place among the stages; 0 for the original and the final painting
 */
public record Pin( Shown what, int stage ) {

    public static final Pin FINAL = new Pin( Shown.FINAL, 0 ) ;

    /** As saved in the preferences: "FINAL:0". */
    public String toText() {
        return what + ":" + stage ;
    }

    /** Several as text: "FINAL:0;STAGE:12". */
    public static String toText( Collection<Pin> pins ) {
        return pins.stream().map( Pin::toText ).collect( Collectors.joining( ";" ) ) ;
    }

    /** Leaves out what isn't a pin. */
    public static List<Pin> parseAll( String text ) {
        return Arrays.stream( text.split( ";" ) ).map( Pin::parse ).filter( Objects::nonNull ).toList() ;
    }

    /** @return null if the text isn't a pin */
    public static Pin parse( String text ) {
        try {
            String[] p = text.split( ":" ) ;
            return new Pin( Shown.valueOf( p[0] ), Math.max( 0, Integer.parseInt( p[1] ) ) ) ;
        }
        catch( RuntimeException e ) {
            return null ;
        }
    }
}
