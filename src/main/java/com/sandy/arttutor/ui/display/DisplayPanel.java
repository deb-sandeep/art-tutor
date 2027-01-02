package com.sandy.arttutor.ui.display;

import com.sandy.arttutor.core.TimeCode ;
import com.sandy.arttutor.model.Shown ;
import com.sandy.arttutor.model.TutorModel ;
import com.sandy.arttutor.model.event.TutorEvent ;
import com.sandy.arttutor.ui.TutorActions ;
import com.sandy.arttutor.ui.TutorActions.Id ;
import com.sandy.arttutor.ui.common.Icons ;
import com.sandy.arttutor.ui.common.Icons.Glyph ;
import com.sandy.arttutor.ui.common.Finder ;
import com.sandy.arttutor.ui.common.ImageStore ;
import com.sandy.arttutor.ui.common.PictureView.Zone ;
import com.sandy.arttutor.ui.common.Pinch ;
import com.sandy.arttutor.ui.common.Prefs ;
import com.sandy.arttutor.ui.common.SectionPanel ;
import com.sandy.arttutor.ui.common.UserSplit ;
import com.sandy.arttutor.ui.stack.StackPanel ;
import com.sandy.arttutor.ui.stack.StackView ;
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
import java.awt.GridBagLayout ;
import java.awt.Point ;
import java.util.prefs.Preferences ;

/** The picture on display, large, with its grid; with the film strip and the player's controls on one side of it. */
public class DisplayPanel extends SectionPanel {

    private static final int AHEAD = 3 ;   // pictures read in advance, so that fast play keeps up

    private final Preferences prefs = Preferences.userNodeForPackage( DisplayPanel.class ) ;
    private static final String PREF_WIDTH = "filmStripWidth", PREF_HEIGHT = "filmStripHeight", PREF_FRAMES = "framesPlace",
            PREF_LOOK = "look", PREF_PAN = "pan", PREF_TOOLBAR = "toolbar", PREF_ZONES = "zones", PREF_STACK = "stack" ;
    private static final int    MARGIN = 12 ;

    private final PipDeck      pips ;
    private final FilmStrip    strip ;
    private final UserSplit    split ;
    private int                stripWidth, stripHeight ;     // in a column, and with its controls in a row
    private FramesPlace        framesPlace ;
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
    private final StackPanel   stack ;
    private boolean            stacked ;             // the layer stack is asked for
    private final JPanel       list ;                // the thumbnails, under the button for their groups
    private final JPanel       easel, toolbar, stageBar, controls, frames, videoRow = new JPanel( new BorderLayout() ) ;

