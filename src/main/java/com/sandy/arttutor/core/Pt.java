package com.sandy.arttutor.core;

/** A point in a frame's pixels. */
public record Pt( double x, double y ) {

    public double distance( Pt o ) {
        return Math.hypot( x - o.x, y - o.y ) ;
    }
}
