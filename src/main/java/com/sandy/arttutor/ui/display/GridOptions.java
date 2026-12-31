package com.sandy.arttutor.ui.display;

import java.awt.BasicStroke ;
import java.awt.Color ;
import java.awt.Graphics2D ;
import java.awt.RenderingHints ;
import java.util.prefs.Preferences ;

/**
 * The grid over the picture: whether it shows, how many squares go across
 * the width, and the lines' colour. The cells are true squares counted from
 * the top-left corner, so the last row is usually cut short; that way the
 * same squares can be drawn on paper of any size. App preferences.
 */
public record GridOptions( boolean showing, int across, Color color ) {

    public static final int   MIN_ACROSS = 2, MAX_ACROSS = 40, DEFAULT_ACROSS = 8 ;
    public static final Color DEFAULT_COLOR = new Color( 0xE6007E ) ;   // stands out on bare paper and dark skies alike

    private static final String PREF_SHOWING = "gridShowing", PREF_ACROSS = "gridAcross", PREF_COLOR = "gridColor" ;

    public GridOptions {
        across = Math.max( MIN_ACROSS, Math.min( MAX_ACROSS, across ) ) ;
        if( color == null ) color = DEFAULT_COLOR ;
    }

    public static GridOptions load( Preferences prefs ) {
        return new GridOptions( prefs.getBoolean( PREF_SHOWING, false ), prefs.getInt( PREF_ACROSS, DEFAULT_ACROSS ),
                                new Color( prefs.getInt( PREF_COLOR, DEFAULT_COLOR.getRGB() ) ) ) ;
    }

    public void save( Preferences prefs ) {
        prefs.putBoolean( PREF_SHOWING, showing ) ;
        prefs.putInt( PREF_ACROSS, across ) ;
        prefs.putInt( PREF_COLOR, color.getRGB() ) ;
    }

    public GridOptions withShowing( boolean b ) { return new GridOptions( b, across, color ) ; }
    public GridOptions withAcross( int n )      { return new GridOptions( showing, n, color ) ; }
    public GridOptions withColor( Color c )     { return new GridOptions( showing, across, c ) ; }

    /** Draws the lines over a w × h picture whose top-left corner is at (0, 0). */
    public void paint( Graphics2D g, int w, int h ) {
        if( !showing ) return ;
        g.setRenderingHint( RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF ) ;
        g.setStroke( new BasicStroke( 1f ) ) ;
        g.setColor( color ) ;
        double cell = w / (double) across ;
        for( int i = 1; i < across; i++ ) {
            int x = (int) Math.round( i * cell ) ;
            g.drawLine( x, 0, x, h - 1 ) ;
        }
        for( int i = 1; i * cell < h - 1; i++ ) {
            int y = (int) Math.round( i * cell ) ;
            g.drawLine( 0, y, w - 1, y ) ;
        }
    }
}
