package com.sandy.arttutor.ui.display;

import com.sandy.arttutor.core.TimeCode ;
import com.sandy.arttutor.model.Pin ;
import com.sandy.arttutor.model.Shown ;
import com.sandy.arttutor.model.TutorModel ;
import com.sandy.arttutor.model.event.TutorEvent ;
import com.sandy.arttutor.ui.common.Icons.Glyph ;
import com.sandy.arttutor.ui.common.Finder ;
import com.sandy.arttutor.ui.common.ImageStore ;
import com.sandy.arttutor.ui.common.PictureView.Overlay ;
import com.sandy.arttutor.ui.common.PictureView.Zone ;
import com.sandy.arttutor.ui.common.Prefs ;
import com.sandy.arttutor.ui.display.PictureInPicture.Place ;
import com.sandy.arttutor.ui.display.BarView.Tool ;
import com.sandy.arttutor.ui.stack.AddedPaint ;

import javax.swing.Icon ;
import javax.swing.JCheckBoxMenuItem ;
import javax.swing.JMenu ;
import javax.swing.JMenuItem ;
import javax.swing.JPanel ;
import javax.swing.JPopupMenu ;
import java.awt.Component ;
import java.awt.Graphics ;
import java.awt.Graphics2D ;
import java.awt.GridLayout ;
import java.awt.RenderingHints ;
import java.awt.event.MouseListener ;
import java.awt.image.BufferedImage ;
import java.io.File ;
import java.util.ArrayList ;
import java.util.LinkedHashMap ;
import java.util.List ;
import java.util.Map ;
import java.util.function.BooleanSupplier ;
import java.util.function.Consumer ;
import java.util.function.Supplier ;
import java.util.prefs.Preferences ;

/**
 * The small windows with pictures over the display: one for each of the
 * model's pins, each with its own picture, place and view. Where they are is
 * remembered for each tutorial.
 */
class PipDeck {

    private static final String PREF_WINDOWS = "smallWindows", PREF_LAST = "pictureInPicture", PREF_OVER = "addedOverBefore" ;
    private static final int    THUMB_W = 88, THUMB_H = 52, ROWS = 8 ;

    /** A window as it was left. */
    private record Kept( Place place, ZoomView.Look look ) {}

    private final TutorModel      model ;
    private final ImageStore      store ;
    private final ImageStore      thumbs = new ImageStore( 200, 250 ) ;
    private final Preferences     prefs ;
    private final JPanel          easel ;
    private final Supplier<Zone>  zone ;
    private final Overlay         grid ;
    private final MouseListener   focus ;
    private final Supplier<Place> video ;
    private final BooleanSupplier stacked ;
    private final AddedPaint      added ;
    private final Map<Integer, PictureInPicture> windows = new LinkedHashMap<>() ;
    private List<Kept> kept = List.of() ;         // to give back to the next windows made
    private boolean    busy ;                     // making windows: nothing to save yet

    /**
     * @param easel the panel they float over
     * @param zone  gives the focus zone
     * @param grid  drawn over each picture
     * @param focus put on each window
     * @param video gives the place of the video's small window, to keep clear of; null if it isn't there
     * @param stacked whether the display is in its layer stack mode, where a window that follows the user shows the painting so far, not the paint added
     */
    PipDeck( TutorModel model, ImageStore store, Preferences prefs, JPanel easel, Supplier<Zone> zone, Overlay grid,
             MouseListener focus, Supplier<Place> video, BooleanSupplier stacked ) {
        this.model = model ;
        this.store = store ;
        this.prefs = prefs ;
        this.easel = easel ;
        this.zone  = zone ;
        this.grid  = grid ;
        this.focus = focus ;
        this.video = video ;
        this.stacked = stacked ;
        this.added   = new AddedPaint( model, this::followStage ) ;
        model.addListener( e -> {
            if( e instanceof TutorEvent.TutorialOpened o ) kept = o.entry() == null ? List.of() : parse( prefs.node( PREF_WINDOWS ).get( key(), "" ) ) ;
            else if( e instanceof TutorEvent.PinsChanged p ) follow( p.showing() ) ;
            else if( e instanceof TutorEvent.PictureChanged ) followStage() ;
            else if( e instanceof TutorEvent.BookmarksChanged ) showMarks() ;
        } ) ;
    }

