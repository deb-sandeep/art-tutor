package com.sandy.arttutor.ui.paintings;

import com.formdev.flatlaf.FlatClientProperties ;
import com.sandy.arttutor.model.Painting ;
import com.sandy.arttutor.model.Painting.Kind ;
import com.sandy.arttutor.model.Shown ;
import com.sandy.arttutor.model.TutorModel ;
import com.sandy.arttutor.model.event.TutorEvent ;
import com.sandy.arttutor.ui.common.Finder ;
import com.sandy.arttutor.ui.common.ImageStore ;
import com.sandy.arttutor.ui.common.PictureView ;
import com.sandy.arttutor.ui.common.Pinch ;
import com.sandy.arttutor.ui.common.Prefs ;
import com.sandy.arttutor.ui.common.SectionPanel ;
import com.sandy.arttutor.ui.display.PaintingView ;
import com.sandy.arttutor.ui.theme.UiKeys ;

import javax.swing.JComponent ;
import javax.swing.JLabel ;
import javax.swing.JPanel ;
import javax.swing.JPopupMenu ;
import javax.swing.JToggleButton ;
import javax.swing.SwingUtilities ;
import javax.swing.Timer ;
import java.awt.Cursor ;
import java.awt.Dimension ;
import java.awt.Graphics ;
import java.awt.Point ;
import java.awt.Rectangle ;
import java.awt.event.MouseAdapter ;
import java.awt.event.MouseEvent ;
import java.util.ArrayList ;
import java.util.HashMap ;
import java.util.List ;
import java.util.Map ;
import java.util.prefs.Preferences ;

/**
 * The original, the sketch, the final painting and the stages the user has
 * added, one above the other. They grow and shrink with the panel so that all
 * are in view; when there are many, in columns. Clicking one shows it in the
 * display panel; clicking again goes back. The buttons underneath show and
 * hide each. Dragging a picture or a button puts it in another place. Each
 * picture can be zoomed; then a drag moves it about, and its bar is for the rest.
 */
public class PaintingsPanel extends SectionPanel {

    private static final int PAD = 8, CAPTION_GAP = 2, GROUP_GAP = 14, CHIP_GAP = 5 ;
    private static final int EDGE = 5, LINE = 3, FRAME = 2 * EDGE ;       // room round a picture for its outline

    /** One painting and what shows it. */
    private record Row( Painting painting, PaintingView view, Rectangle place, JLabel caption, JToggleButton chip ) {}

    /** Beside another painting. @param line where to show it */
    private record Drop( Painting to, boolean after, Rectangle line ) {}

    private final TutorModel  model ;
    private final ImageStore  store ;
    private final Preferences prefs ;
    private boolean           restoring ;                              // the pictures are being zoomed as they were left
    private final Body        body  = new Body() ;
    private final JLabel      empty = new JLabel( "All are hidden", JLabel.CENTER ) ;
    private List<Row>         rows  = List.of() ;
    private Drop              drop ;                                       // where what is being dragged would go; null for nowhere
    private final Map<String, PaintingView> views = new HashMap<>() ;       // by key, kept so that they don't flash

    public PaintingsPanel( TutorModel model, ImageStore store, Preferences prefs ) {
        super( "Paintings" ) ;
        this.model = model ;
        this.store = store ;
        this.prefs = prefs.node( "paintingViews" ) ;
        setBody( body ) ;
        Pinch.listen( body, this::pinch ) ;
        setMinimumSize( new Dimension( 140, 80 ) ) ;
        model.addListener( e -> {
            if( e instanceof TutorEvent.TutorialOpened ) {
                views.clear() ;
                hovered = null ;
                looks = readLooks() ;
                fill() ;
            }
            else if( e instanceof TutorEvent.PaintingsChanged ) fill() ;
            else if( e instanceof TutorEvent.PictureChanged )   showChosen() ;
        } ) ;
    }

