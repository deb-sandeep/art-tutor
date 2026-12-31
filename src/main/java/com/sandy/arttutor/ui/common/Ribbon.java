package com.sandy.arttutor.ui.common;

import com.sandy.arttutor.ui.theme.UiKeys ;

import java.awt.Color ;
import java.awt.Graphics2D ;
import java.awt.Polygon ;

/** The mark on a bookmarked picture. */
public final class Ribbon {

    private Ribbon() {}

    /** Draws it hanging from the top of a picture that ends at x = right. Orange inside white: seen against any painting. */
    public static void paint( Graphics2D g, int right, int top, int width ) {
        int x = right - width - width / 2, h = width * 8 / 5 ;
        Polygon p = new Polygon( new int[]{ x, x + width, x + width, x + width / 2, x }, new int[]{ top, top, top + h, top + h - width / 2, top + h }, 5 ) ;
        g.setColor( UiKeys.color( UiKeys.CHOSEN ) ) ;
        g.fill( p ) ;
        g.setColor( Color.WHITE ) ;
        g.draw( p ) ;
    }
}
