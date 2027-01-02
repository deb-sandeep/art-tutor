package com.sandy.arttutor.ui.stack;

import com.sandy.arttutor.model.Shown ;
import com.sandy.arttutor.model.TutorModel ;
import com.sandy.arttutor.ui.stack.Deck.Pane ;
import com.sandy.arttutor.ui.stack.PaneStore.Key ;
import com.sandy.arttutor.ui.stack.Renderer.Layer ;
import com.sandy.arttutor.ui.theme.UiKeys ;

import javax.swing.JComponent ;
import javax.swing.Timer ;
import javax.swing.UIManager ;
import java.awt.BasicStroke ;
import java.awt.Color ;
import java.awt.Cursor ;
import java.awt.Dimension ;
import java.awt.FontMetrics ;
import java.awt.Graphics ;
import java.awt.Graphics2D ;
import java.awt.Point ;
import java.awt.RenderingHints ;
import java.awt.event.MouseAdapter ;
import java.awt.event.MouseEvent ;
import java.awt.event.MouseWheelEvent ;
import java.awt.geom.Path2D ;
import java.awt.image.BufferedImage ;
import java.awt.image.DataBufferInt ;
import java.io.File ;
import java.util.ArrayList ;
import java.util.HashSet ;
import java.util.List ;
import java.util.Set ;
import java.util.TreeSet ;
import java.util.stream.Collectors ;

/**
 * The stages' paint as a stack of glass panes, in space. The user stands at
 * the model's stage: the panes up to it are there, and those above it are
 * taken off, so that stepping and playing build the painting up.
 *
 * <p>Seen from the front the panes lie on each other, which gives the
 * painting; they come apart as the stack is turned.
 */
public final class StackView extends JComponent {

    /** What is seen of the panes above the one the user stands at. */
    public enum Above {
        HIDDEN( "Hide" ), OUTLINE( "Outline" ), APART( "Lift apart" ) ;

        private final String title ;

        Above( String title ) {
            this.title = title ;
        }

        @Override
        public String toString() {
            return title ;
        }
    }

    /** How the stages are put on panes. */
    public enum Panes {
        STAGES( "One per stage" ), GROUPS( "One per group" ), OWN( "My own" ) ;

        private final String title ;

        Panes( String title ) {
            this.title = title ;
        }

        @Override
        public String toString() {
            return title ;
        }
    }

    public static final double MAX_ZOOM = 8, MIN_ZOOM = 0.5, MAX_FADE = 3, MIN_SPREAD = 0.3, MAX_SPREAD = 15 ;
    private static final int   AHEAD = 8, FEW = 4 ;
    private static final int    LIGHT = 0xE9E9E9, WHITE = 0xFBFBFB, MARGIN = 26 ;      // the light has to come through the glass in the dark theme too
    private static final double UNFOLD = Math.toRadians( 14 ), MAX_YAW = Math.toRadians( 80 ), MAX_PITCH = Math.toRadians( 65 ) ;
    private static final double SIDE_YAW = Math.toRadians( 42 ), SIDE_PITCH = Math.toRadians( 12 ) ;

    private final TutorModel model ;
    private final Runnable   onChange ;
    private final PaneStore  store = new PaneStore( this::paneReady ) ;

    private Deck         deck  = new Deck( List.of(), i -> null ) ;
    private List<Pane>   panes = List.of() ;
    private List<Integer> used = List.of() ;
    private Panes        kind  = Panes.STAGES ;
    private final Set<Integer> hidden = new TreeSet<>() ;        // the stages that end the panes hidden by the user
    private int          floor = -1 ;                            // the stage that ends the lowest pane there; -1 for all

    private double  yaw = SIDE_YAW, pitch = SIDE_PITCH, sideYaw = SIDE_YAW, sidePitch = SIDE_PITCH ;
    private double  zoom = 1, panX, panY, spread = 1.5 ;
    private Above   above = Above.HIDDEN ;
    private boolean only, ghost = true, sketch = true ;
    private boolean sections ;                               // those the user is past are one pane
    private int     most ;                                   // panes that stay apart; 0 for all

    private double  pos ;                                        // how many panes are there now, on its way to where the user stands
    private double  fade = 0.5 ;                                 // seconds for panes to come or go
    private double  fadeFrom, fadeTo = -1 ;                      // the places the panes go between now; -1 when they don't
    private long    fadeStart ;
    private double  toYaw, toPitch ;
    private boolean turning ;
    private int     hover = -1, chosen = -1, chosenTo = -1 ;                    // places in the deck

    private BufferedImage image ;
    private boolean       dirty = true, moving ;
    private double        cost = 0.7 ;                           // nanoseconds for a dot of a pane, fast
    private Camera        camera ;
    private List<Seen>    seen = List.of() ;
    private final AxisControl axes ;
    private final Timer   settle = new Timer( 140, e -> settled() ), step = new Timer( 16, e -> animate() ) ;
    private long          last ;

    /** A pane, or some that are one, as it is drawn now. @param place the uppermost in the deck; -1 for the paper. @param joined 1 when it lies on the one before */
    private record Seen( int place, int first, double z, double alpha, boolean outline, double joined ) {

        Seen( int place, double z, double alpha, boolean outline ) {
            this( place, place, z, alpha, outline, 0 ) ;
        }

        boolean has( int i ) {
            return i >= 0 && i >= first && i <= place ;
        }
    }

