package com.sandy.arttutor.core;

import java.util.List ;

/**
 * The four corners of a picture in a video frame, in the frame's pixels:
 * top left, top right, bottom right, bottom left. The paper is rarely quite
 * square to the camera, so it is a quadrilateral, not a rectangle.
 */
public record Quad( Pt topLeft, Pt topRight, Pt bottomRight, Pt bottomLeft ) {

    public static Quad rect( double x, double y, double w, double h ) {
        return new Quad( new Pt( x, y ), new Pt( x + w, y ), new Pt( x + w, y + h ), new Pt( x, y + h ) ) ;
    }

    public static Quad of( List<Pt> c ) {
        if( c.size() != 4 ) throw new IllegalArgumentException( "a crop needs four corners" ) ;
        return new Quad( c.get( 0 ), c.get( 1 ), c.get( 2 ), c.get( 3 ) ) ;
    }

    public List<Pt> corners() {
        return List.of( topLeft, topRight, bottomRight, bottomLeft ) ;
    }

    public Quad with( int corner, Pt p ) {
        Pt[] c = corners().toArray( new Pt[4] ) ;
        c[corner] = p ;
        return of( List.of( c ) ) ;
    }

    /** The mean of the top and bottom edges. */
    public double width() {
        return ( topLeft.distance( topRight ) + bottomLeft.distance( bottomRight ) ) / 2 ;
    }

    /** The mean of the left and right edges. */
    public double height() {
        return ( topLeft.distance( bottomLeft ) + topRight.distance( bottomRight ) ) / 2 ;
    }

    /** True if the corners go round clockwise without crossing, so it can be straightened. */
    public boolean isUsable() {
        List<Pt> c = corners() ;
        for( int i = 0; i < 4; i++ ) {
            Pt a = c.get( i ), b = c.get( ( i + 1 ) % 4 ), d = c.get( ( i + 2 ) % 4 ) ;
            double cross = ( b.x() - a.x() ) * ( d.y() - b.y() ) - ( b.y() - a.y() ) * ( d.x() - b.x() ) ;
            if( !( cross > 1 ) ) return false ;
        }
        return width() >= 8 && height() >= 8 ;
    }

    /** Moved in from every edge by px, measured in the straightened picture. */
    public Quad inset( double px ) {
        double w = width(), h = height() ;
        if( px <= 0 || w <= 2 * px + 4 || h <= 2 * px + 4 ) return this ;
        return Homography.between( rect( 0, 0, w, h ), this ).map( rect( px, px, w - 2 * px, h - 2 * px ) ) ;
    }
}
