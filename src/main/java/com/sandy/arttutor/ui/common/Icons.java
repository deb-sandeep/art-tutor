package com.sandy.arttutor.ui.common;

import com.formdev.flatlaf.FlatClientProperties ;

import javax.swing.AbstractButton ;
import javax.swing.Action ;
import javax.swing.Icon ;
import javax.swing.UIManager ;
import java.awt.BasicStroke ;
import java.awt.Color ;
import java.awt.Component ;
import java.awt.Graphics ;
import java.awt.Graphics2D ;
import java.awt.RenderingHints ;
import java.awt.geom.Arc2D ;
import java.awt.geom.Ellipse2D ;
import java.awt.geom.Line2D ;
import java.awt.geom.Path2D ;
import java.awt.geom.Rectangle2D ;
import java.awt.geom.RoundRectangle2D ;
import java.beans.PropertyChangeListener ;

/**
 * The app's icons, drawn as lines in a 16 × 16 grid so they are sharp at
 * any scale and take their colour from the theme (greyed when the button is
 * disabled). {@link #iconOnly} turns a text button into an icon button whose
 * label moves to its tooltip.
 */
public final class Icons {

    public enum Glyph {
        NEW_FILE, OPEN_FOLDER, SUN, MOON, CLOSE, RESET, GRID,
        CROP, CHECK, MINIMIZE, MAXIMIZE, RESTORE, SEARCH, LOCATE,
        PLAY, PAUSE, PREVIOUS, NEXT, FIRST, LAST, PREVIOUS_UP, NEXT_DOWN, FIRST_UP, LAST_DOWN, MINUS, PLUS, REFERENCE, SKETCH, FINAL, PICTURE_IN_PICTURE, ADD_PICTURE, WINDOWS,
        BOOKMARK, BOOKMARKS_ONLY, HIDE, TRASH, TOOLBAR, FRAMES_PLACE, NEXT_FRAME, DUPLICATES, COLLAPSE_ALL, EXPAND_ALL, LAYERS,
        ZOOM_IN, ZOOM_OUT, PAN
    }

    private Icons() {}

    /** The glyph at 16 px. */
    public static Icon of( Glyph g ) {
        return new GlyphIcon( g, 16, null ) ;
    }

    /** The glyph at 16 px in a colour of its own, for use on a picture rather than a button. */
    public static Icon of( Glyph g, Color ink ) {
        return new GlyphIcon( g, 16, ink ) ;
    }

    public static Icon of( Glyph g, int size ) {
        return new GlyphIcon( g, size, null ) ;
    }

    /** The action property that keeps the glyph {@link #withIcon} gave it. */
    private static final String GLYPH_KEY = "Icons.glyph" ;

    /** Gives an action an icon, so menus show it next to the text and buttons can show it alone. */
    public static Action withIcon( Action a, Glyph g ) {
        a.putValue( Action.SMALL_ICON, of( g ) ) ;
        a.putValue( GLYPH_KEY, g ) ;
        return a ;
    }

    /** The glyph {@link #withIcon} gave the action; null if it has none. */
    public static Glyph glyphOf( Action a ) {
        return (Glyph) a.getValue( GLYPH_KEY ) ;
    }

    /**
     * Makes b show only the glyph. Its label (button text, or the action's
     * name) becomes the tooltip's first line, above any description; later
     * changes to either keep the tooltip in step, so a label like
     * "Update “Storm”" still reads in full.
     */
    public static <B extends AbstractButton> B iconOnly( B b, Glyph g ) {
        b.setIcon( of( g ) ) ;
        b.putClientProperty( FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_TOOLBAR_BUTTON ) ;
        b.setFocusable( false ) ;
        TooltipKeeper keeper = new TooltipKeeper( b ) ;
        if( b.getAction() != null ) {
            b.setHideActionText( true ) ;
            b.getAction().addPropertyChangeListener( keeper ) ;
        }
        b.addPropertyChangeListener( "text", keeper ) ;
        b.addPropertyChangeListener( "ToolTipText", keeper ) ;
        keeper.capture() ;
        return b ;
    }

    /** Keeps "label + description" in the tooltip while the button's text stays empty. */
    private static final class TooltipKeeper implements PropertyChangeListener {
        private final AbstractButton b ;
        private String  label = "" ;
        private String  description ;
        private boolean busy ;

        TooltipKeeper( AbstractButton b ) {
            this.b = b ;
        }

