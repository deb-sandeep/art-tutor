package com.sandy.arttutor.ui.display;

import com.sandy.arttutor.core.TimeCode ;
import com.sandy.arttutor.model.Pin ;
import com.sandy.arttutor.model.Shown ;
import com.sandy.arttutor.model.TutorModel ;
import com.sandy.arttutor.model.event.TutorEvent ;
import com.sandy.arttutor.ui.TutorActions ;
import com.sandy.arttutor.ui.TutorActions.Id ;
import com.sandy.arttutor.ui.common.Icons ;
import com.sandy.arttutor.ui.common.Icons.Glyph ;
import com.sandy.arttutor.ui.common.ImageStore ;
import com.sandy.arttutor.ui.common.PictureView.Zone ;
import com.sandy.arttutor.ui.common.Pinch ;
import com.sandy.arttutor.ui.common.Prefs ;
import com.sandy.arttutor.ui.common.SectionPanel ;
import com.sandy.arttutor.ui.common.UserSplit ;
import com.sandy.arttutor.ui.theme.UiKeys ;

import javax.swing.AbstractAction ;
import javax.swing.BorderFactory ;
import javax.swing.Box ;
import javax.swing.BoxLayout ;
import javax.swing.JButton ;
import javax.swing.JLabel ;
import javax.swing.JPanel ;
import javax.swing.JPopupMenu ;
import javax.swing.JRadioButtonMenuItem ;
import javax.swing.JToggleButton ;
import javax.swing.KeyStroke ;
import javax.swing.SwingUtilities ;
import java.awt.BorderLayout ;
import java.awt.Dimension ;
import java.awt.FlowLayout ;
import java.awt.Graphics ;
import java.awt.Point ;
import java.util.prefs.Preferences ;

/** The picture on display, large, with its grid; the player's controls and the film strip under it. */
public class DisplayPanel extends SectionPanel {

    private static final int AHEAD = 3 ;   // pictures read in advance, so that fast play keeps up

    private final Preferences prefs = Preferences.userNodeForPackage( DisplayPanel.class ) ;
    private static final String PREF_PIP = "pictureInPicture", PREF_STRIP = "filmStripHeight",
            PREF_LOOK = "look", PREF_PIP_LOOK = "pictureInPictureLook", PREF_PAN = "pan", PREF_ZONES = "zones" ;
    private static final int    MARGIN = 12 ;

    private final PictureInPicture pip ;
    private final FilmStrip    strip ;
    private final UserSplit    split ;
    private int                stripHeight ;
    private final String       saved = prefs.get( PREF_LOOK, "" ) ;   // read before the view reports its first look
    private boolean            opened ;
    private final TutorModel   model ;
    private final ImageStore   store ;
    private final ZoomView     view ;
    private final JLabel       zoom = new JLabel() ;
    private final TutorActions actions ;
    private final GridControls gridControls ;
    private final JLabel       speed = new JLabel() ;
    private GridOptions        grid ;

    private final VideoDeck    video ;
    private final JPanel       easel, stageBar, bars = new JPanel( new BorderLayout() ) ;