    /** @param onChange called when something about the stack changes, except where the user stands */
    StackView( TutorModel model, Runnable onChange ) {
        this.model    = model ;
        this.onChange = onChange ;
        settle.setRepeats( false ) ;
        setMinimumSize( new Dimension( 100, 80 ) ) ;
        setCursor( Cursor.getPredefinedCursor( Cursor.HAND_CURSOR ) ) ;
        MouseAdapter m = new MouseAdapter() {
            private Point   from ;
            private boolean slides, moved ;
            private double  walked ;

            @Override
            public void mousePressed( MouseEvent e ) {
                if( e.isPopupTrigger() || e.getButton() == MouseEvent.BUTTON3 ) return ;
                from   = e.getPoint() ;
                slides = e.isShiftDown() || e.getButton() == MouseEvent.BUTTON2 ;
                moved  = false ;
            }

            @Override
            public void mouseDragged( MouseEvent e ) {
                if( from == null || !moved && from.distance( e.getPoint() ) < 4 ) return ;
                moved   = true ;
                turning = false ;
                int dx = e.getX() - from.x, dy = e.getY() - from.y ;
                from = e.getPoint() ;
                if( slides ) {
                    panX += dx ;
                    panY += dy ;
                    changed() ;
                }
                else turn( yaw + dx * 0.006, pitch - dy * 0.005 ) ;
            }

            @Override
            public void mouseReleased( MouseEvent e ) {
                if( from == null ) return ;
                from = null ;
                if( moved ) return ;
                int i = at( e.getPoint() ) ;
                if( e.isShiftDown() ) {
                    chooseTo( i ) ;
                    return ;
                }
                choose( i ) ;
                if( e.getClickCount() == 2 && i >= 0 ) standAt( i ) ;
            }

            @Override
            public void mouseMoved( MouseEvent e ) {
                setHover( at( e.getPoint() ) ) ;
            }

            @Override
            public void mouseExited( MouseEvent e ) {
                setHover( -1 ) ;
            }

            @Override
            public void mouseWheelMoved( MouseWheelEvent e ) {
                double by = e.getPreciseWheelRotation() ;
                if( e.isMetaDown() || e.isControlDown() ) {
                    zoomBy( Math.pow( 1.25, -by / 2 ), e.getPoint() ) ;
                    return ;
                }
                if( by * walked < 0 ) walked = 0 ;
                walked += by ;
                double one = by == Math.rint( by ) ? 1 : 2 ;      // a trackpad gives many small turns
                while( Math.abs( walked ) >= one ) {
                    walk( walked > 0 ? 1 : -1 ) ;
                    walked -= Math.signum( walked ) * one ;
                }
            }
        } ;
        addMouseListener( m ) ;
        addMouseMotionListener( m ) ;
        addMouseWheelListener( m ) ;
        axes = new AxisControl( this ) ;
        add( axes ) ;
    }

    // ---------------- The deck ----------------

    /** Puts the open tutorial's stages on panes again. */
    void refill() {
        store.setTutorial( model.getOpen() == null ? null : model.getOpen().folder() ) ;
        List<Integer> ends = deck.getEnds() ;
        used = new ArrayList<>( usedStages() ) ;
        deck = new Deck( used, model::groupOf ) ;
        if( kind == Panes.GROUPS )   deck.byGroup() ;
        else if( kind == Panes.OWN ) deck.setEnds( ends ) ;
        panes = deck.getPanes() ;
        hover = chosen = chosenTo = -1 ;
        pos   = standing() ;
        want() ;
        changed() ;
        onChange.run() ;
    }

    /** The paper, and all stages that aren't kept out by the bookmarks; groups that aren't listed only hide their panes. */
    private List<Integer> usedStages() {
        TreeSet<Integer> l = new TreeSet<>() ;
        if( model.getOpen() == null ) return List.of() ;
        l.add( 0 ) ;
        for( int i = 0; i < model.getStages().size(); i++ ) if( model.isListedByBookmark( i ) ) l.add( i ) ;
        return List.copyOf( l ) ;
    }

    List<Pane> getPanes()       { return panes ; }
    Deck       getDeck()        { return deck ; }
    Panes      getKind()        { return kind ; }
    boolean    isOnly()         { return only ; }
    boolean    isGhost()        { return ghost ; }
    boolean    isSketch()       { return sketch ; }
    Above      getAbove()       { return above ; }
    double     getSpread()      { return spread ; }
    double     getFade()        { return fade ; }
    int        getChosen()      { return chosen ; }
    int        getHover()       { return hover ; }
    boolean    isFront()        { return ( turning ? Math.abs( toYaw ) + Math.abs( toPitch ) : Math.abs( yaw ) + Math.abs( pitch ) ) < 1e-3 ; }

    void setKind( Panes k ) {
        if( k == kind ) return ;
        kind = k ;
        hidden.clear() ;
        floor = -1 ;
        refill() ;
    }

    /** How many panes there are where the user stands. */
    int standing() {
        return deck.at( model.getStage() ) + 1 ;
    }

    /** Where the lowest pane that is there is in the deck. */
    int getFloor() {
        for( int i = 0; i < panes.size(); i++ ) if( panes.get( i ).to() >= floor ) return floor < 0 ? 0 : i ;
        return 0 ;
    }

    /** Takes off the panes below this one. */
    void setFloor( int i ) {
        i = Math.max( 0, Math.min( panes.size() - 1, i ) ) ;
        floor = i <= 0 ? -1 : panes.get( i ).to() ;
        if( panes.size() > 0 && standing() <= i ) standAt( i ) ;
        altered() ;
    }