        void capture() {
            Action a = b.getAction() ;
            label       = a != null ? text( a.getValue( Action.NAME ) ) : text( b.getText() ) ;
            description = a != null ? (String) a.getValue( Action.SHORT_DESCRIPTION ) : b.getToolTipText() ;
            apply() ;
        }

        @Override
        public void propertyChange( java.beans.PropertyChangeEvent e ) {
            if( busy ) return ;
            String p = e.getPropertyName() ;
            if( "text".equals( p ) ) {
                String t = text( e.getNewValue() ) ;
                if( t.isEmpty() ) return ;
                label = t ;
            }
            else if( "ToolTipText".equals( p ) ) {
                description = (String) e.getNewValue() ;
            }
            else if( Action.NAME.equals( p ) ) {
                label = text( e.getNewValue() ) ;
            }
            else if( Action.SHORT_DESCRIPTION.equals( p ) ) {
                description = (String) e.getNewValue() ;
            }
            else return ;
            apply() ;
        }

        private void apply() {
            busy = true ;
            try {
                if( b.getText() != null && !b.getText().isEmpty() ) b.setText( "" ) ;
                String d = description == null ? "" : description.replaceAll( "(?i)</?html>", "" ) ;
                String tip ;
                if( label.isEmpty() )                         tip = d.isEmpty() ? null : description ;
                else if( d.isEmpty() || d.equals( label ) )   tip = label ;
                else tip = "<html><b>" + escape( label ) + "</b><br>" + d + "</html>" ;
                b.setToolTipText( tip ) ;
            }
            finally {
                busy = false ;
            }
        }

        private static String text( Object o ) {
            return o == null ? "" : o.toString().replaceAll( "(?i)</?html>", "" ).trim() ;
        }

        private static String escape( String s ) {
            return s.replace( "&", "&amp;" ).replace( "<", "&lt;" ) ;
        }
    }

    // ---------------- Drawing ----------------

    private static final class GlyphIcon implements Icon {
        private final Glyph glyph ;
        private final int   size ;
        private final Color own ;       // null for the theme's

        GlyphIcon( Glyph glyph, int size, Color own ) {
            this.glyph = glyph ;
            this.size  = size ;
            this.own   = own ;
        }

        @Override public int getIconWidth()  { return size ; }
        @Override public int getIconHeight() { return size ; }

        @Override
        public void paintIcon( Component c, Graphics g0, int x, int y ) {
            Graphics2D g = (Graphics2D) g0.create() ;
            try {
                g.setRenderingHint( RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON ) ;
                g.setRenderingHint( RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE ) ;
                g.translate( x, y ) ;
                g.scale( size / 16.0, size / 16.0 ) ;
                boolean enabled = c == null || c.isEnabled() ;
                Color ink = UIManager.getColor( enabled ? "Button.foreground" : "Button.disabledText" ) ;
                if( own != null ) ink = own ;
                if( ink == null ) ink = enabled ? Color.DARK_GRAY : Color.GRAY ;
                Color paper = UIManager.getColor( "Button.background" ) ;
                if( paper == null ) paper = Color.WHITE ;
                g.setColor( ink ) ;
                g.setStroke( new BasicStroke( 1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND ) ) ;
                draw( g, glyph, ink, paper ) ;
            }
            finally {
                g.dispose() ;
            }
        }
    }