    public DisplayPanel( TutorModel model, TutorActions actions, ImageStore store ) {
        super( "Display" ) ;
        this.model = model ;
        this.store = store ;
        this.actions = actions ;
        grid  = GridOptions.load( prefs ) ;
        strip = new FilmStrip( model, () -> video().play(), () -> actions.get( Id.DELETE_STAGE ).actionPerformed( null ) ) ;
        GroupMenus groups = new GroupMenus( model, strip ) ;
        strip.setGroups( groups ) ;
        list = new JPanel( new BorderLayout() ) ;
        list.add( groups.row(), BorderLayout.NORTH ) ;
        list.add( strip, BorderLayout.CENTER ) ;

        view = new ZoomView( store, this::lookChanged, this::setZone ) ;
        view.setOverlay( ( g, w, h ) -> grid.paint( g, w, h ) ) ;
        view.setMessage( "Choose a tutorial on the left, or make a new one" ) ;

        gridControls = new GridControls( grid, this::setGrid ) ;
        JPopupMenu keep = new JPopupMenu() ;
        keep.add( actions.get( Id.PIN_DISPLAYED ) ) ;
        keep.add( actions.get( Id.PLAY_VIDEO ) ) ;
        keep.add( Finder.LABEL ).addActionListener( e -> model.displayedFile().ifPresent( f -> Finder.show( this, java.util.List.of( f ) ) ) ) ;
        view.setComponentPopupMenu( keep ) ;

        video = new VideoDeck( model, store, prefs, view::getZone, this::lookChanged, this::arrangeVideo, strip::setVideoTime ) ;

        stack   = new StackPanel( model, prefs, this::stackChanged ) ;
        stacked = prefs.getBoolean( PREF_STACK, false ) ;
        easel = new JPanel( null ) {
            @Override
            public boolean isOptimizedDrawingEnabled() {
                return false ;                    // the small window overlaps the picture
            }

            @Override
            public void doLayout() {
                view.setBounds( MARGIN, MARGIN, Math.max( 0, getWidth() - 2 * MARGIN ), Math.max( 0, getHeight() - 2 * MARGIN ) ) ;
                stack.view().setBounds( 0, 0, getWidth(), getHeight() ) ;
                if( video.screen().getParent() == this ) video.screen().setBounds( view.getBounds() ) ;
                PictureInPicture small = video.small() ;
                small.setBounds( small.getPlace().in( getWidth(), getHeight(), small.aspect() ) ) ;
                if( pips != null ) pips.layOut( getWidth(), getHeight() ) ;
            }

            @Override
            protected void paintComponent( Graphics g ) {
                g.setColor( UiKeys.color( UiKeys.EASEL ) ) ;
                g.fillRect( 0, 0, getWidth(), getHeight() ) ;
            }
        } ;
        easel.setMinimumSize( new Dimension( 200, 120 ) ) ;
        easel.add( video.small() ) ;              // first, so on top
        easel.add( view ) ;
        easel.add( stack.view() ) ;
        easel.add( video.screen() ) ;             // only one of the two is visible
        java.awt.event.MouseAdapter focus = new java.awt.event.MouseAdapter() {
            @Override
            public void mousePressed( java.awt.event.MouseEvent e ) {
                requestFocusInWindow() ;          // the player's keys work again after typing in the grid settings
            }
        } ;
        pips = new PipDeck( model, store, prefs, easel, view::getZone, ( g, w, h ) -> grid.paint( g, w, h ), focus,
                            () -> video.isIn( VideoPlace.SMALL ) ? video.small().getPlace() : null, () -> stacked ) ;
        easel.addMouseListener( focus ) ;
        view.addMouseListener( focus ) ;
        stack.view().addMouseListener( focus ) ;
        video.screen().addMouseListener( focus ) ;
        video.small().addMouseListener( focus ) ;
        video.screen().setComponentPopupMenu( videoMenu() ) ;
        video.small().setComponentPopupMenu( videoMenu() ) ;

        stageBar = transport( actions ) ;
        JPanel marks = new JPanel( new FlowLayout( FlowLayout.CENTER, 1, 4 ) ) ;
        marks.add( Icons.iconOnly( new JToggleButton( actions.get( Id.BOOKMARK ) ), Glyph.BOOKMARK ) ) ;
        marks.add( Icons.iconOnly( new JToggleButton( actions.get( Id.BOOKMARKS_ONLY ) ), Glyph.BOOKMARKS_ONLY ) ) ;
        marks.add( Icons.iconOnly( new JToggleButton( actions.get( Id.BOOKMARKS_HIDDEN ) ), Glyph.HIDE ) ) ;
        marks.add( button( actions, Id.FIND_DUPLICATES, Glyph.DUPLICATES ) ) ;
        marks.add( button( actions, Id.DELETE_BOOKMARKED, Glyph.TRASH ) ) ;
        JPopupMenu sides = new JPopupMenu() ;
        for( Id id : new Id[]{ Id.FRAMES_RIGHT, Id.FRAMES_BOTTOM, Id.FRAMES_LEFT, Id.FRAMES_TOP } ) sides.add( new JRadioButtonMenuItem( actions.get( id ) ) ) ;
        JButton side = Icons.iconOnly( new JButton(), Glyph.FRAMES_PLACE ) ;
        side.setToolTipText( "Which side of the picture the frames are on" ) ;
        side.addActionListener( e -> sides.show( side, 0, side.getHeight() ) ) ;
        marks.add( side ) ;
        JPanel rows = new JPanel( new BorderLayout() ) ;
        rows.add( stageBar, BorderLayout.NORTH ) ;
        rows.add( marks, BorderLayout.SOUTH ) ;
        controls = new JPanel( new GridBagLayout() ) ;     // keeps them in the middle
        controls.add( rows ) ;
        frames = new JPanel( new BorderLayout() ) ;

        stripWidth  = Math.max( FilmStrip.MIN_WIDTH,  prefs.getInt( PREF_WIDTH,  FilmStrip.DEFAULT_WIDTH ) ) ;
        stripHeight = Math.max( FilmStrip.MIN_HEIGHT, prefs.getInt( PREF_HEIGHT, FilmStrip.DEFAULT_HEIGHT ) ) ;
        framesPlace = Prefs.getEnum( prefs, PREF_FRAMES, FramesPlace.RIGHT ) ;
        split = new UserSplit( easel, frames, this::saveStripSize ) ;
        arrangeFrames() ;
        split.addComponentListener( new java.awt.event.ComponentAdapter() {
            @Override
            public void componentResized( java.awt.event.ComponentEvent e ) {
                applyStripSize() ;
            }
        } ) ;
        JPanel body = new JPanel( new BorderLayout() ) ;
        toolbar = toolbar() ;
        toolbar.setVisible( prefs.getBoolean( PREF_TOOLBAR, true ) ) ;
        actions.get( Id.TOOLBAR ).putValue( javax.swing.Action.SELECTED_KEY, toolbar.isVisible() ) ;
        addHeaderControl( Icons.iconOnly( new JToggleButton( actions.get( Id.TOOLBAR ) ), Glyph.TOOLBAR ) ) ;
        body.add( toolbar, BorderLayout.NORTH ) ;
        body.add( split, BorderLayout.CENTER ) ;
        JPanel under = new JPanel( new BorderLayout() ) ;
        under.add( stack.controls(), BorderLayout.NORTH ) ;
        under.add( videoRow, BorderLayout.SOUTH ) ;
        body.add( under, BorderLayout.SOUTH ) ;
        setBody( body ) ;
        setMinimumSize( new Dimension( 420, 300 ) ) ;

        model.addListener( e -> {
            if( e instanceof TutorEvent.TutorialOpened o && o.entry() != null ) {
                view.setSelecting( false ) ;
                showZone( Zone.parse( prefs.node( PREF_ZONES ).get( zoneKey(), "" ) ) ) ;
                view.setLook( opened ? ZoomView.Look.WHOLE : ZoomView.Look.parse( saved ) ) ;       // the first one opens as it was left
                opened = true ;
            }
            else if( e instanceof TutorEvent.PictureChanged ) showPicture() ;
            else if( e instanceof TutorEvent.BookmarksChanged ) showMark() ;
            else if( e instanceof TutorEvent.PlaybackChanged ) showSpeed() ;
        } ) ;
        showSpeed() ;
        view.setPanning( prefs.getBoolean( PREF_PAN, true ) ) ;
        // For the whole panel: the pointer says which picture is meant, the pinch itself doesn't reliably
        Pinch.listen( this, factor -> pinch( factor, getMousePosition( true ) ) ) ;
        getInputMap( WHEN_IN_FOCUSED_WINDOW ).put( KeyStroke.getKeyStroke( "ESCAPE" ), "stopSelecting" ) ;
        getActionMap().put( "stopSelecting", new AbstractAction() {
            @Override
            public void actionPerformed( java.awt.event.ActionEvent e ) {
                if( beforeEscape.getAsBoolean() )            return ;
                else if( pips.stopChoosing() )                    return ;
                else if( video.stopChoosing() )              return ;
                else if( isStackOn() && stack.stop() )      return ;
                else if( view.isSelecting() )                view.setSelecting( false ) ;
                else if( !video.isIn( VideoPlace.WINDOW ) ) video.close() ;
                showTitle() ;
            }
        } ) ;
        actions.get( Id.GRID ).putValue( javax.swing.Action.SELECTED_KEY, grid.showing() ) ;
        arrangeVideo() ;
    }