    public DisplayPanel( TutorModel model, TutorActions actions, ImageStore store ) {
        super( "Display" ) ;
        this.model = model ;
        this.store = store ;
        this.actions = actions ;
        grid  = GridOptions.load( prefs ) ;
        strip = new FilmStrip( model, () -> video().play() ) ;

        view = new ZoomView( store, this::lookChanged, this::setZone ) ;
        view.setOverlay( ( g, w, h ) -> grid.paint( g, w, h ) ) ;
        view.setMessage( "Choose a tutorial on the left, or make a new one" ) ;

        gridControls = new GridControls( grid, this::setGrid ) ;
        String[] place = prefs.get( PREF_PIP, "" ).split( "," ) ;
        PictureInPicture.Place p = PictureInPicture.Place.DEFAULT ;
        try {
            p = new PictureInPicture.Place( Double.parseDouble( place[0] ), Double.parseDouble( place[1] ), Double.parseDouble( place[2] ) ) ;
        }
        catch( RuntimeException ignored ) {
            // never moved yet
        }
        pip = new PictureInPicture( store, p, this::savePlace, this::pipLookChanged, () -> model.setPinShowing( false ) ) ;
        pip.setName( "picture" ) ;
        pip.setVisible( false ) ;
        pip.setComponentPopupMenu( pipMenu( model ) ) ;
        JPopupMenu keep = new JPopupMenu() ;
        keep.add( actions.get( Id.PIN_DISPLAYED ) ) ;
        keep.add( actions.get( Id.PLAY_VIDEO ) ) ;
        view.setComponentPopupMenu( keep ) ;

        video = new VideoDeck( model, store, prefs, view::getZone, this::lookChanged, this::arrangeVideo ) ;

        easel = new JPanel( null ) {
            @Override
            public boolean isOptimizedDrawingEnabled() {
                return false ;                    // the small window overlaps the picture
            }

            @Override
            public void doLayout() {
                view.setBounds( MARGIN, MARGIN, Math.max( 0, getWidth() - 2 * MARGIN ), Math.max( 0, getHeight() - 2 * MARGIN ) ) ;
                if( video.screen().getParent() == this ) video.screen().setBounds( view.getBounds() ) ;
                PictureInPicture small = video.small() ;
                small.setBounds( small.getPlace().in( getWidth(), getHeight(), small.aspect() ) ) ;
                pip.setBounds( pip.getPlace().in( getWidth(), getHeight(), pip.aspect() ) ) ;
            }


            @Override
            protected void paintComponent( Graphics g ) {
                g.setColor( UiKeys.color( UiKeys.EASEL ) ) ;
                g.fillRect( 0, 0, getWidth(), getHeight() ) ;
            }
        } ;
        easel.setMinimumSize( new Dimension( 200, 120 ) ) ;
        easel.add( video.small() ) ;              // first, so on top
        easel.add( pip ) ;
        easel.add( view ) ;
        easel.add( video.screen() ) ;             // only one of the two is visible
        java.awt.event.MouseAdapter focus = new java.awt.event.MouseAdapter() {
            @Override
            public void mousePressed( java.awt.event.MouseEvent e ) {
                requestFocusInWindow() ;          // the player's keys work again after typing in the grid settings
            }
        } ;
        easel.addMouseListener( focus ) ;
        view.addMouseListener( focus ) ;
        video.screen().addMouseListener( focus ) ;
        video.small().addMouseListener( focus ) ;
        video.screen().setComponentPopupMenu( videoMenu() ) ;
        video.small().setComponentPopupMenu( videoMenu() ) ;

        JPanel south = new JPanel( new BorderLayout() ) ;
        stageBar = transport( actions ) ;
        bars.add( stageBar ) ;
        south.add( bars, BorderLayout.NORTH ) ;
        south.add( strip, BorderLayout.CENTER ) ;

        stripHeight = Math.max( FilmStrip.MIN_HEIGHT, prefs.getInt( PREF_STRIP, FilmStrip.DEFAULT_HEIGHT ) ) ;
        split = new UserSplit( UserSplit.VERTICAL_SPLIT, easel, south, this::saveStripHeight ) ;
        split.addComponentListener( new java.awt.event.ComponentAdapter() {
            @Override
            public void componentResized( java.awt.event.ComponentEvent e ) {
                applyStripHeight() ;
            }
        } ) ;
        JPanel body = new JPanel( new BorderLayout() ) ;
        body.add( toolbar(), BorderLayout.NORTH ) ;
        body.add( split, BorderLayout.CENTER ) ;
        setBody( body ) ;
        setMinimumSize( new Dimension( 420, 300 ) ) ;

        model.addListener( e -> {
            if( e instanceof TutorEvent.TutorialOpened o && o.entry() != null ) {
                view.setSelecting( false ) ;
                showZone( Zone.parse( prefs.node( PREF_ZONES ).get( zoneKey(), "" ) ) ) ;
                view.setLook( opened ? ZoomView.Look.WHOLE : ZoomView.Look.parse( saved ) ) ;       // the first one opens as it was left
                pip.setLook( opened ? ZoomView.Look.WHOLE : ZoomView.Look.parse( prefs.get( PREF_PIP_LOOK, "" ) ) ) ;
                opened = true ;
            }
            else if( e instanceof TutorEvent.PictureChanged ) showPicture() ;
            else if( e instanceof TutorEvent.PlaybackChanged ) showSpeed() ;
            else if( e instanceof TutorEvent.PinChanged c ) {
                if( c.showing() ) pip.setFile( model.pinnedFile().orElse( null ) ) ;
                pip.setVisible( c.showing() && model.pinnedFile().isPresent() ) ;
            }
        } ) ;
        showSpeed() ;
        view.setPanning( prefs.getBoolean( PREF_PAN, true ) ) ;
        // For the whole panel: the pointer says which picture is meant, the pinch itself doesn't reliably
        Pinch.listen( this, factor -> pinch( factor, getMousePosition( true ) ) ) ;
        getInputMap( WHEN_IN_FOCUSED_WINDOW ).put( KeyStroke.getKeyStroke( "ESCAPE" ), "stopSelecting" ) ;
        getActionMap().put( "stopSelecting", new AbstractAction() {
            @Override
            public void actionPerformed( java.awt.event.ActionEvent e ) {
                if( pip.isSelecting() )                      pip.setSelecting( false ) ;
                else if( video.stopChoosing() )              return ;
                else if( view.isSelecting() )                view.setSelecting( false ) ;
                else if( !video.isIn( VideoPlace.WINDOW ) ) video.close() ;
                showTitle() ;
            }
        } ) ;
        actions.get( Id.GRID ).putValue( javax.swing.Action.SELECTED_KEY, grid.showing() ) ;
        arrangeVideo() ;
    }