    boolean isHidden( int i ) {
        return hidden.contains( panes.get( i ).to() ) ;
    }

    void setHidden( int i, boolean b ) {
        if( b ) hidden.add( panes.get( i ).to() ) ;
        else    hidden.remove( panes.get( i ).to() ) ;
        altered() ;
    }

    /** Whether a pane is there, wherever the user stands. */
    boolean isIn( int i ) {
        String g = panes.get( i ).group() ;
        Set<String> shown = model.getShownGroups() ;
        return i >= getFloor() && !isHidden( i ) && ( shown.isEmpty() || shown.contains( g == null ? "" : g ) ) ;
    }

    boolean isWhole() {
        return floor < 0 && hidden.isEmpty() ;
    }

    void showAll() {
        floor = -1 ;
        hidden.clear() ;
        altered() ;
    }

    /** A pane for each of its stages. */
    void open( int i ) {
        rearrange( () -> deck.open( panes.get( i ) ) ) ;
    }

    /** One pane of it and the one below. */
    void join( int i ) {
        rearrange( () -> deck.join( panes.get( i ) ) ) ;
    }

    /** One pane of those chosen. */
    void joinChosen() {
        if( countChosen() > 1 ) join( Math.min( chosen, chosenTo ), Math.max( chosen, chosenTo ) ) ;
    }

    void join( int first, int last ) {
        Pane a = panes.get( first ), b = panes.get( last ) ;
        boolean on = standing() - 1 >= first && standing() - 1 < last ;
        rearrange( () -> deck.join( a, b ) ) ;
        if( on ) standAt( deck.at( b.to() ) ) ;                 // or only a part of it would be there
    }

    /** The first and last pane of the section a pane is in. */
    int[] section( int i ) {
        String g = panes.get( i ).group() ;
        int a = i, b = i ;
        while( g != null && a > 0 && g.equals( panes.get( a - 1 ).group() ) ) a-- ;
        while( g != null && b + 1 < panes.size() && g.equals( panes.get( b + 1 ).group() ) ) b++ ;
        return new int[]{ a, b } ;
    }

    boolean isSections() { return sections ; }
    int     getMost()    { return most ; }

    /** Whether the panes of a section become one when the user is past it. */
    void setSections( boolean b ) {
        sections = b ;
        want() ;
        altered() ;
    }

    /** How many of the latest panes stay apart; all before them are one. 0 for no limit. */
    void setMost( int n ) {
        most = n ;
        want() ;
        altered() ;
    }

    private void rearrange( Runnable r ) {
        r.run() ;
        kind   = Panes.OWN ;
        panes  = deck.getPanes() ;
        Set<Integer> ends = panes.stream().map( Pane::to ).collect( Collectors.toSet() ) ;
        hidden.retainAll( ends ) ;
        hover  = chosen = chosenTo = -1 ;
        pos    = standing() ;
        want() ;
        altered() ;
    }

    /** The user's own arrangement, to be saved: kind, lowest pane, hidden panes and, for an own one, what ends each pane. By the stages' pictures. */
    String toText() {
        return kind.name() + "|" + ( floor < 0 ? "" : name( floor ) ) + "|" + hidden.stream().map( this::name ).collect( Collectors.joining( "," ) ) + "|"
               + ( kind == Panes.OWN ? deck.getEnds().stream().map( this::name ).collect( Collectors.joining( "," ) ) : "" ) ;
    }

    void setText( String s ) {
        String[] p = ( s + "|||" ).split( "\\|", -1 ) ;
        kind = com.sandy.arttutor.ui.common.Prefs.parseEnum( Panes.class, p[0], Panes.STAGES ) ;
        hidden.clear() ;
        floor = stages( p[1] ).stream().findFirst().orElse( -1 ) ;
        if( kind == Panes.OWN ) {
            deck = new Deck( usedStages(), model::groupOf ) ;
            deck.setEnds( stages( p[3] ) ) ;
        }
        hidden.addAll( stages( p[2] ) ) ;
        refill() ;
    }

    private String name( int stage ) {
        return String.valueOf( Math.round( model.getStages().get( stage ).time() * 10 ) ) ;
    }

    private List<Integer> stages( String names ) {
        List<Integer> l = new ArrayList<>() ;
        Set<String> all = new HashSet<>( List.of( names.split( "," ) ) ) ;
        for( int i = 0; i < model.getStages().size(); i++ ) if( all.contains( name( i ) ) ) l.add( i ) ;
        return l ;
    }

    private void altered() {
        if( sections || most > 0 ) want() ;
        changed() ;
        onChange.run() ;
    }

    // ---------------- Standing somewhere ----------------

    /** The model went to another stage. */
    void follow() {
        want() ;
        if( isShowing() ) step() ;
        else pos = standing() ;
        changed() ;
    }

    /** Stands on a pane: it is the uppermost. @param i -1 for the paper */
    void standAt( int i ) {
        if( !used.isEmpty() ) model.showStage( i < 0 ? used.get( 0 ) : panes.get( Math.min( i, panes.size() - 1 ) ).to() ) ;
    }