    /** Makes the windows match the model's pins. */
    private void follow( boolean showing ) {
        busy = true ;
        Map<Integer, Pin> pins = model.getPins() ;
        for( Integer id : List.copyOf( windows.keySet() ) ) {
            if( !pins.containsKey( id ) ) easel.remove( windows.remove( id ) ) ;
        }
        int i = 0 ;
        for( Map.Entry<Integer, Pin> p : pins.entrySet() ) {
            PictureInPicture w = windows.get( p.getKey() ) ;
            if( w == null ) {
                w = make( p.getKey(), i < kept.size() ? kept.get( i ) : new Kept( freePlace(), ZoomView.Look.WHOLE ) ) ;
                windows.put( p.getKey(), w ) ;
                easel.add( w, 0 ) ;               // on top
            }
            fill( w, p.getValue() ) ;
            w.setVisible( showing ) ;
            i++ ;
        }
        kept = List.of() ;
        busy = false ;
        showMarks() ;
        easel.revalidate() ;
        easel.repaint() ;
        save() ;
    }

    /** For when the layer stack is turned on or off. */
    void stackChanged() {
        windows.forEach( ( id, w ) -> w.setTools( tools( id, w ) ) ) ;
        followStage() ;
    }

    /** Brings the windows that follow the user up to date. */
    private void followStage() {
        if( model.getOpen() == null ) return ;
        model.getPins().forEach( ( id, p ) -> {
            if( p.equals( Pin.FOLLOWING ) && windows.containsKey( id ) ) fill( windows.get( id ), p ) ;
        } ) ;
        showMarks() ;
    }

    private boolean isAdded( Pin p ) {
        return p.equals( Pin.FOLLOWING ) && !stacked.getAsBoolean() ;
    }

    /** Puts a pin's picture in its window. */
    private void fill( PictureInPicture w, Pin p ) {
        w.setLabel( title( p ) ) ;
        if( !isAdded( p ) ) {
            w.setFile( model.file( p ).orElse( null ) ) ;
            return ;
        }
        if( !model.isPinShowing() ) return ;
        BufferedImage i = added.get( prefs.getBoolean( PREF_OVER, true ) ) ;
        if( i != null ) w.setImage( i ) ;
        else if( added.isFailed() ) w.setMessage( "The paint added here can't be worked out" ) ;
        else if( w.getImage() == null ) w.setMessage( "Working out the paint added…" ) ;
        easel.revalidate() ;                      // it may have another shape
    }

    private void setOver( boolean b ) {
        prefs.putBoolean( PREF_OVER, b ) ;
        Prefs.flush( prefs ) ;
        followStage() ;
    }

    private void showMarks() {
        Map<Integer, Pin> pins = model.getPins() ;
        windows.forEach( ( id, w ) -> {
            Pin p = pins.get( id ) ;
            w.setMarked( p != null && p.what() == Shown.STAGE && model.isBookmarked( p.equals( Pin.FOLLOWING ) ? model.getStage() : p.stage() ) ) ;
        } ) ;
    }

    private PictureInPicture make( int id, Kept k ) {
        PictureInPicture[] w = { null } ;
        w[0] = new PictureInPicture( store, k.place(), () -> moved( w[0] ), this::save, () -> model.unpin( id ), List.of() ) ;
        w[0].setTools( tools( id, w[0] ) ) ;
        w[0].setName( "picture" ) ;
        w[0].setLook( k.look() ) ;
        w[0].setZone( zone.get() ) ;
        w[0].setOverlay( grid ) ;
        w[0].addMouseListener( focus ) ;
        w[0].setComponentPopupMenu( menu( id, w[0] ) ) ;
        return w[0] ;
    }

    private List<Tool> tools( int id, PictureInPicture w ) {
        List<Tool> l = new ArrayList<>( List.of(
                new Tool( Glyph.REFERENCE, "Show the original",       () -> model.picture( Shown.REFERENCE ).isPresent(), () -> model.setPin( id, new Pin( Shown.REFERENCE, 0 ) ) ),
                new Tool( Glyph.FINAL,     "Show the final painting", () -> model.picture( Shown.FINAL ).isPresent(),     () -> model.setPin( id, Pin.FINAL ) ) ) ) ;
        l.add(  new Tool( Glyph.LAYERS,    stacked.getAsBoolean() ? "Show the painting so far, from the front" : "Show the paint added at each stage", () -> true, () -> model.setPin( id, Pin.FOLLOWING ) ) ) ;
        l.add(  new Tool( Glyph.BOOKMARK,  "Show a bookmarked stage", () -> !model.getBookmarks().isEmpty(),              () -> showBookmarks( id, w ) ) ) ;
        return l ;
    }