    private VideoDeck video() {               // the film strip is made before it
        return video ;
    }

    /** Above the picture: how it is looked at. */
    private JPanel toolbar() {
        JPanel t = new JPanel() ;
        t.setLayout( new BoxLayout( t, BoxLayout.X_AXIS ) ) ;
        t.setBorder( BorderFactory.createEmptyBorder( 3, 8, 3, 8 ) ) ;
        zoom.setHorizontalAlignment( JLabel.CENTER ) ;
        Dimension d = new Dimension( zoom.getFontMetrics( zoom.getFont() ).stringWidth( "0000%" ), 20 ) ;
        zoom.setPreferredSize( d ) ;
        zoom.setMinimumSize( d ) ;
        zoom.setMaximumSize( d ) ;
        zoom.setToolTipText( "100% shows the whole picture" ) ;
        t.add( button( actions, Id.ZOOM_OUT, Glyph.ZOOM_OUT ) ) ;
        t.add( zoom ) ;
        t.add( button( actions, Id.ZOOM_IN, Glyph.ZOOM_IN ) ) ;
        t.add( button( actions, Id.RESET_VIEW, Glyph.RESET ) ) ;
        t.add( Icons.iconOnly( new JToggleButton( actions.get( Id.PAN ) ), Glyph.PAN ) ) ;
        t.add( Icons.iconOnly( new JToggleButton( actions.get( Id.FOCUS_ZONE ) ), Glyph.CROP ) ) ;
        t.add( Box.createHorizontalStrut( 14 ) ) ;
        t.add( Icons.iconOnly( new JToggleButton( actions.get( Id.PIP ) ), Glyph.PICTURE_IN_PICTURE ) ) ;
        t.add( Icons.iconOnly( new JToggleButton( actions.get( Id.GRID ) ), Glyph.GRID ) ) ;
        t.add( Box.createHorizontalStrut( 6 ) ) ;
        t.add( gridControls ) ;
        t.add( Box.createHorizontalGlue() ) ;
        JButton v = new JButton( actions.get( Id.PLAY_VIDEO ) ) ;
        v.setFocusable( false ) ;
        t.add( v ) ;
        JPopupMenu where = new JPopupMenu() ;
        for( Id id : new Id[]{ Id.VIDEO_DISPLAY, Id.VIDEO_SMALL, Id.VIDEO_WINDOW } ) where.add( new JRadioButtonMenuItem( actions.get( id ) ) ) ;
        JButton more = Icons.iconOnly( new JButton(), Glyph.WINDOWS ) ;
        more.setToolTipText( "Where the video plays: here, in a small window, or in a window for another screen" ) ;
        more.addActionListener( e -> where.show( more, more.getWidth() - where.getPreferredSize().width, more.getHeight() ) ) ;
        t.add( Box.createHorizontalStrut( 4 ) ) ;
        t.add( more ) ;
        return t ;
    }