    private static void draw( Graphics2D g, Glyph glyph, Color ink, Color paper ) {
        switch( glyph ) {
            case NEW_FILE:
                page( g ) ;
                plus( g, 8, 9.5, 2.5 ) ;
                break ;
            case OPEN_FOLDER:
                folder( g ) ;
                break ;
            case SEARCH:
                magnifier( g ) ;
                break ;
            case SUN:
                g.draw( new Ellipse2D.Double( 5, 5, 6, 6 ) ) ;
                for( int i = 0; i < 8; i++ ) {
                    double a = Math.PI / 4 * i ;
                    g.draw( new Line2D.Double( 8 + 4.8 * Math.cos( a ), 8 + 4.8 * Math.sin( a ),
                                               8 + 6.6 * Math.cos( a ), 8 + 6.6 * Math.sin( a ) ) ) ;
                }
                break ;
            case MOON: {
                Path2D p = new Path2D.Double() ;
                p.append( new Arc2D.Double( 2, 2, 12, 12, 70, 260, Arc2D.OPEN ), false ) ;
                p.append( new Arc2D.Double( 5.5, 0.5, 10, 10, 250, -150, Arc2D.OPEN ), true ) ;
                g.draw( p ) ;
                break ;
            }
            case CLOSE:
                g.draw( new Line2D.Double( 4, 4, 12, 12 ) ) ;
                g.draw( new Line2D.Double( 12, 4, 4, 12 ) ) ;
                break ;
            case LOCATE:
                g.draw( new Ellipse2D.Double( 3.5, 3.5, 9, 9 ) ) ;
                g.draw( new Line2D.Double( 8, 0.8, 8, 4 ) ) ;
                g.draw( new Line2D.Double( 8, 12, 8, 15.2 ) ) ;
                g.draw( new Line2D.Double( 0.8, 8, 4, 8 ) ) ;
                g.draw( new Line2D.Double( 12, 8, 15.2, 8 ) ) ;
                g.fill( new Ellipse2D.Double( 6.7, 6.7, 2.6, 2.6 ) ) ;
                break ;
            case CHECK:
                polyline( g, 2.5, 8.5, 6.5, 12.5, 13.5, 3.5 ) ;
                break ;
            case RESET: {
                g.draw( new Arc2D.Double( 2.5, 2.5, 11, 11, 120, 280, Arc2D.OPEN ) ) ;
                polyline( g, 2.3, 2.6, 3.8, 5.6, 7, 4.4 ) ;
                break ;
            }
            case CROP:            // two crossing L-shaped crop marks
                polyline( g, 4.5, 1, 4.5, 11.5, 15, 11.5 ) ;
                polyline( g, 1, 4.5, 11.5, 4.5, 11.5, 15 ) ;
                break ;
            case GRID:            // a frame split into thirds
                g.draw( new RoundRectangle2D.Double( 1.5, 1.5, 13, 13, 2, 2 ) ) ;
                g.draw( new Line2D.Double( 5.8, 1.5, 5.8, 14.5 ) ) ;
                g.draw( new Line2D.Double( 10.2, 1.5, 10.2, 14.5 ) ) ;
                g.draw( new Line2D.Double( 1.5, 5.8, 14.5, 5.8 ) ) ;
                g.draw( new Line2D.Double( 1.5, 10.2, 14.5, 10.2 ) ) ;
                break ;
            case MINIMIZE:    // the usual window buttons: a bar, a window, two windows
                g.draw( new Line2D.Double( 3.5, 12, 12.5, 12 ) ) ;
                break ;
            case MAXIMIZE:
                g.draw( new RoundRectangle2D.Double( 3, 3, 10, 10, 1.5, 1.5 ) ) ;
                break ;
            case RESTORE:
                g.draw( new RoundRectangle2D.Double( 2.5, 5.5, 8, 8, 1.5, 1.5 ) ) ;
                polyline( g, 5.5, 5.2, 5.5, 2.5, 13.5, 2.5, 13.5, 10.5, 10.8, 10.5 ) ;
                break ;
            case WINDOWS:         // one window behind another
                g.draw( new Rectangle2D.Double( 1.5, 5.5, 9, 8 ) ) ;
                polyline( g, 5, 5, 5, 2.5, 14.5, 2.5, 14.5, 10.5, 11, 10.5 ) ;
                break ;
            case ADD_PICTURE:     // a window with a plus
                g.draw( new RoundRectangle2D.Double( 1.5, 2.5, 13, 11, 2, 2 ) ) ;
                plus( g, 8, 8, 2.8 ) ;
                break ;
            case HIDE:            // an eye crossed out
                g.draw( new java.awt.geom.QuadCurve2D.Double( 1.5, 8, 8, 1.5, 14.5, 8 ) ) ;
                g.draw( new java.awt.geom.QuadCurve2D.Double( 1.5, 8, 8, 14.5, 14.5, 8 ) ) ;
                g.draw( new Ellipse2D.Double( 6.2, 6.2, 3.6, 3.6 ) ) ;
                g.draw( new Line2D.Double( 3, 13.5, 13, 2.5 ) ) ;
                break ;
            case TRASH:
                g.draw( new Line2D.Double( 2.5, 4, 13.5, 4 ) ) ;
                polyline( g, 6, 4, 6, 2, 10, 2, 10, 4 ) ;
                polyline( g, 4, 4, 4.7, 14, 11.3, 14, 12, 4 ) ;
                g.draw( new Line2D.Double( 6.8, 6.8, 6.8, 11.3 ) ) ;
                g.draw( new Line2D.Double( 9.2, 6.8, 9.2, 11.3 ) ) ;
                break ;
            case FRAMES_PLACE:    // a window with a column at the side
                g.draw( new RoundRectangle2D.Double( 1.5, 2.5, 13, 11, 2, 2 ) ) ;
                g.fill( new Rectangle2D.Double( 10, 3, 4, 10 ) ) ;
                break ;
            case NEXT_FRAME:      // on to the next picture
                fillShape( g, 1.5, 3.5, 7, 8, 1.5, 12.5 ) ;
                g.draw( new Rectangle2D.Double( 9, 3.5, 5.5, 9 ) ) ;
                break ;
            case DUPLICATES:      // two alike, one behind the other
                g.draw( new Rectangle2D.Double( 5, 5.5, 9, 8 ) ) ;
                polyline( g, 11, 2.5, 2, 2.5, 2, 10.5 ) ;
                break ;
            case COLLAPSE_ALL:    // arrows towards a line
                g.draw( new Line2D.Double( 2.5, 8, 13.5, 8 ) ) ;
                polyline( g, 5, 2, 8, 5, 11, 2 ) ;
                polyline( g, 5, 14, 8, 11, 11, 14 ) ;
                break ;
            case EXPAND_ALL:      // and away from it
                g.draw( new Line2D.Double( 2.5, 8, 13.5, 8 ) ) ;
                polyline( g, 5, 5, 8, 2, 11, 5 ) ;
                polyline( g, 5, 11, 8, 14, 11, 11 ) ;
                break ;
            case LAYERS:          // three panes behind each other
                polyline( g, 8, 1.8, 14.2, 5, 8, 8.2, 1.8, 5, 8, 1.8 ) ;
                polyline( g, 1.8, 8, 8, 11.2, 14.2, 8 ) ;
                polyline( g, 1.8, 11, 8, 14.2, 14.2, 11 ) ;
                break ;
            case TOOLBAR:         // a window with a row of buttons
                g.draw( new RoundRectangle2D.Double( 1.5, 2.5, 13, 11, 2, 2 ) ) ;
                g.draw( new Line2D.Double( 1.5, 6.8, 14.5, 6.8 ) ) ;
                for( double x : new double[]{ 3.6, 6.4, 9.2 } ) g.fill( new Ellipse2D.Double( x, 4, 1.4, 1.4 ) ) ;
                break ;
            case BOOKMARK:
                polyline( g, 4.5, 2.5, 11.5, 2.5, 11.5, 13.5, 8, 10.3, 4.5, 13.5, 4.5, 2.5 ) ;
                break ;
            case BOOKMARKS_ONLY:  // a funnel
                polyline( g, 2, 3, 14, 3, 9.5, 8.5, 9.5, 13.5, 6.5, 11.8, 6.5, 8.5, 2, 3 ) ;
                break ;
            case PLAY:
                fillShape( g, 4, 2.5, 13.5, 8, 4, 13.5 ) ;
                break ;
            case PAUSE:
                g.fill( new Rectangle2D.Double( 3.5, 2.5, 3.2, 11 ) ) ;
                g.fill( new Rectangle2D.Double( 9.3, 2.5, 3.2, 11 ) ) ;
                break ;
            case PREVIOUS:
                polyline( g, 10.5, 3, 5.5, 8, 10.5, 13 ) ;
                break ;
            case NEXT:
                polyline( g, 5.5, 3, 10.5, 8, 5.5, 13 ) ;
                break ;
            case FIRST:
                g.draw( new Line2D.Double( 3, 3, 3, 13 ) ) ;
                fillShape( g, 13, 3, 5.5, 8, 13, 13 ) ;
                break ;
            case LAST:
                g.draw( new Line2D.Double( 13, 3, 13, 13 ) ) ;
                fillShape( g, 3, 3, 10.5, 8, 3, 13 ) ;
                break ;
            case PREVIOUS_UP:
                polyline( g, 3, 10.5, 8, 5.5, 13, 10.5 ) ;
                break ;
            case NEXT_DOWN:
                polyline( g, 3, 5.5, 8, 10.5, 13, 5.5 ) ;
                break ;
            case FIRST_UP:
                g.draw( new Line2D.Double( 3, 3, 13, 3 ) ) ;
                fillShape( g, 3, 13, 8, 5.5, 13, 13 ) ;
                break ;
            case LAST_DOWN:
                g.draw( new Line2D.Double( 3, 13, 13, 13 ) ) ;
                fillShape( g, 3, 3, 8, 10.5, 13, 3 ) ;
                break ;
            case MINUS:
                g.draw( new Line2D.Double( 3.5, 8, 12.5, 8 ) ) ;
                break ;
            case PLUS:
                plus( g, 8, 8, 4.5 ) ;
                break ;
            case REFERENCE:       // a photo: frame, hills and sun
                g.draw( new RoundRectangle2D.Double( 1.5, 2.5, 13, 11, 2, 2 ) ) ;
                polyline( g, 2, 12, 6, 7.5, 9, 10.5, 11, 8.5, 14, 11.5 ) ;
                g.fill( new Ellipse2D.Double( 9.6, 4.4, 2.4, 2.4 ) ) ;
                break ;
            case SKETCH:          // a pencil
                polyline( g, 2.5, 13.5, 3.3, 10, 11, 2.3, 13.7, 5, 6, 12.7, 2.5, 13.5 ) ;
                g.draw( new Line2D.Double( 9.2, 4.1, 11.9, 6.8 ) ) ;
                break ;
            case ZOOM_IN:
                magnifier( g ) ;
                plus( g, 6.5, 6.5, 2.5 ) ;
                break ;
            case ZOOM_OUT:
                magnifier( g ) ;
                g.draw( new Line2D.Double( 4, 6.5, 9, 6.5 ) ) ;
                break ;
            case PAN:             // arrows all four ways
                plus( g, 8, 8, 6 ) ;
                polyline( g, 6.2, 3.6, 8, 1.8, 9.8, 3.6 ) ;
                polyline( g, 6.2, 12.4, 8, 14.2, 9.8, 12.4 ) ;
                polyline( g, 3.6, 6.2, 1.8, 8, 3.6, 9.8 ) ;
                polyline( g, 12.4, 6.2, 14.2, 8, 12.4, 9.8 ) ;
                break ;
            case PICTURE_IN_PICTURE:
                g.draw( new RoundRectangle2D.Double( 1.5, 2.5, 13, 11, 2, 2 ) ) ;
                g.fill( new Rectangle2D.Double( 7.5, 7.5, 5, 4 ) ) ;
                break ;
            case FINAL:           // a finishing flag
                g.draw( new Line2D.Double( 4, 1.5, 4, 14.5 ) ) ;
                fillShape( g, 4, 2, 13, 5, 4, 8.5 ) ;
                break ;
            default:
                throw new IllegalArgumentException( glyph.name() ) ;
        }
    }