    /** Puts the next pane on, or takes the uppermost off. Those that aren't there are passed over. */
    void walk( int by ) {
        model.pause() ;
        int i = standing() - 1 ;
        if( by > 0 && i >= 0 && model.getStage() < panes.get( i ).to() ) {       // it isn't all there yet
            standAt( i ) ;
            return ;
        }
        for( i += by; i >= 0 && i < panes.size(); i += by ) {
            if( !isIn( i ) ) continue ;
            standAt( i ) ;
            return ;
        }
        if( i < 0 && !only ) standAt( -1 ) ;
    }

    boolean canWalk( int by ) {
        int i = standing() - 1 ;
        return by > 0 ? i < panes.size() - 1 || i >= 0 && model.getStage() < panes.get( i ).to() : i >= ( only ? 1 : 0 ) ;
    }

    // ---------------- Looking ----------------

    void setAbove( Above a )     { above = a ;  altered() ; }
    void setGhost( boolean b )   { ghost = b ;  want() ; altered() ; }
    void setSketch( boolean b )  { sketch = b ; altered() ; }
    void setSpread( double d )   { spread = Math.max( MIN_SPREAD, Math.min( MAX_SPREAD, d ) ) ; moving() ; altered() ; }

    /** How long panes take to come or go, in seconds; 0 for at once. While playing it is never longer than a picture is shown. */
    void setFade( double seconds ) {
        fade = Math.max( 0, Math.min( MAX_FADE, seconds ) ) ;
        onChange.run() ;
    }

    /** Only the pane the user stands on, or the stack. */
    void setOnly( boolean b ) {
        only = b ;
        if( b && standing() == 0 && !panes.isEmpty() ) standAt( 0 ) ;
        want() ;
        altered() ;
    }

    void turn( double yaw, double pitch ) {
        this.yaw   = Math.max( -MAX_YAW, Math.min( MAX_YAW, yaw ) ) ;
        this.pitch = Math.max( -MAX_PITCH, Math.min( MAX_PITCH, pitch ) ) ;
        if( Math.abs( this.yaw ) + Math.abs( this.pitch ) > UNFOLD / 2 ) {
            sideYaw   = this.yaw ;
            sidePitch = this.pitch ;
        }
        moving() ;
        altered() ;
    }

    double getYaw()   { return yaw ; }
    double getPitch() { return pitch ; }

    /** Turns by this much from where it is. */
    void orbit( double byYaw, double byPitch ) {
        turning = false ;
        turn( yaw + byYaw, pitch + byPitch ) ;
    }

    /** Turns until an axis points to the eye, or nearly: panes seen exactly from the edge would show nothing. */
    void lookFrom( AxisControl.Axis a ) {
        if( a == AxisControl.Axis.FRONT ) {
            setFront( true ) ;
            return ;
        }
        sideYaw   = a == AxisControl.Axis.RIGHT ? -MAX_YAW : a == AxisControl.Axis.LEFT ? MAX_YAW : 0 ;
        sidePitch = a == AxisControl.Axis.TOP ? -MAX_PITCH : a == AxisControl.Axis.BOTTOM ? MAX_PITCH : 0 ;
        setFront( false ) ;
    }

    /** Turns to the front, or back to how it was seen from the side. */
    void setFront( boolean front ) {
        toYaw   = front ? 0 : sideYaw ;
        toPitch = front ? 0 : sidePitch ;
        turning = true ;
        if( !isShowing() ) {
            yaw     = toYaw ;
            pitch   = toPitch ;
            turning = false ;
        }
        step() ;
        altered() ;
    }

    public void zoom( int steps ) {
        zoomBy( Math.pow( 1.25, steps ), new Point( getWidth() / 2, getHeight() / 2 ) ) ;
    }

    /** Zooms, keeping what is at this point where it is. */
    public void zoomBy( double factor, Point at ) {
        double z = Math.max( MIN_ZOOM, Math.min( MAX_ZOOM, zoom * factor ) ), f = z / zoom ;
        if( Math.abs( z - 1 ) < 1e-3 ) z = 1 ;
        double x = at.x - getWidth() / 2.0, y = at.y - getHeight() / 2.0 ;
        panX = x - ( x - panX ) * f ;
        panY = y - ( y - panY ) * f ;
        zoom = z ;
        moving() ;
        altered() ;
    }

    /** All of the stack in the middle, turned as it was at first; or from the front, if that is how it is seen. */
    public void resetView() {
        boolean front = isFront() ;
        zoom = 1 ;
        panX = panY = 0 ;
        sideYaw   = SIDE_YAW ;
        sidePitch = SIDE_PITCH ;
        setFront( front ) ;
    }

    public double getZoomLevel() {
        return zoom ;
    }

    public boolean isMovedAway() {
        return zoom != 1 || panX != 0 || panY != 0 || Math.abs( sideYaw - SIDE_YAW ) + Math.abs( sidePitch - SIDE_PITCH ) > 1e-3
               || !isFront() && !turning && Math.abs( yaw - SIDE_YAW ) + Math.abs( pitch - SIDE_PITCH ) > 1e-3 ;
    }

    String lookText() {
        return String.join( ",", String.valueOf( yaw ), String.valueOf( pitch ), String.valueOf( sideYaw ), String.valueOf( sidePitch ), String.valueOf( spread ),
                            above.name(), String.valueOf( only ), String.valueOf( ghost ), String.valueOf( sketch ), String.valueOf( fade ),
                            String.valueOf( sections ), String.valueOf( most ) ) ;
    }