    // ---------------- All of them ----------------

    void layOut( int width, int height ) {
        for( PictureInPicture w : windows.values() ) w.setBounds( w.getPlace().in( width, height, w.aspect() ) ) ;
    }

    /** Shows this part of each picture, and all of it. */
    void setZone( Zone z ) {
        for( PictureInPicture w : windows.values() ) w.setZone( z ) ;
    }

    void resetViews() {
        for( PictureInPicture w : windows.values() ) w.setLook( ZoomView.Look.WHOLE ) ;
    }

    /** @return true if an area was being chosen in one */
    boolean stopChoosing() {
        boolean was = false ;
        for( PictureInPicture w : windows.values() ) {
            if( !w.isSelecting() ) continue ;
            w.setSelecting( false ) ;
            was = true ;
        }
        return was ;
    }

    // ---------------- Choosing the picture ----------------

    private String title( Pin p ) {
        if( p.equals( Pin.FOLLOWING ) ) return ( isAdded( p ) ? "Added · " : "So far · " ) + TimeCode.label( model.getStages().get( model.getStage() ).time() ) ;
        return p.what() == Shown.STAGE ? TimeCode.label( model.getStages().get( p.stage() ).time() ) : p.what().title() ;
    }

    /** What to show in one window, and how, from the window itself. */
    private JPopupMenu menu( int id, PictureInPicture w ) {
        return new JPopupMenu() {
            @Override
            public void show( Component c, int x, int y ) {
                removeAll() ;
                JMenuItem original = item( "Original", () -> model.setPin( id, new Pin( Shown.REFERENCE, 0 ) ) ) ;
                original.setEnabled( model.picture( Shown.REFERENCE ).isPresent() ) ;
                add( original ) ;
                JMenuItem fin = item( "Final painting", () -> model.setPin( id, Pin.FINAL ) ) ;
                fin.setEnabled( model.picture( Shown.FINAL ).isPresent() ) ;
                add( fin ) ;
                add( item( stacked.getAsBoolean() ? "Painting so far, from the front" : "Paint added at each stage", () -> model.setPin( id, Pin.FOLLOWING ) ) ) ;
                add( item( "Current stage", () -> model.setPin( id, new Pin( Shown.STAGE, model.getStage() ) ) ) ) ;
                JMenu marked = new JMenu( "Bookmark" ) ;
                marked.setEnabled( !model.getBookmarks().isEmpty() ) ;
                addBookmarks( marked.getPopupMenu(), s -> model.setPin( id, new Pin( Shown.STAGE, s ) ) ) ;
                add( marked ) ;
                addSeparator() ;
                if( isAdded( model.getPins().get( id ) ) ) {
                    JCheckBoxMenuItem over = new JCheckBoxMenuItem( "Over what was there, in grey", prefs.getBoolean( PREF_OVER, true ) ) ;
                    over.addActionListener( e -> setOver( over.isSelected() ) ) ;
                    add( over ) ;
                    addSeparator() ;
                }
                add( item( "Zoom to an area…", () -> w.setSelecting( true ) ) ) ;
                add( item( "Zoom in",          () -> w.zoom( 1 ) ) ) ;
                add( item( "Zoom out",         () -> w.zoom( -1 ) ) ) ;
                add( item( "Reset view",       () -> w.setLook( ZoomView.Look.WHOLE ) ) ) ;
                addSeparator() ;
                add( item( Finder.LABEL,       () -> model.file( model.getPins().get( id ) ).ifPresent( f -> Finder.show( easel, List.of( f ) ) ) ) ) ;
                add( item( "Another window",   () -> model.pin( model.getPins().get( id ) ) ) ) ;
                add( item( "Close",            () -> model.unpin( id ) ) ) ;
                super.show( c, x, y ) ;
            }
        } ;
    }

