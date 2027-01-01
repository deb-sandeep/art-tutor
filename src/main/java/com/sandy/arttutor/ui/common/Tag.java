package com.sandy.arttutor.ui.common;

import com.sandy.arttutor.ui.theme.UiKeys ;

import java.awt.BasicStroke ;
import java.awt.Color ;
import java.awt.Graphics2D ;
import java.awt.geom.Ellipse2D ;
import java.awt.geom.Path2D ;

/** The mark on a stage that is in the Paintings panel: a luggage label, filled if it is to be seen there. */
public final class Tag {

    private Tag() {}

    public static void paint( Graphics2D g0, double x, double y, double width, boolean filled ) {
        Graphics2D g = (Graphics2D) g0.create() ;
        double h = width * 0.62, nose = h / 2 ;
        Path2D p = new Path2D.Double() ;
        p.moveTo( x, y + h / 2 ) ;
        p.lineTo( x + nose, y ) ;
        p.lineTo( x + width, y ) ;
        p.lineTo( x + width, y + h ) ;
        p.lineTo( x + nose, y + h ) ;
        p.closePath() ;
        Ellipse2D hole = new Ellipse2D.Double( x + nose - 1, y + h / 2 - 1.5, 3, 3 ) ;
        Color c = UiKeys.color( UiKeys.CHOSEN ) ;
        // White round it, so that it is seen against any painting
        g.setColor( Color.WHITE ) ;
        g.setStroke( new BasicStroke( 4.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND ) ) ;
        g.draw( p ) ;
        g.setColor( c ) ;
        g.setStroke( new BasicStroke( 1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND ) ) ;
        g.draw( p ) ;
        if( filled ) g.fill( p ) ;
        g.setColor( filled ? Color.WHITE : c ) ;
        g.fill( hole ) ;
        g.dispose() ;
    }
}