    /** Zooms the picture at this point of the panel, the small window's or the large one. */
    void pinch( double factor, Point at ) {
        if( at != null && SwingUtilities.getDeepestComponentAt( this, at.x, at.y ) instanceof ZoomView v ) {
            v.zoomBy( factor, SwingUtilities.convertPoint( this, at, v ) ) ;
        }
    }

    public void zoom( int steps )  { onShow().zoom( steps ) ; }
    public void resetView()        { onShow().setLook( ZoomView.Look.WHOLE ) ; }

    public void togglePan() {
        boolean on = !view.isPanning() ;
        view.setPanning( on ) ;
        video.setPanning( on ) ;
    }

    // ---------------- The video ----------------

    private ZoomView onShow() {
        return video.isIn( VideoPlace.DISPLAY ) ? video.screen() : view ;
    }

    public void toggleVideo()                { video.toggle() ; }
    public void closeVideo()                 { video.close() ; }
    public void placeVideo( VideoPlace p )   { video.moveTo( p ) ; }

    /** A plain key pressed in the main window. @return true if it was for the video, which has them while it is in the display */
    public boolean videoKey( int code ) {
        return video.isIn( VideoPlace.DISPLAY ) && video.key( code ) ;
    }

    /** For a right-click on the video, wherever it is. */
    private JPopupMenu videoMenu() {
        JPopupMenu m = new JPopupMenu() ;
        m.add( "Zoom to an area…" ).addActionListener( e -> video.chooseArea() ) ;
        m.add( "Zoom in" )   .addActionListener( e -> video.zoom( 1 ) ) ;
        m.add( "Zoom out" )  .addActionListener( e -> video.zoom( -1 ) ) ;
        m.add( "Reset view" ).addActionListener( e -> video.resetView() ) ;
        m.addSeparator() ;
        for( Id id : new Id[]{ Id.VIDEO_DISPLAY, Id.VIDEO_SMALL, Id.VIDEO_WINDOW } ) m.add( new JRadioButtonMenuItem( actions.get( id ) ) ) ;
        m.addSeparator() ;
        m.add( "Close video" ).addActionListener( e -> video.close() ) ;
        return m ;
    }

    /** The video came, went or moved: makes room for it. */
    private void arrangeVideo() {
        boolean here = video.isIn( VideoPlace.DISPLAY ) ;
        if( here ) view.setSelecting( false ) ;
        if( !video.isIn( VideoPlace.WINDOW ) && video.screen().getParent() != easel ) easel.add( video.screen() ) ;
        view.setVisible( !here ) ;
        bars.removeAll() ;
        if( !here ) bars.add( stageBar, BorderLayout.NORTH ) ;
        if( here || video.isIn( VideoPlace.SMALL ) ) bars.add( video.bar(), BorderLayout.SOUTH ) ;
        bars.revalidate() ;
        bars.repaint() ;
        easel.revalidate() ;
        easel.repaint() ;
        applyStripHeight() ;                      // the thumbnails keep their size
        actions.get( Id.PLAY_VIDEO ).putValue( javax.swing.Action.NAME, here ? "Back to stages" : video.isOn() ? "Close video" : "Play video from here" ) ;
        actions.get( Id.FOCUS_ZONE ).setEnabled( !here && model.getOpen() != null ) ;
        actions.get( Id.VIDEO_DISPLAY ).putValue( javax.swing.Action.SELECTED_KEY, video.place() == VideoPlace.DISPLAY ) ;
        actions.get( Id.VIDEO_SMALL )  .putValue( javax.swing.Action.SELECTED_KEY, video.place() == VideoPlace.SMALL ) ;
        actions.get( Id.VIDEO_WINDOW ) .putValue( javax.swing.Action.SELECTED_KEY, video.place() == VideoPlace.WINDOW ) ;
        if( here ) setSubtitle( "Video" ) ;
        else       showTitle() ;
        lookChanged() ;
    }