    private java.util.function.BooleanSupplier beforeEscape = () -> false ;

    /** @param b asked first when Esc is pressed; true if it had something to stop */
    public void setBeforeEscape( java.util.function.BooleanSupplier b ) {
        beforeEscape = b ;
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
        t.add( Icons.iconOnly( new JToggleButton( actions.get( Id.STACK ) ), Glyph.LAYERS ) ) ;
        t.add( Icons.iconOnly( new JToggleButton( actions.get( Id.PIP ) ), Glyph.PICTURE_IN_PICTURE ) ) ;
        t.add( button( actions, Id.PIN_DISPLAYED, Glyph.ADD_PICTURE ) ) ;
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
        if( at == null ) return ;
        java.awt.Component c = SwingUtilities.getDeepestComponentAt( this, at.x, at.y ) ;
        if( c != null && c.getParent() instanceof StackView s ) c = s ;          // over its axes
        if( c instanceof ZoomView v )       v.zoomBy( factor, SwingUtilities.convertPoint( this, at, v ) ) ;
        else if( c instanceof StackView v ) v.zoomBy( factor, SwingUtilities.convertPoint( this, at, v ) ) ;
    }

    public void zoom( int steps ) {
        if( isStackOn() ) stack.view().zoom( steps ) ;
        else              onShow().zoom( steps ) ;
    }