    void setLookText( String s ) {
        try {
            String[] p = s.split( "," ) ;
            double[] d = new double[5] ;
            for( int i = 0; i < 5; i++ ) {
                d[i] = Double.parseDouble( p[i] ) ;
                if( !Double.isFinite( d[i] ) ) return ;
            }
            yaw       = Math.max( -MAX_YAW, Math.min( MAX_YAW, d[0] ) ) ;
            pitch     = Math.max( -MAX_PITCH, Math.min( MAX_PITCH, d[1] ) ) ;
            sideYaw   = d[2] ;
            sidePitch = d[3] ;
            spread    = Math.max( MIN_SPREAD, Math.min( MAX_SPREAD, d[4] ) ) ;
            above     = Above.valueOf( p[5] ) ;
            only      = Boolean.parseBoolean( p[6] ) ;
            ghost     = Boolean.parseBoolean( p[7] ) ;
            sketch    = Boolean.parseBoolean( p[8] ) ;
            if( p.length > 9 ) fade = Math.max( 0, Math.min( MAX_FADE, Double.parseDouble( p[9] ) ) ) ;
            if( p.length > 11 ) {
                sections = Boolean.parseBoolean( p[10] ) ;
                most     = Math.max( 0, Integer.parseInt( p[11] ) ) ;
            }
        }
        catch( RuntimeException e ) {
            // as they are
        }
    }

    void setHover( int i ) {
        if( i == hover ) return ;
        hover = i ;
        repaint() ;
        onChange.run() ;
    }

    /** Chooses all from the one chosen before, or else the one the user stands on, to this one. */
    void chooseTo( int i ) {
        if( i < 0 ) return ;
        if( chosen < 0 ) chosen = Math.max( 0, standing() - 1 ) ;
        chosenTo = i ;
        repaint() ;
        onChange.run() ;
    }

    boolean isChosen( int i ) {
        return chosen >= 0 && i >= Math.min( chosen, chosenTo ) && i <= Math.max( chosen, chosenTo ) ;
    }

    int countChosen() {
        return chosen < 0 ? 0 : Math.abs( chosen - chosenTo ) + 1 ;
    }

    void choose( int i ) {
        chosen = chosenTo = i ;
        repaint() ;
        onChange.run() ;
    }

    /** The uppermost pane with paint at this point; -1 for none. */
    int at( Point p ) {
        if( camera == null ) return -1 ;
        for( int k = seen.size() - 1; k >= 0; k-- ) {
            Seen s = seen.get( k ) ;
            if( s.place() < 0 || s.outline() || s.alpha() < 0.5 ) continue ;
            double[] d = camera.dotAt( s.z(), p.x, p.y ) ;
            for( int i = s.place(); i >= s.first(); i-- ) {
                Sheet t = sheet( i ) ;
                if( t != null && t.pane.isPainted( (int) Math.floor( d[0] ), (int) Math.floor( d[1] ) ) ) return i ;
            }
        }
        return -1 ;
    }

    // ---------------- Making the panes ----------------

    private File file( int stage ) {
        return model.getOpen().file( model.getStages().get( stage ) ) ;
    }

    private Key key( int i ) {
        Pane p = panes.get( i ) ;
        return new Key( file( p.from() ), file( isGrowing( p ) ? model.getStage() : p.to() ) ) ;       // the one the user stands on grows with each stage
    }

    private boolean isGrowing( Pane p ) {
        int stage = model.getStage() ;
        return stage > p.from() && stage < p.to() && used.contains( stage ) ;
    }

    private Sheet sheet( int i ) {
        Sheet s = store.get( key( i ) ) ;
        return s != null ? s : store.get( new Key( file( panes.get( i ).from() ), file( panes.get( i ).to() ) ) ) ;
    }

    /** The panes that are one when so many are there. */
    private void wantMerged( int standing, boolean growing, List<Key> l ) {
        if( !sections && most == 0 ) return ;
        int[] at = places( standing, most, growing ) ;
        for( int i = 0; i < standing; i++ ) {
            int end = i ;
            while( end + 1 < standing && at[end + 1] >= 0 && at[end + 1] == at[i] ) end++ ;
            if( end > i ) l.add( new Key( file( panes.get( i ).from() ), file( panes.get( end ).to() ) ) ) ;
            i = end ;
        }
    }

    private void want() {
        if( model.getOpen() == null || !isVisible() || used.isEmpty() ) return ;
        List<Key> l = new ArrayList<>() ;
        l.add( new Key( null, file( used.get( 0 ) ) ) ) ;
        int at = standing() - 1 ;
        if( at >= 0 ) {
            l.add( key( at ) ) ;
            if( only && ghost ) l.add( new Key( null, file( panes.get( at ).from() ) ) ) ;
        }
        if( at >= 0 && isGrowing( panes.get( at ) ) ) wantMerged( at + 1, true, l ) ;
        for( int s = standing(); s <= Math.min( panes.size(), standing() + AHEAD ); s++ ) wantMerged( s, false, l ) ;
        for( int s = standing() - 1; s >= Math.max( 0, standing() - 3 ); s-- ) wantMerged( s, false, l ) ;
        for( Pane p : panes ) l.add( new Key( file( p.from() ), file( p.to() ) ) ) ;
        store.want( l.stream().distinct().toList() ) ;
    }

    @Override
    public void setVisible( boolean b ) {
        boolean was = isVisible() ;
        super.setVisible( b ) ;
        if( b && !was ) {
            pos = standing() ;
            want() ;
            changed() ;
        }
        if( !b ) {
            step.stop() ;
            fadeTo = -1 ;
        }
    }