    /** Starts drawing a focus zone; or, if there is one or it is being drawn, goes back to the whole picture. */
    public void toggleZone() {
        if( video.isIn( VideoPlace.DISPLAY ) ) return ;
        if( view.isSelecting() )                     view.setSelecting( false ) ;
        else if( !view.getZone().equals( Zone.ALL ) ) setZone( Zone.ALL ) ;
        else                                          view.setSelecting( model.getOpen() != null ) ;
        showTitle() ;
    }

    /** Makes this part of every picture fill the display, for this tutorial from now on. */
    private void setZone( Zone z ) {
        prefs.node( PREF_ZONES ).put( zoneKey(), z.toText() ) ;
        Prefs.flush( prefs ) ;
        showZone( z ) ;
        view.setLook( ZoomView.Look.WHOLE ) ;
        pip.setLook( ZoomView.Look.WHOLE ) ;
        showTitle() ;
    }

    private void showZone( Zone z ) {
        view.setZone( z ) ;
        pip.setZone( z ) ;
        video.followZone() ;                    // the same part, to compare like with like
    }

    private String zoneKey() {
        return Prefs.key( model.getOpen().folder() ) ;
    }

    private void lookChanged() {
        ZoomView.Look l = onShow().getLook() ;
        zoom.setText( Math.round( l.zoom() * 100 ) + "%" ) ;
        actions.get( Id.ZOOM_IN )   .setEnabled( l.zoom() < ZoomView.MAX ) ;
        actions.get( Id.ZOOM_OUT )  .setEnabled( l.zoom() > 1 ) ;
        actions.get( Id.RESET_VIEW ).setEnabled( l.zoom() > 1 ) ;
        actions.get( Id.FOCUS_ZONE ).putValue( javax.swing.Action.SELECTED_KEY, view.isSelecting() || !view.getZone().equals( Zone.ALL ) ) ;
        actions.get( Id.PAN ).putValue( javax.swing.Action.SELECTED_KEY, view.isPanning() ) ;
        prefs.put( PREF_LOOK, view.getLook().toText() ) ;
        prefs.putBoolean( PREF_PAN, view.isPanning() ) ;
    }

    private void pipLookChanged() {
        prefs.put( PREF_PIP_LOOK, pip.getLook().toText() ) ;
    }

    /** What to show in the small window, from the window itself. */
    private JPopupMenu pipMenu( TutorModel model ) {
        JPopupMenu m = new JPopupMenu() ;
        javax.swing.JMenuItem original = m.add( "Original" ) ;
        original.addActionListener( e -> model.pin( new Pin( Shown.REFERENCE, 0 ) ) ) ;
        model.addListener( e -> { if( e instanceof TutorEvent.TutorialOpened ) original.setVisible( model.picture( Shown.REFERENCE ).isPresent() ) ; } ) ;
        m.add( "Final painting" ).addActionListener( e -> model.pin( Pin.FINAL ) ) ;
        m.add( "Current stage" ) .addActionListener( e -> model.pin( new Pin( Shown.STAGE, model.getStage() ) ) ) ;
        m.addSeparator() ;
        m.add( "Zoom to an area…" ).addActionListener( e -> pip.setSelecting( true ) ) ;
        m.add( "Zoom in" )       .addActionListener( e -> pip.zoom( 1 ) ) ;
        m.add( "Zoom out" )      .addActionListener( e -> pip.zoom( -1 ) ) ;
        m.add( "Reset view" )    .addActionListener( e -> pip.setLook( ZoomView.Look.WHOLE ) ) ;
        m.addSeparator() ;
        m.add( "Close" )         .addActionListener( e -> model.setPinShowing( false ) ) ;
        return m ;
    }