    public void resetView() {
        if( isStackOn() ) stack.view().resetView() ;
        else              onShow().setLook( ZoomView.Look.WHOLE ) ;
    }

    // ---------------- The layer stack ----------------

    /** In place of the stages' pictures; the original and final painting are still shown flat, and the video plays instead of it. */
    private boolean isStackOn() {
        return stacked && model.getOpen() != null && model.getStages().size() > 1 && model.getShown() == Shown.STAGE && !video.isIn( VideoPlace.DISPLAY ) ;
    }

    public void toggleStack() {
        stacked = !stacked ;
        prefs.putBoolean( PREF_STACK, stacked ) ;
        Prefs.flush( prefs ) ;
        if( stacked && model.getShown() != Shown.STAGE ) model.showStage( model.getStage() ) ;
        pips.stackChanged() ;
        arrangeStack() ;
    }

    /** Shows or hides the small windows. If all there are belong to the layer stack, and that is off, another is opened. */
    public void togglePip() {
        if( model.isPinShowing() && !model.getPins().isEmpty() && !pips.isAnyVisible() ) model.pin( model.usualPin() ) ;
        else model.setPinShowing( !model.isPinShowing() ) ;
    }

    private void arrangeStack() {
        boolean on = isStackOn() ;
        if( on ) view.setSelecting( false ) ;
        stack.setVisible( on ) ;
        view.setVisible( !on && !video.isIn( VideoPlace.DISPLAY ) ) ;
        actions.get( Id.STACK ).putValue( javax.swing.Action.SELECTED_KEY, stacked ) ;
        stackChanged() ;
    }

    private void stackChanged() {
        if( frames == null || toolbar == null ) return ;          // still being made
        showTitle() ;
        lookChanged() ;
    }
    public void toggleToolbar() {
        toolbar.setVisible( !toolbar.isVisible() ) ;
        actions.get( Id.TOOLBAR ).putValue( javax.swing.Action.SELECTED_KEY, toolbar.isVisible() ) ;
        prefs.putBoolean( PREF_TOOLBAR, toolbar.isVisible() ) ;
        Prefs.flush( prefs ) ;
    }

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

