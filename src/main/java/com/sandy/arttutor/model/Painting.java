package com.sandy.arttutor.model;

import com.sandy.arttutor.core.TimeCode ;
import com.sandy.arttutor.core.Tutorial.Picture ;
import com.sandy.arttutor.io.PaintingsFile ;

/**
 * A picture in the Paintings panel.
 *
 * @param stage its place among the stages; -1 for the original and the final painting
 */
public record Painting( Kind kind, Picture picture, int stage ) {

    public enum Kind { ORIGINAL, SKETCH, FINAL, ADDED }

    /** What it is called when hidden; stays the same if other stages are removed. */
    public String key() {
        return kind == Kind.ORIGINAL ? PaintingsFile.ORIGINAL : kind == Kind.FINAL ? PaintingsFile.FINAL : picture.image() ;
    }

    public String title() {
        return switch( kind ) {
            case ORIGINAL -> "Original" ;
            case SKETCH   -> "Sketch" ;
            case FINAL    -> "Final painting" ;
            case ADDED    -> TimeCode.label( picture.time() ) ;
        } ;
    }

    public Pin pin() {
        return switch( kind ) {
            case ORIGINAL -> new Pin( Shown.REFERENCE, 0 ) ;
            case FINAL    -> Pin.FINAL ;
            default       -> new Pin( Shown.STAGE, stage ) ;
        } ;
    }
}
