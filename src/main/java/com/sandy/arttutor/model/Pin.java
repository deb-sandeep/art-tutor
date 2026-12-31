package com.sandy.arttutor.model;

/**
 * Which picture is shown in the picture-in-picture window.
 *
 * @param stage its place among the stages; 0 for the original and the final painting
 */
public record Pin( Shown what, int stage ) {

    public static final Pin FINAL = new Pin( Shown.FINAL, 0 ) ;

    /** As saved in the preferences: "FINAL:0". */
    public String toText() {
        return what + ":" + stage ;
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