    private void paneReady() {
        changed() ;
        onChange.run() ;
    }

    /** Is it still making panes? */
    boolean isBusy() {
        return store.getMissing() > 0 ;
    }

    // ---------------- Moving ----------------

    private void changed() {
        dirty = true ;
        repaint() ;
    }

    private void moving() {
        moving = true ;
        settle.restart() ;
    }

    private void settled() {
        if( step.isRunning() ) return ;
        moving = false ;
        changed() ;
    }

    private void step() {
        last = System.nanoTime() ;
        if( !step.isRunning() ) step.start() ;
    }

    /** How far a fade is, 0–1: it begins at once and ends gently. */
    static double faded( double seconds, double lasts ) {
        double left = lasts <= 0 ? 0 : Math.max( 0, 1 - seconds / lasts ) ;
        return 1 - left * left ;
    }

    private void animate() {
        long now = System.nanoTime() ;
        double near = 1 - Math.exp( -( now - last ) / 1e9 * 9 ) ;
        last = now ;
        double to = standing() ;
        if( pos != to && fadeTo != to ) {
            fadeFrom  = pos ;
            fadeTo    = to ;
            fadeStart = now ;
        }
        double t = pos == to ? 1 : faded( ( now - fadeStart ) / 1e9, model.isPlaying() ? Math.min( fade, model.getSecondsPerPicture() ) : fade ) ;
        pos = t >= 1 ? to : fadeFrom + ( to - fadeFrom ) * t ;
        if( pos == to ) fadeTo = -1 ;
        if( turning ) {
            yaw   += ( toYaw - yaw ) * near ;
            pitch += ( toPitch - pitch ) * near ;
            if( Math.abs( toYaw - yaw ) + Math.abs( toPitch - pitch ) < 0.002 ) {
                yaw     = toYaw ;
                pitch   = toPitch ;
                turning = false ;
                onChange.run() ;
            }
        }
        moving() ;
        changed() ;
        if( pos == to && !turning ) step.stop() ;
    }

    // ---------------- Drawing ----------------

    /** How far the panes have come apart, 0 from the front. */
    private double unfolded() {
        double t = Math.min( 1, Math.hypot( yaw, pitch ) / UNFOLD ) ;
        return t * t * ( 3 - 2 * t ) ;
    }

    /** The panes' places in the stack when so many are there. */
    int[] places( int standing ) {
        return places( standing, most, standing > 0 && standing == standing() && isGrowing( panes.get( standing - 1 ) ) ) ;
    }

    private int[] places( int standing, int most, boolean growing ) {
        return Merging.places( panes.stream().map( Pane::group ).toList(), this::isIn, standing, sections, most, growing ) ;
    }

    /** How many places there is room for: all of the deck's, or only as many as can be apart. It stays so while the stack closes up at the end. */
    private int room( int[] places, int standing ) {
        boolean few = most > 0 && above == Above.HIDDEN ;
        int all = java.util.Arrays.stream( few ? places( standing, 0, false ) : places ).max().orElse( 0 ) + 1 ;
        return few ? Math.min( all, most + 1 ) : all ;
    }

    /** The paint of some panes on one; null while it isn't made. */
    private Sheet merged( int first, int end ) {
        return store.get( new Key( file( panes.get( first ).from() ), file( panes.get( end ).to() ) ) ) ;
    }