    private void fill() {
        body.removeAll() ;
        views.values().forEach( PaintingView::hideBar ) ;
        hovered = null ;
        List<Row> l = new ArrayList<>() ;
        for( Painting p : model.getPaintings() ) {
            boolean seen = model.isPaintingVisible( p ) ;
            PaintingView v = views.computeIfAbsent( p.key(), k -> {
                PaintingView n = new PaintingView( store, this::saveLooks ) ;
                restoring = true ;
                n.setLookText( looks.getOrDefault( k, "" ) ) ;
                restoring = false ;
                n.addMouseListener( new MouseAdapter() {
                    @Override public void mouseEntered( MouseEvent e ) { hovered = n ;    body.repaint() ; }
                    @Override public void mouseExited( MouseEvent e )  { hovered = null ; body.repaint() ; }
                } ) ;
                letDrag( n, k ) ;
                return n ;
            } ) ;
            v.setOnClick( () -> model.show( p ) ) ;       // again: the stage may have another number now
            v.setComponentPopupMenu( menu( p, v ) ) ;
            JLabel c = new JLabel( p.title() ) ;
            c.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
            JToggleButton b = new JToggleButton( p.kind() == Kind.FINAL ? "Final" : p.title(), seen ) ;
            b.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
            b.putClientProperty( FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_ROUND_RECT ) ;
            b.putClientProperty( FlatClientProperties.STYLE, "selectedBackground: $" + UiKeys.CHOSEN + "; selectedForeground: $" + UiKeys.CHOSEN_TEXT ) ;      // filled like the tags
            b.setFocusable( false ) ;
            b.setToolTipText( ( seen ? "Hide " : "Show " ) + name( p ) + "; drag to another place" ) ;
            b.addActionListener( e -> model.setPaintingVisible( p, b.isSelected() ) ) ;
            b.setComponentPopupMenu( menu( p, v ) ) ;
            letDrag( b, p.key() ) ;
            l.add( new Row( p, v, new Rectangle(), c, b ) ) ;
            body.add( b ) ;
            if( !seen ) continue ;
            v.setFile( model.getOpen().file( p.picture() ) ) ;
            body.add( c ) ;
            body.add( v ) ;
        }
        rows = l ;
        List<String> keys = l.stream().map( r -> r.painting().key() ).toList() ;
        looks.keySet().retainAll( keys ) ;                       // added again, they start whole
        if( views.keySet().retainAll( keys ) ) saveLooks() ;
        if( !l.isEmpty() && seen().isEmpty() ) body.add( empty ) ;
        showChosen() ;
        body.revalidate() ;
        body.repaint() ;
    }

    // ---------------- Zooming ----------------

    private PaintingView hovered ;
    private final Timer  flush = new Timer( 400, e -> Prefs.flush( prefs() ) ) ;       // not for each step of a drag

    private Preferences prefs() {
        return prefs ;
    }

    private Map<String, String> looks = new HashMap<>() ;     // by Painting.key(), as the tutorial was left

    /** Only those zoomed in, by key: "final=2.0,0.5,0.4;frames/01-20.png=…". */
    private void saveLooks() {
        if( restoring || model.getOpen() == null ) return ;
        StringBuilder s = new StringBuilder() ;
        views.forEach( ( k, v ) -> {
            String one = k + "=" + v.lookText() + ";" ;
            if( v.isZoomed() && s.length() + one.length() <= Preferences.MAX_VALUE_LENGTH ) s.append( one ) ;
        } ) ;
        String key = Prefs.key( model.getOpen().folder() ) ;
        if( s.isEmpty() ) prefs.remove( key ) ;
        else              prefs.put( key, s.toString() ) ;
        flush.setRepeats( false ) ;
        flush.restart() ;
    }

    private Map<String, String> readLooks() {
        Map<String, String> m = new HashMap<>() ;
        if( model.getOpen() == null ) return m ;
        for( String s : prefs.get( Prefs.key( model.getOpen().folder() ), "" ).split( ";" ) ) {
            int i = s.lastIndexOf( '=' ) ;
            if( i > 0 ) m.put( s.substring( 0, i ), s.substring( i + 1 ) ) ;
        }
        return m ;
    }