    /** A plain key pressed in the main window. @return true if it was for the video or the layer stack, which have them while they are in the display */
    public boolean ownKey( int code ) {
        return video.isIn( VideoPlace.DISPLAY ) ? video.key( code ) : isStackOn() && stack.key( code ) ;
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
        arrangeStack() ;
        stageBar.setVisible( !here ) ;            // the keys are the video's then
        videoRow.removeAll() ;
        if( here || video.isIn( VideoPlace.SMALL ) ) videoRow.add( video.bar() ) ;
        videoRow.revalidate() ;
        videoRow.repaint() ;
        easel.revalidate() ;
        easel.repaint() ;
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
        if( video.isIn( VideoPlace.DISPLAY ) || isStackOn() ) return ;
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
        pips.resetViews() ;
        showTitle() ;
    }

    private void showZone( Zone z ) {
        view.setZone( z ) ;
        pips.setZone( z ) ;
        video.followZone() ;                    // the same part, to compare like with like
    }

    private String zoneKey() {
        return Prefs.key( model.getOpen().folder() ) ;
    }

    private void lookChanged() {
        if( isStackOn() ) {
            StackView s = stack.view() ;
            zoom.setText( Math.round( s.getZoomLevel() * 100 ) + "%" ) ;
            actions.get( Id.ZOOM_IN )   .setEnabled( s.getZoomLevel() < StackView.MAX_ZOOM ) ;
            actions.get( Id.ZOOM_OUT )  .setEnabled( s.getZoomLevel() > StackView.MIN_ZOOM ) ;
            actions.get( Id.RESET_VIEW ).setEnabled( s.isMovedAway() ) ;
            return ;
        }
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

    /** Puts the frames on this side of the picture. */
    public void placeFrames( FramesPlace p ) {
        framesPlace = p ;
        prefs.put( PREF_FRAMES, p.name() ) ;
        Prefs.flush( prefs ) ;
        arrangeFrames() ;
    }

    /** In a column the controls go under the frames; in a row beside them, where they take no height from the picture. */
    private void arrangeFrames() {
        boolean upright = framesPlace.isUpright(), first = framesPlace.isFirst() ;
        frames.removeAll() ;
        frames.add( list, BorderLayout.CENTER ) ;
        frames.add( controls, upright ? BorderLayout.SOUTH : BorderLayout.WEST ) ;
        frames.setMinimumSize( upright ? new Dimension( FilmStrip.MIN_WIDTH, 100 ) : new Dimension( 300, FilmStrip.MIN_HEIGHT ) ) ;
        strip.setUpright( upright ) ;
        actions.setUpright( upright ) ;
        toFirst   .setIcon( Icons.of( upright ? Glyph.FIRST_UP    : Glyph.FIRST ) ) ;
        toPrevious.setIcon( Icons.of( upright ? Glyph.PREVIOUS_UP : Glyph.PREVIOUS ) ) ;
        toNext    .setIcon( Icons.of( upright ? Glyph.NEXT_DOWN   : Glyph.NEXT ) ) ;
        toLast    .setIcon( Icons.of( upright ? Glyph.LAST_DOWN   : Glyph.LAST ) ) ;
        split.setLeftComponent( null ) ;
        split.setRightComponent( null ) ;
        split.setOrientation( upright ? UserSplit.HORIZONTAL_SPLIT : UserSplit.VERTICAL_SPLIT ) ;
        split.setLeftComponent( first ? frames : easel ) ;
        split.setRightComponent( first ? easel : frames ) ;
        applyStripSize() ;
        for( FramesPlace p : FramesPlace.values() ) {
            actions.get( Id.valueOf( "FRAMES_" + p ) ).putValue( javax.swing.Action.SELECTED_KEY, p == framesPlace ) ;
        }
    }

    /** The frames keep the size the user gave them, as far as it fits, when the window is resized. */
    private void applyStripSize() {
        boolean upright = framesPlace.isUpright() ;
        int all  = ( upright ? split.getWidth() : split.getHeight() ) - split.getDividerSize() ;
        int most = all - ( upright ? easel.getMinimumSize().width : easel.getMinimumSize().height ) ;
        if( most <= 0 ) return ;                  // not laid out yet
        int size = Math.min( most, upright ? stripWidth : stripHeight ) ;
        split.setDividerLocation( framesPlace.isFirst() ? size : all - size ) ;
        split.validate() ;
    }

    private JButton toFirst, toPrevious, toNext, toLast ;       // these point the way the frames run

    private void saveStripSize() {
        if( framesPlace.isUpright() ) stripWidth  = frames.getWidth() ;
        else                          stripHeight = frames.getHeight() ;
        prefs.putInt( PREF_WIDTH, stripWidth ) ;
        prefs.putInt( PREF_HEIGHT, stripHeight ) ;
        Prefs.flush( prefs ) ;
    }

    /** The player's controls, in two rows to fit under the thumbnails. */
    private JPanel transport( TutorActions actions ) {
        JPanel keys = new JPanel( new FlowLayout( FlowLayout.CENTER, 2, 4 ) ) ;
        keys.add( toFirst    = button( actions, Id.FIRST,    Glyph.FIRST ) ) ;
        keys.add( toPrevious = button( actions, Id.PREVIOUS, Glyph.PREVIOUS ) ) ;
        JButton play = new JButton( actions.get( Id.PLAY ) ) ;      // its icon changes with the action's
        play.setHideActionText( true ) ;
        play.setFocusable( false ) ;
        play.setPreferredSize( new Dimension( 44, play.getPreferredSize().height + 4 ) ) ;
        keys.add( play ) ;
        keys.add( toNext = button( actions, Id.NEXT, Glyph.NEXT ) ) ;
        keys.add( toLast = button( actions, Id.LAST, Glyph.LAST ) ) ;
        JPanel gap = new JPanel( new FlowLayout( FlowLayout.CENTER, 2, 0 ) ) ;
        gap.add( button( actions, Id.FASTER, Glyph.MINUS ) ) ;
        speed.setHorizontalAlignment( JLabel.CENTER ) ;
        speed.setToolTipText( "Seconds per picture when playing" ) ;
        speed.setPreferredSize( new Dimension( 60, speed.getFontMetrics( speed.getFont() ).getHeight() ) ) ;
        gap.add( speed ) ;
        gap.add( button( actions, Id.SLOWER, Glyph.PLUS ) ) ;
        JPanel p = new JPanel( new BorderLayout() ) ;
        p.add( keys, BorderLayout.NORTH ) ;
        p.add( gap, BorderLayout.SOUTH ) ;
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
        easel.repaint() ;
    }

    private void showPicture() {
        if( model.getOpen() == null ) {
            setSubtitle( "" ) ;
            arrangeStack() ;
            view.setMessage( "Choose a tutorial on the left, or make a new one" ) ;
            return ;
        }
        view.setFile( model.displayedFile().orElse( null ) ) ;
        if( stack.view().isVisible() != isStackOn() ) arrangeStack() ;
        showMark() ;
        showTitle() ;
        model.getListed().stream().filter( i -> i > model.getStage() ).limit( AHEAD )
             .forEach( i -> store.prepare( model.getOpen().file( model.getStages().get( i ) ) ) ) ;
    }

    private void showMark() {
        view.setMarked( model.getShown() == Shown.STAGE && model.isBookmarked( model.getStage() ) ) ;
    }

    private void showTitle() {
        if( model.getOpen() == null || video.isIn( VideoPlace.DISPLAY ) ) return ;
        if( isStackOn() ) {
            setSubtitle( stack.view().title() ) ;
            return ;
        }
        int i = model.getStage(), n = model.getStages().size() ;
        String t = ( model.getShown() == Shown.STAGE
                     ? "Stage " + ( i + 1 ) + " of " + n + " · " + TimeCode.label( model.getStages().get( i ).time() ) + " in the video"
                     : model.getShown().title() ) ;
        setSubtitle( view.isSelecting() ? "Drag over the part to focus on (Esc to stop)" : view.getZone().equals( Zone.ALL ) ? t : t + " · focus zone" ) ;
    }

    private void showSpeed() {
        double s = model.getSecondsPerPicture() ;
        speed.setText( ( s == Math.rint( s ) ? String.valueOf( (int) s ) : String.valueOf( s ) ) + " s" ) ;
    }
}