    /** Finds out which panes are seen, where, and from where. */
    private void arrange( Sheet paper ) {
        int w = paper.w[0], h = paper.h[0], n = panes.size(), top = standing() - 1 ;
        double open = unfolded() ;
        double depth = spread * w, gap = depth / 6 * open, reach = gap, z = 0, high = 0, lift = 0.5 * w * open ;
        List<Seen> l = new ArrayList<>() ;
        if( only ) {
            l.add( new Seen( -1, 0, 1, false ) ) ;
            if( top >= 0 ) l.add( new Seen( top, gap * 0.5, Math.max( 0, 1 - Math.abs( pos - top - 1 ) ), false ) ) ;
        }
        else {
            l.add( new Seen( -1, 0, 1, false ) ) ;
            int low = (int) Math.floor( pos ), up = (int) Math.ceil( pos ) ;
            double part = pos - low ;
            int[] a = places( low ), b = low == up ? a : places( up ) ;              // on the way from one arrangement to the next
            int roomA = room( a, low ), roomB = low == up ? roomA : room( b, up ) ;
            double gapA = depth / Math.max( 6, roomA ) * open, gapB = depth / Math.max( 6, roomB ) * open ;
            reach = gapA * roomA * ( 1 - part ) + gapB * roomB * part ;                  // how high it gets with all of its panes
            for( int i = 0, before = -1; i < n; i++ ) {
                if( !isIn( i ) ) continue ;
                z = ( a[i] + 1 ) * gapA * ( 1 - part ) + ( b[i] + 1 ) * gapB * part ;
                double there = Math.max( 0, Math.min( 1, pos - i ) ) ;               // less than 1 as it comes or goes
                double joined = before < 0 ? 0 : ( a[i] == a[before] ? 1 - part : 0 ) + ( b[i] == b[before] ? part : 0 ) ;
                int first = i ;
                if( there == 1 ) {                                                   // those that are one are drawn as one
                    int end = i ;
                    while( end + 1 < n && isIn( end + 1 ) && pos - end - 1 >= 1 && a[end + 1] == a[i] && b[end + 1] == b[i] ) end++ ;
                    if( end > i && merged( i, end ) != null ) i = end ;
                }
                before = i ;
                if( there > 0 )                       high = Math.max( high, z * there ) ;
                if( above == Above.APART ) {
                    l.add( new Seen( i, first, z + lift * ( 1 - there ), there + ( 1 - there ) * open, false, joined ) ) ;
                    if( open > 0 ) high = z + lift * ( 1 - there ) ;
                }
                else if( there > 0 )                  l.add( new Seen( i, first, z + lift * 0.6 * ( 1 - there ), there, false, joined ) ) ;
                else if( above == Above.OUTLINE && open > 0 ) {
                    l.add( new Seen( i, z, 1, true ) ) ;
                    high = z ;
                }
            }
        }
        seen = l ;
        Camera c = new Camera( w, h, yaw, pitch, w * 2.6 + reach * 2, 1, 0, 0, 0 ) ;        // turned around the paper, which stays as it is when panes are added
        double x0 = 1e9, y0 = 1e9, x1 = -1e9, y1 = -1e9 ;
        for( double at : new double[]{ 0, high } ) {
            double[] p = c.corners( at ) ;
            for( int i = 0; i < 8; i += 2 ) {
                x0 = Math.min( x0, p[i] ) ;
                x1 = Math.max( x1, p[i] ) ;
                y0 = Math.min( y0, p[i + 1] ) ;
                y1 = Math.max( y1, p[i + 1] ) ;
            }
        }
        double room = Math.max( 20, getWidth() - 2 * MARGIN ), fit = Math.min( room / ( x1 - x0 ), Math.max( 20, getHeight() - 2 * MARGIN ) / ( y1 - y0 ) ), scale = fit * zoom ;
        double aside = Math.max( -1, Math.min( 1, yaw / UNFOLD ) ) * ( room - ( x1 - x0 ) * fit ) / 2 ;      // the paper at the edge the panes come away from
        camera = c.withScreen( scale, getWidth() / 2.0 + panX - aside * zoom - ( x0 + x1 ) / 2 * scale, getHeight() / 2.0 + panY - ( y0 + y1 ) / 2 * scale ) ;
    }

    private void render( Sheet paper, double device ) {
        double open = unfolded() ;
        int n = Math.max( 1, (int) seen.stream().filter( s -> !s.outline() ).count() ) ;
        double tint = open * Math.min( 0.02, 0.4 / n ) ;
        List<Layer> layers = new ArrayList<>() ;
        for( Seen s : seen ) {
            if( s.place() < 0 ) {
                layers.add( new Layer( base( paper ), s.z(), 1, 0 ) ) ;
                continue ;
            }
            Sheet t = s.outline() ? null : s.first() < s.place() ? merged( s.first(), s.place() ) : sheet( s.place() ) ;
            if( t != null ) layers.add( new Layer( t, s.z(), s.alpha(), tint * ( 1 - s.joined() ), s.joined() ) ) ;
        }
        double area = (double) getWidth() * getHeight() * n, k = moving ? Math.sqrt( 26e6 / ( cost * area ) ) : Math.sqrt( 320e6 / ( 4 * cost * area ) ) ;
        k = Math.max( 0.3, Math.min( moving ? 1 : device, k ) ) ;
        int w = Math.max( 1, (int) Math.round( getWidth() * k ) ), h = Math.max( 1, (int) Math.round( getHeight() * k ) ) ;
        if( image == null || image.getWidth() != w || image.getHeight() != h ) image = new BufferedImage( w, h, BufferedImage.TYPE_INT_RGB ) ;
        long t = System.nanoTime() ;
        Renderer.draw( layers, camera.withScreen( camera.scale() * k, camera.cx() * k, camera.cy() * k ), LIGHT, only ? 0 : 1 - open, !moving,
                       ( (DataBufferInt) image.getRaster().getDataBuffer() ).getData(), w, h ) ;
        if( moving ) cost = Math.max( 0.05, Math.min( 5, cost * 0.7 + 0.3 * ( System.nanoTime() - t ) / ( (double) w * h * n ) ) ) ;
        dirty = false ;
    }

    private Sheet blank, faint ;
    private Sheet faintOf ;

    /** The paper: the sketch, or white; under a single pane, faintly what was there before. */
    private Sheet base( Sheet paper ) {
        if( only && ghost && standing() > 0 ) {
            Sheet before = store.get( new Key( null, file( panes.get( standing() - 1 ).from() ) ) ) ;
            if( before != null ) {
                if( faintOf != before ) {
                    int[] d = before.dots[0], o = new int[d.length] ;
                    for( int i = 0; i < d.length; i++ ) {
                        int grey = ( ( d[i] >> 16 & 255 ) * 3 + ( d[i] >> 8 & 255 ) * 6 + ( d[i] & 255 ) ) / 10 ;
                        int v = 178 + grey * 70 / 255 ;
                        o[i] = v << 16 | v << 8 | v ;
                    }
                    faint   = Sheet.paper( o, before.w[0], before.h[0] ) ;
                    faintOf = before ;
                }
                return faint ;
            }
        }
        if( sketch && !only ) return paper ;
        if( blank == null || blank.w[0] != paper.w[0] || blank.h[0] != paper.h[0] ) {
            int[] d = new int[paper.w[0] * paper.h[0]] ;
            java.util.Arrays.fill( d, WHITE ) ;
            blank = Sheet.paper( d, paper.w[0], paper.h[0] ) ;
        }
        return blank ;
    }