    private void pinch( double factor ) {
        Point at = hovered == null ? null : hovered.getMousePosition() ;
        if( at != null ) hovered.zoomBy( factor, at ) ;
    }

    /** @return true if an area to zoom to was being chosen in one */
    public boolean stopChoosing() {
        boolean was = false ;
        for( PaintingView v : views.values() ) was |= v.stopChoosing() ;
        return was ;
    }

    // ---------------- What can be done with one ----------------

    private static String name( Painting p ) {
        return p.kind() == Kind.ADDED ? "the stage at " + p.title() : "the " + p.title().toLowerCase() ;
    }

    private JPopupMenu menu( Painting p, PaintingView v ) {
        JPopupMenu m = new JPopupMenu() ;
        m.add( "Open in a small window" ).addActionListener( e -> model.pin( p.pin() ) ) ;
        m.add( Finder.LABEL ).addActionListener( e -> model.file( p.pin() ).ifPresent( f -> Finder.show( this, List.of( f ) ) ) ) ;
        boolean seen = model.isPaintingVisible( p ) ;
        m.add( seen ? "Hide" : "Show" ).addActionListener( e -> model.setPaintingVisible( p, !seen ) ) ;
        if( seen ) {
            m.addSeparator() ;
            m.add( "Zoom to an area…" ).addActionListener( e -> v.chooseArea() ) ;
            m.add( "Zoom in" ).addActionListener( e -> v.zoom( 1 ) ) ;
            m.add( "Zoom out" ).addActionListener( e -> v.zoom( -1 ) ) ;
            m.add( "Reset view" ).addActionListener( e -> v.resetView() ) ;
            m.addSeparator() ;
        }
        List<Painting> near = model.getPaintings().stream().filter( x -> !seen || model.isPaintingVisible( x ) ).toList() ;     // a step over a hidden one wouldn't show
        int at = near.indexOf( p ) ;
        if( at > 0 )               m.add( "Move earlier" ).addActionListener( e -> model.movePainting( p, near.get( at - 1 ), false ) ) ;
        if( at < near.size() - 1 ) m.add( "Move later" ).addActionListener( e -> model.movePainting( p, near.get( at + 1 ), true ) ) ;
        if( model.isPaintingsArranged() ) m.add( "All in the usual order" ).addActionListener( e -> model.resetPaintingsOrder() ) ;
        if( p.kind() == Kind.ADDED )  m.add( "Remove from Paintings" ).addActionListener( e -> model.removePainting( p.stage() ) ) ;
        if( p.kind() == Kind.SKETCH ) m.add( "This isn't the sketch" ).addActionListener( e -> model.setSketch( -1 ) ) ;
        return m ;
    }

    /** Lets a picture or button be dragged to another place. */
    private void letDrag( JComponent c, String key ) {
        MouseAdapter m = new MouseAdapter() {
            private Point   from ;
            private boolean dragging ;

            @Override
            public void mousePressed( MouseEvent e ) {
                boolean own = c instanceof PaintingView v && v.isDragOwn( e.getPoint() ) ;       // moves the picture within its frame
                from     = SwingUtilities.isLeftMouseButton( e ) && !e.isPopupTrigger() && !own ? e.getPoint() : null ;
                dragging = false ;
            }

            @Override
            public void mouseDragged( MouseEvent e ) {
                if( from == null || !dragging && from.distance( e.getPoint() ) <= PictureView.DRAG ) return ;
                if( !dragging && c instanceof JToggleButton b ) {        // letting go isn't a click now
                    b.getModel().setArmed( false ) ;
                    b.getModel().setPressed( false ) ;
                }
                dragging = true ;
                body.setCursor( Cursor.getPredefinedCursor( Cursor.MOVE_CURSOR ) ) ;
                drop = dropAt( SwingUtilities.convertPoint( c, e.getPoint(), body ), c instanceof JToggleButton ) ;
                body.repaint() ;
            }

            @Override
            public void mouseReleased( MouseEvent e ) {
                Drop d = drop ;
                drop = null ;
                from = null ;
                body.setCursor( null ) ;
                body.repaint() ;
                if( dragging && d != null ) {
                    rows.stream().map( Row::painting ).filter( p -> p.key().equals( key ) ).findFirst()
                            .ifPresent( p -> model.movePainting( p, d.to(), d.after() ) ) ;
                }
                dragging = false ;
            }
        } ;
        c.addMouseListener( m ) ;
        c.addMouseMotionListener( m ) ;
    }