    private void showBookmarks( int id, PictureInPicture w ) {
        JPopupMenu m = new JPopupMenu() ;
        addBookmarks( m, s -> model.setPin( id, new Pin( Shown.STAGE, s ) ) ) ;
        m.show( w, 4, PictureInPicture.BAR ) ;
    }

    /** The bookmarked stages with their pictures, in as many columns as it takes. */
    private void addBookmarks( JPopupMenu m, Consumer<Integer> onChosen ) {
        List<Integer> marked = model.getBookmarks() ;
        m.setLayout( new GridLayout( 0, Math.max( 1, ( marked.size() + ROWS - 1 ) / ROWS ) ) ) ;
        for( int s : marked ) {
            JMenuItem i = item( TimeCode.label( model.getStages().get( s ).time() ), () -> onChosen.accept( s ) ) ;
            i.setIcon( new Thumb( model.getOpen().file( model.getStages().get( s ) ), m ) ) ;
            m.add( i ) ;
        }
    }

    private static JMenuItem item( String text, Runnable r ) {
        JMenuItem i = new JMenuItem( text ) ;
        i.addActionListener( e -> r.run() ) ;
        return i ;
    }

    private final class Thumb implements Icon {
        private final File      file ;
        private final Component in ;

        Thumb( File file, Component in ) {
            this.file = file ;
            this.in   = in ;
        }

        @Override public int getIconWidth()  { return THUMB_W ; }
        @Override public int getIconHeight() { return THUMB_H ; }

        @Override
        public void paintIcon( Component c, Graphics g0, int x, int y ) {
            ImageStore.Loaded l = thumbs.get( file, in::repaint ) ;
            if( l == null || l.image() == null ) return ;
            BufferedImage i = l.image() ;
            double s = Math.min( THUMB_W / (double) i.getWidth(), ( THUMB_H - 4 ) / (double) i.getHeight() ) ;
            int w = (int) Math.round( i.getWidth() * s ), h = (int) Math.round( i.getHeight() * s ) ;
            Graphics2D g = (Graphics2D) g0.create() ;
            g.setRenderingHint( RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR ) ;
            g.drawImage( i, x + ( THUMB_W - w ) / 2, y + ( THUMB_H - h ) / 2, w, h, null ) ;
            g.dispose() ;
        }
    }

    // ---------------- Where they are ----------------

    /** Where the last window was put, or the first corner that isn't taken. */
    private Place freePlace() {
        Place last = Place.parse( prefs.get( PREF_LAST, "" ), Place.DEFAULT ) ;
        List<Place> taken = new ArrayList<>() ;
        windows.values().forEach( w -> taken.add( w.getPlace() ) ) ;
        if( video.get() != null ) taken.add( video.get() ) ;
        double[][] spots = { { last.x(), last.y() }, { 1, 1 }, { 1, 0 }, { 0, 0 }, { 0, 1 }, { 0.5, 0 }, { 0.5, 1 }, { 0.5, 0.5 } } ;
        for( double[] s : spots ) {
            if( taken.stream().noneMatch( t -> Math.abs( t.x() - s[0] ) + Math.abs( t.y() - s[1] ) < 0.3 ) ) return new Place( s[0], s[1], last.width() ) ;
        }
        double d = windows.size() % 9 / 10.0 ;
        return new Place( d, d, last.width() ) ;
    }

    private void moved( PictureInPicture w ) {
        prefs.put( PREF_LAST, w.getPlace().toText() ) ;
        save() ;
        Prefs.flush( prefs ) ;
    }

    private String key() {
        return Prefs.key( model.getOpen().folder() ) ;
    }

    private void save() {
        if( busy || model.getOpen() == null ) return ;
        StringBuilder s = new StringBuilder() ;
        for( PictureInPicture w : windows.values() ) s.append( w.getPlace().toText() ).append( ' ' ).append( w.getLook().toText() ).append( ';' ) ;
        if( s.length() < Preferences.MAX_VALUE_LENGTH ) prefs.node( PREF_WINDOWS ).put( key(), s.toString() ) ;
    }

    private static List<Kept> parse( String text ) {
        List<Kept> l = new ArrayList<>() ;
        for( String s : text.split( ";" ) ) {
            String[] p = s.split( " " ) ;
            if( p.length == 2 ) l.add( new Kept( Place.parse( p[0], Place.DEFAULT ), ZoomView.Look.parse( p[1] ) ) ) ;
        }
        return l ;
    }
}