    @Override
    protected void paintComponent( Graphics g0 ) {
        Graphics2D g = (Graphics2D) g0 ;
        g.setColor( new Color( LIGHT ) ) ;
        g.fillRect( 0, 0, getWidth(), getHeight() ) ;
        g.setRenderingHint( RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON ) ;
        g.setRenderingHint( RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON ) ;
        if( model.getOpen() == null || used.isEmpty() ) return ;
        Sheet paper = store.get( new Key( null, file( used.get( 0 ) ) ) ) ;
        if( paper != null ) {
            if( dirty ) {
                arrange( paper ) ;
                render( paper, g.getTransform().getScaleX() ) ;
            }
            g.setRenderingHint( RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR ) ;
            g.drawImage( image, 0, 0, getWidth(), getHeight(), null ) ;
            outline( g ) ;
        }
        say( g ) ;
    }

    private void outline( Graphics2D g ) {
        double open = unfolded() ;
        int line = (int) ( open * Math.max( 28, 110 - seen.size() * 2 ) ) ;
        for( Seen s : seen ) {
            boolean picked = false ;
            for( int i = Math.max( 0, s.first() ); i <= s.place(); i++ ) picked |= isChosen( i ) ;
            boolean marked = picked || s.has( hover ) ;
            if( s.joined() == 1 && !marked ) continue ;
            if( open == 0 && !marked && s.place() >= 0 ) continue ;
            double[] c = camera.corners( s.z() ) ;
            Path2D p = new Path2D.Double() ;
            p.moveTo( c[0], c[1] ) ;
            for( int i = 2; i < 8; i += 2 ) p.lineTo( c[i], c[i + 1] ) ;
            p.closePath() ;
            g.setStroke( new BasicStroke( marked ? 2.5f : 1f ) ) ;
            g.setColor( picked ? UiKeys.color( UiKeys.CHOSEN ) : marked ? UiKeys.color( UiKeys.REACHED )
                        : new Color( 0, 0, 0, Math.max( 0, Math.min( 255, (int) ( line * ( s.outline() ? 1 : s.alpha() ) ) ) ) ) ) ;
            g.draw( p ) ;
        }
        g.setStroke( new BasicStroke( 1f ) ) ;
    }

    /** How far making the panes is, over the stack. */
    private void say( Graphics2D g ) {
        int missing = store.getMissing(), all = store.getWanted(), failed = store.getFailed() ;
        if( missing <= FEW && failed == 0 ) return ;          // a few are there in a moment
        String s = missing > 0 ? "Computing the glass panes… " + ( all - missing ) + " of " + all
                               : failed + ( failed == 1 ? " pane" : " panes" ) + " could not be made: a picture is missing" ;
        g.setFont( UIManager.getFont( "Label.font" ) ) ;
        FontMetrics f = g.getFontMetrics() ;
        int w = Math.max( 260, f.stringWidth( s ) + 32 ), h = missing > 0 ? 46 : 32, x = ( getWidth() - w ) / 2, y = 14 ;
        g.setColor( new Color( 30, 30, 30, 215 ) ) ;
        g.fillRoundRect( x, y, w, h, 12, 12 ) ;
        g.setColor( Color.WHITE ) ;
        g.drawString( s, x + ( w - f.stringWidth( s ) ) / 2, y + 21 ) ;
        if( missing == 0 ) return ;
        g.setColor( new Color( 255, 255, 255, 70 ) ) ;
        g.fillRoundRect( x + 16, y + 31, w - 32, 5, 5, 5 ) ;
        g.setColor( UiKeys.color( UiKeys.CHOSEN ) ) ;
        g.fillRoundRect( x + 16, y + 31, ( w - 32 ) * ( all - missing ) / Math.max( 1, all ), 5, 5, 5 ) ;
    }

    @Override
    public void setBounds( int x, int y, int w, int h ) {
        if( w != getWidth() || h != getHeight() ) dirty = true ;
        super.setBounds( x, y, w, h ) ;
        axes.setLocation( w - AxisControl.SIZE - 10, h - AxisControl.SIZE - 10 ) ;
        axes.setVisible( w > 3 * AxisControl.SIZE && h > 2 * AxisControl.SIZE ) ;       // or it is in the way
    }

    /** What the user stands on, for the panel's title. */
    public String title() {
        if( model.getShown() != Shown.STAGE || model.getOpen() == null ) return "" ;
        int i = standing() - 1 ;
        if( i < 0 ) return panes.size() + " panes · the paper" ;
        return "Pane " + ( i + 1 ) + " of " + panes.size() + " · " + about( i ) ;
    }

    /** A pane's group and the time its paint was added. */
    String about( int i ) {
        Pane p = panes.get( i ) ;
        return ( p.group() == null ? "" : p.group() + " · " ) + "paint added " + time( p.from() ) + " – " + time( p.to() ) ;
    }

    private String time( int stage ) {
        return com.sandy.arttutor.core.TimeCode.label( model.getStages().get( stage ).time() ) ;
    }

    /** The usual colour and the amount of paint on a pane; null while it isn't made. */
    com.sandy.arttutor.image.GlassPane paint( int i ) {
        Sheet s = store.get( new Key( file( panes.get( i ).from() ), file( panes.get( i ).to() ) ) ) ;
        return s == null ? null : s.pane ;
    }
}