    /** The place nearest to a point: between buttons for a button, between pictures for a picture. Outside the panel there is none. */
    private Drop dropAt( Point at, boolean chips ) {
        if( !body.contains( at ) ) return null ;
        Row best = null ;
        double least = Double.MAX_VALUE ;
        for( Row r : chips ? rows : seen() ) {
            Rectangle b = chips ? r.chip().getBounds() : r.place() ;
            double dx = Math.max( 0, Math.max( b.x - at.x, at.x - b.x - b.width ) ), dy = Math.max( 0, Math.max( b.y - at.y, at.y - b.y - b.height ) ) ;
            double d = Math.hypot( dx, chips ? dy * 3 : dy ) ;                     // along a row of buttons first
            if( d >= least ) continue ;
            least = d ;
            best  = r ;
        }
        if( best == null ) return null ;
        boolean across = chips || body.columns > 1 ;
        Rectangle b = chips ? best.chip().getBounds() : best.place() ;
        boolean after = across ? at.x > b.getCenterX() : at.y > b.getCenterY() ;
        Rectangle line = across ? new Rectangle( after ? b.x + b.width : b.x - 4, b.y, 4, b.height )
                                : new Rectangle( b.x, after ? b.y + b.height + 2 : best.caption().getY() - 5, b.width, 4 ) ;
        return new Drop( best.painting(), after, line ) ;
    }

    private List<Row> seen() {
        return rows.stream().filter( r -> model.isPaintingVisible( r.painting() ) ).toList() ;
    }

    private void showChosen() {
        body.repaint() ;
    }

    /** Lays the pictures out at one width, centred top to bottom, with the buttons underneath. */
    private final class Body extends JPanel {

        private int columns = 1 ;

        Body() {
            super( null ) ;
        }

        @Override
        protected void paintComponent( Graphics g ) {
            g.setColor( UiKeys.color( UiKeys.EASEL ) ) ;
            g.fillRect( 0, 0, getWidth(), getHeight() ) ;
            empty.setForeground( UiKeys.color( UiKeys.EASEL_TEXT ) ) ;
            for( Row r : rows ) r.caption().setForeground( UiKeys.color( UiKeys.EASEL_TEXT ) ) ;
        }

        @Override
        protected void paintChildren( Graphics g ) {
            super.paintChildren( g ) ;
            for( Row r : seen() ) {
                boolean chosen = model.isOnDisplay( r.painting() ) ;
                if( !chosen && r.view() != hovered ) continue ;
                g.setColor( UiKeys.color( chosen ? UiKeys.CHOSEN : UiKeys.HOVER ) ) ;
                Rectangle o = r.place() ;
                for( int i = 0; i < LINE; i++ ) g.drawRect( o.x + i, o.y + i, o.width - 1 - 2 * i, o.height - 1 - 2 * i ) ;
            }
            if( drop == null ) return ;
            g.setColor( UiKeys.color( UiKeys.REACHED ) ) ;
            g.fillRect( drop.line().x, drop.line().y, drop.line().width, drop.line().height ) ;
        }