    private static void page( Graphics2D g ) {
        polyline( g, 9.5, 1.5, 3, 1.5, 3, 14.5, 13, 14.5, 13, 5 ) ;
        polyline( g, 9.5, 1.5, 13, 5, 9.5, 5, 9.5, 1.5 ) ;
    }

    private static void folder( Graphics2D g ) {
        Path2D p = new Path2D.Double() ;
        p.moveTo( 1.5, 13.5 ) ;
        p.lineTo( 1.5, 3 ) ;
        p.lineTo( 6, 3 ) ;
        p.lineTo( 7.5, 4.5 ) ;
        p.lineTo( 13, 4.5 ) ;
        p.lineTo( 13, 6.5 ) ;
        g.draw( p ) ;
        Path2D q = new Path2D.Double() ;
        q.moveTo( 1.5, 13.5 ) ;
        q.lineTo( 4, 6.5 ) ;
        q.lineTo( 15, 6.5 ) ;
        q.lineTo( 12.5, 13.5 ) ;
        q.closePath() ;
        g.draw( q ) ;
    }

    private static void magnifier( Graphics2D g ) {
        g.draw( new Ellipse2D.Double( 1.5, 1.5, 10, 10 ) ) ;
        g.setStroke( new BasicStroke( 2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND ) ) ;
        g.draw( new Line2D.Double( 10.2, 10.2, 14.3, 14.3 ) ) ;
        g.setStroke( new BasicStroke( 1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND ) ) ;
    }

    private static void plus( Graphics2D g, double cx, double cy, double r ) {
        g.draw( new Line2D.Double( cx - r, cy, cx + r, cy ) ) ;
        g.draw( new Line2D.Double( cx, cy - r, cx, cy + r ) ) ;
    }

    private static void polyline( Graphics2D g, double... xy ) {
        Path2D p = new Path2D.Double() ;
        p.moveTo( xy[0], xy[1] ) ;
        for( int i = 2; i < xy.length; i += 2 ) p.lineTo( xy[i], xy[i + 1] ) ;
        g.draw( p ) ;
    }

    private static void fillShape( Graphics2D g, double... xy ) {
        Path2D p = new Path2D.Double() ;
        p.moveTo( xy[0], xy[1] ) ;
        for( int i = 2; i < xy.length; i += 2 ) p.lineTo( xy[i], xy[i + 1] ) ;
        p.closePath() ;
        g.fill( p ) ;
    }
}