    private void savePlace() {
        PictureInPicture.Place p = pip.getPlace() ;
        prefs.put( PREF_PIP, p.x() + "," + p.y() + "," + p.width() ) ;
        Prefs.flush( prefs ) ;
    }

    /** The strip keeps the height the user gave it, as far as it fits, when the window is resized. */
    private void applyStripHeight() {
        split.validate() ;
        int controls = split.getRightComponent().getHeight() - strip.getHeight() ;
        int y = split.getHeight() - split.getDividerSize() - controls - stripHeight ;
        split.setDividerLocation( Math.max( split.getLeftComponent().getMinimumSize().height, y ) ) ;
        split.validate() ;
    }

    private void saveStripHeight() {
        stripHeight = strip.getHeight() ;
        prefs.putInt( PREF_STRIP, stripHeight ) ;
        Prefs.flush( prefs ) ;
    }

    private JPanel transport( TutorActions actions ) {
        JPanel p = new JPanel( new FlowLayout( FlowLayout.CENTER, 4, 6 ) ) ;
        p.add( button( actions, Id.FIRST,    Glyph.FIRST ) ) ;
        p.add( button( actions, Id.PREVIOUS, Glyph.PREVIOUS ) ) ;
        JButton play = new JButton( actions.get( Id.PLAY ) ) ;
        play.setFocusable( false ) ;
        play.setPreferredSize( new Dimension( 96, play.getPreferredSize().height + 4 ) ) ;
        p.add( play ) ;
        p.add( button( actions, Id.NEXT, Glyph.NEXT ) ) ;
        p.add( button( actions, Id.LAST, Glyph.LAST ) ) ;
        p.add( Box.createHorizontalStrut( 18 ) ) ;
        p.add( button( actions, Id.SLOWER, Glyph.SLOWER ) ) ;
        speed.setHorizontalAlignment( JLabel.CENTER ) ;
        speed.setPreferredSize( new Dimension( 116, speed.getFontMetrics( speed.getFont() ).getHeight() ) ) ;
        p.add( speed ) ;
        p.add( button( actions, Id.FASTER, Glyph.FASTER ) ) ;
        return p ;
    }

    private static JButton button( TutorActions actions, Id id, Glyph g ) {
        return Icons.iconOnly( new JButton( actions.get( id ) ), g ) ;
    }

    public GridOptions getGrid() {
        return grid ;
    }

    public void setGrid( GridOptions g ) {
        grid = g ;
        grid.save( prefs ) ;
        Prefs.flush( prefs ) ;
        gridControls.show( g ) ;
        view.repaint() ;
    }

    private void showPicture() {
        if( model.getOpen() == null ) {
            setSubtitle( "" ) ;
            view.setMessage( "Choose a tutorial on the left, or make a new one" ) ;
            return ;
        }
        view.setFile( model.displayedFile().orElse( null ) ) ;
        showTitle() ;
        int i = model.getStage(), n = model.getStages().size() ;
        for( int k = 1; k <= AHEAD && i + k < n; k++ ) store.prepare( model.getOpen().file( model.getStages().get( i + k ) ) ) ;
    }

    private void showTitle() {
        if( model.getOpen() == null || video.isIn( VideoPlace.DISPLAY ) ) return ;
        int i = model.getStage(), n = model.getStages().size() ;
        String t = ( model.getShown() == Shown.STAGE
                     ? "Stage " + ( i + 1 ) + " of " + n + " · " + TimeCode.label( model.getStages().get( i ).time() ) + " in the video"
                     : model.getShown().title() ) ;
        setSubtitle( view.isSelecting() ? "Drag over the part to focus on (Esc to stop)" : view.getZone().equals( Zone.ALL ) ? t : t + " · focus zone" ) ;
    }

    private void showSpeed() {
        double s = model.getSecondsPerPicture() ;
        speed.setText( ( s == Math.rint( s ) ? String.valueOf( (int) s ) : String.valueOf( s ) ) + " s per picture" ) ;
    }
}