        /** Places the buttons in as many rows as they need. @return where they start */
        private int layChips() {
            List<List<JToggleButton>> lines = new ArrayList<>() ;
            int x = getWidth(), high = 0 ;
            for( Row r : rows ) {
                Dimension d = r.chip().getPreferredSize() ;
                high = Math.max( high, d.height ) ;
                if( x + d.width > getWidth() - PAD ) {
                    lines.add( new ArrayList<>() ) ;
                    x = PAD ;
                }
                lines.get( lines.size() - 1 ).add( r.chip() ) ;
                x += d.width + CHIP_GAP ;
            }
            int top = getHeight() - PAD - lines.size() * ( high + CHIP_GAP ) + CHIP_GAP, y = top ;
            for( List<JToggleButton> line : lines ) {
                int all = line.stream().mapToInt( b -> b.getPreferredSize().width + CHIP_GAP ).sum() - CHIP_GAP ;
                x = Math.max( PAD, ( getWidth() - all ) / 2 ) ;
                for( JToggleButton b : line ) {
                    int w = Math.min( b.getPreferredSize().width, getWidth() - 2 * PAD ) ;
                    b.setBounds( x, y, w, high ) ;
                    x += w + CHIP_GAP ;
                }
                y += high + CHIP_GAP ;
            }
            return top ;
        }

        @Override
        public void doLayout() {
            if( rows.isEmpty() ) return ;
            int bottom = layChips() - PAD ;
            List<Row> here = seen() ;
            empty.setBounds( 0, 0, getWidth(), Math.max( 0, bottom ) ) ;
            if( here.isEmpty() ) return ;
            int cap = here.get( 0 ).caption().getPreferredSize().height, w = 0 ;
            columns = 1 ;
            for( int c = 1; c <= ( here.size() < 3 ? 1 : here.size() ); c++ ) {
                int fits = width( here, c, cap, bottom ) ;
                if( fits > w ) {
                    w       = fits ;
                    columns = c ;
                }
            }
            w = Math.max( 20, w ) ;
            int lines = ( here.size() + columns - 1 ) / columns ;
            int total = (int) ( w * tall( here, columns ) ) + around( lines, cap ) ;
            int left = ( getWidth() - columns * ( w + FRAME ) - ( columns - 1 ) * PAD ) / 2, y = Math.max( PAD, ( bottom - total ) / 2 ) ;
            for( int i = 0; i < here.size(); i += columns ) {
                int high = 0 ;
                for( int k = i; k < Math.min( here.size(), i + columns ); k++ ) {
                    Row r = here.get( k ) ;
                    int x = left + ( k - i ) * ( w + FRAME + PAD ), h = (int) Math.round( w / r.view().aspect() ) + FRAME ;
                    r.caption().setBounds( x + FRAME / 2, y, w, cap ) ;
                    r.place().setBounds( x, y + cap + CAPTION_GAP, w + FRAME, h ) ;
                    r.view().setBounds( r.place().x + EDGE, r.place().y + EDGE, w, h - FRAME ) ;
                    high = Math.max( high, h ) ;
                }
                y += cap + CAPTION_GAP + high + GROUP_GAP ;
            }
        }

        /** The widest the pictures can be in this many columns. */
        private int width( List<Row> here, int columns, int cap, int bottom ) {
            int across = ( getWidth() - 2 * PAD - ( columns - 1 ) * PAD ) / columns - FRAME ;
            int room = bottom - PAD - around( ( here.size() + columns - 1 ) / columns, cap ) ;
            return (int) Math.min( across, room / tall( here, columns ) ) ;
        }

        /** What isn't picture, top to bottom. */
        private int around( int lines, int cap ) {
            return lines * ( cap + CAPTION_GAP + FRAME ) + ( lines - 1 ) * GROUP_GAP ;
        }

        /** The height of all rows of pictures for each pixel of a picture's width. */
        private double tall( List<Row> here, int columns ) {
            double t = 0 ;
            for( int i = 0; i < here.size(); i += columns ) {
                t += here.subList( i, Math.min( here.size(), i + columns ) ).stream().mapToDouble( r -> 1 / r.view().aspect() ).max().orElse( 0 ) ;
            }
            return t ;
        }
    }
}
