package com.sandy.arttutor.ui;

import com.sandy.arttutor.io.BookmarkFile ;
import com.sandy.arttutor.io.GroupsFile ;
import com.sandy.arttutor.io.PaintingsFile ;
import com.sandy.arttutor.model.Listing ;
import com.sandy.arttutor.io.Stages ;
import com.sandy.arttutor.core.TimeCode ;
import com.sandy.arttutor.io.Workspace ;
import com.sandy.arttutor.io.Workspace.Entry ;
import com.sandy.arttutor.io.Workspace.State ;
import com.sandy.arttutor.model.Pin ;
import com.sandy.arttutor.model.TutorModel ;
import com.sandy.arttutor.model.event.TutorEvent ;
import com.sandy.arttutor.ui.TutorActions.Id ;
import com.sandy.arttutor.ui.common.ImageStore ;
import com.sandy.arttutor.ui.common.Prefs ;
import com.sandy.arttutor.ui.display.DisplayPanel ;
import com.sandy.arttutor.ui.display.FramesPlace ;
import com.sandy.arttutor.ui.display.VideoPlace ;
import com.sandy.arttutor.ui.library.FreeSpace ;
import com.sandy.arttutor.ui.library.LibraryPanel ;
import com.sandy.arttutor.ui.paintings.PaintingsPanel ;
import com.sandy.arttutor.ui.theme.ThemeManager ;
import com.sandy.arttutor.ui.wizard.NewTutorialWizard ;

import javax.swing.Action ;
import javax.swing.JFileChooser ;
import javax.swing.JFrame ;
import javax.swing.JOptionPane ;
import javax.swing.JPanel ;
import javax.swing.Timer ;
import java.awt.BorderLayout ;
import java.awt.Desktop ;
import java.awt.Dimension ;
import java.awt.GraphicsEnvironment ;
import java.awt.Rectangle ;
import java.awt.event.ComponentAdapter ;
import java.awt.event.ComponentEvent ;
import java.awt.event.WindowAdapter ;
import java.awt.event.WindowEvent ;
import java.io.File ;
import java.io.IOException ;
import java.util.stream.Collectors ;
import java.util.function.Predicate ;
import java.util.Set ;
import java.util.List ;
import java.util.prefs.Preferences ;

/**
 * The main window.
 *
 * <pre>
 *  ┌───────────┬────────────┬──────────────────────────┐
 *  │ Tutorials │ Original   │  Display                 │
 *  │           │            │                          │
 *  │           ├────────────┤                          │
 *  │           │ Final      ├──────────────────────────┤
 *  │           │ painting   │  controls, film strip    │
 *  └───────────┴────────────┴──────────────────────────┘
 * </pre>
 *
 * Each pane can be minimised, hidden or maximised: see {@link Panes}.
 * The frame only assembles panels; it holds no application state.
 */
public class TutorFrame extends JFrame implements TutorActions.Host {

    public static final String APP_NAME = "Art Tutor" ;

    private static final String PREF_WORKSPACE = "workspace", PREF_TUTORIAL = "tutorial",
            PREF_BOUNDS = "bounds", PREF_MAXIMIZED = "maximized",
            PREF_SPEED = "secondsPerPicture", PREF_STAGES = "stages",
            PREF_PIP = "pictureInPicture", PREF_LISTING = "listing", PREF_PINS = "pins" ;

    private final Preferences    prefs = Preferences.userNodeForPackage( TutorFrame.class ) ;
    private final TutorModel     model ;
    private final TutorActions   actions ;
    private final DisplayPanel   display ;
    private final Panes          panes ;
    private NewTutorialWizard    wizard ;
    private final Timer saveSoon = new Timer( 400, e -> savePreferences() ) ;

    public TutorFrame( TutorModel model, ThemeManager themes ) {
        super( APP_NAME ) ;
        this.model = model ;
        actions = new TutorActions( model, themes, this ) ;
        ImageStore pictures = new ImageStore( 0, 24 ) ;
        LibraryPanel   library   = new LibraryPanel( model, actions, this::choose, this::freeSpace ) ;
        PaintingsPanel paintings = new PaintingsPanel( model, pictures, prefs ) ;
        display = new DisplayPanel( model, actions, pictures ) ;
        display.setBeforeEscape( paintings::stopChoosing ) ;
        display.setFocusable( true ) ;
        panes = new Panes( library, paintings, display, prefs, this::panesChanged ) ;
        actions.follow( panes ) ;
        themes.addListener( t -> panes.themeChanged() ) ;
        model.setSecondsPerPicture( prefs.getDouble( PREF_SPEED, model.getSecondsPerPicture() ) ) ;
        model.setPinShowing( prefs.getBoolean( PREF_PIP, false ) ) ;
        model.setListing( Prefs.getEnum( prefs, PREF_LISTING, Listing.ALL ) ) ;
        new Player( model ) ;
        PlayerKeys.install( this, actions, display::ownKey ) ;

        JPanel content = new JPanel( new BorderLayout() ) ;
        content.add( panes, BorderLayout.CENTER ) ;
        content.add( new StatusBar( model ), BorderLayout.SOUTH ) ;
        setContentPane( content ) ;
        setJMenuBar( new TutorMenuBar( actions ) ) ;

        model.addListener( e -> {
            if( e instanceof TutorEvent.TutorialOpened o ) {
                setTitle( o.entry() == null ? APP_NAME : o.entry().title() + " — " + APP_NAME ) ;
                display.requestFocusInWindow() ;
            }
            if( e instanceof TutorEvent.BookmarksChanged b && b.edited() ) saveBookmarks() ;
            if( e instanceof TutorEvent.PaintingsChanged ) savePaintings() ;
            if( e instanceof TutorEvent.GroupsChanged )    saveGroups() ;
            saveSoon.restart() ;
        } ) ;
        // Saved shortly after every change, not only on exit, so that nothing is lost if the app is stopped
        saveSoon.setRepeats( false ) ;
        ComponentAdapter moved = new ComponentAdapter() {
            @Override public void componentMoved( ComponentEvent e )   { saveSoon.restart() ; }
            @Override public void componentResized( ComponentEvent e ) { saveSoon.restart() ; }
        } ;
        addComponentListener( moved ) ;
        addWindowStateListener( e -> saveSoon.restart() ) ;
        setDefaultCloseOperation( DO_NOTHING_ON_CLOSE ) ;
        addWindowListener( new WindowAdapter() {
            @Override
            public void windowClosing( WindowEvent e ) {
                requestExit() ;
            }
        } ) ;
    }

    /** Opens the window where it last was; the first time, filling the screen. */
    public void showWindow() {
        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds() ;
        setMinimumSize( new Dimension( 900, 600 ) ) ;
        Rectangle r = parse( prefs.get( PREF_BOUNDS, "" ) ) ;
        if( r != null && screen.intersects( r ) ) setBounds( r.intersection( screen ) ) ;
        else {
            setSize( Math.min( 1440, screen.width ), Math.min( 960, screen.height ) ) ;
            setLocationRelativeTo( null ) ;
        }
        if( prefs.getBoolean( PREF_MAXIMIZED, true ) ) setExtendedState( getExtendedState() | MAXIMIZED_BOTH ) ;
        setVisible( true ) ;
    }

    /**
     * Opens what the user asked for, or else the last workspace and tutorial.
     *
     * @param folder a workspace or a tutorial's folder; null if none was given
     */
    public void openAtStart( File folder ) {
        String last = prefs.get( PREF_TUTORIAL, null ) ;
        String ws   = prefs.get( PREF_WORKSPACE, null ) ;
        if( folder != null && Workspace.entry( folder ) != null ) {
            File parent = folder.getParentFile() ;
            if( parent != null && parent.getName().equals( Workspace.TUTORIALS ) ) ws = parent.getParent() ;
            last = folder.getPath() ;
        }
        else if( folder != null ) {
            if( !folder.isDirectory() ) JOptionPane.showMessageDialog( this, "There is no folder " + folder, APP_NAME, JOptionPane.WARNING_MESSAGE ) ;
            else ws = folder.getPath() ;
        }
        if( ws != null && new File( ws ).isDirectory() ) setWorkspace( new File( ws ) ) ;
        Entry e = last == null ? null : Workspace.entry( new File( last ) ) ;
        if( e != null && e.state() == State.READY && ( folder != null && last.equals( folder.getPath() ) || model.find( e.folder() ).isPresent() ) ) {
            open( e ) ;
        }
        else model.getTutorials().stream().filter( t -> t.state() == State.READY ).findFirst().ifPresent( this::open ) ;
    }

    /** Opens a tutorial at the stage it was last left at, with its small windows. */
    private void open( Entry e ) {
        String key = Prefs.key( e.folder() ) ;
        model.open( e, prefs.node( PREF_STAGES ).getInt( key, 0 ), Pin.parseAll( prefs.node( PREF_PINS ).get( key, "" ) ) ) ;
    }

    private void setWorkspace( File root ) {
        prefs.put( PREF_WORKSPACE, root.getPath() ) ;
        model.setWorkspace( new Workspace( root ) ) ;
    }

    /** Opens an entry, carries on with an unfinished one, or says what is wrong with it. */
    private void choose( Entry e ) {
        switch( e.state() ) {
            case READY      -> { if( model.getOpen() == null || !model.getOpen().folder().equals( e.folder() ) ) open( e ) ; }
            case UNFINISHED -> showWizard( e.folder() ) ;
            case BROKEN     -> JOptionPane.showMessageDialog( this, e.problem(), e.title(), JOptionPane.WARNING_MESSAGE ) ;
        }
    }

    // ---------------- TutorActions.Host ----------------

    @Override
    public void newTutorial() {
        if( model.getWorkspace() == null ) {
            openWorkspace() ;
            if( model.getWorkspace() == null ) return ;
        }
        showWizard( null ) ;
    }

    /** @param draft an unfinished tutorial's folder; null to start a new one */
    private void showWizard( File draft ) {
        if( wizard != null && wizard.isDisplayable() ) {
            if( draft != null && !draft.equals( wizard.getFolder() ) ) {
                JOptionPane.showMessageDialog( wizard, "Close this one first. Your work on it is kept.", APP_NAME, JOptionPane.INFORMATION_MESSAGE ) ;
            }
            wizard.toFront() ;
            return ;
        }
        try {
            wizard = new NewTutorialWizard( this, model.getWorkspace(), draft, model::refresh, folder -> {
                model.refresh() ;
                model.find( folder ).ifPresent( this::choose ) ;
            } ) ;
            wizard.setVisible( true ) ;
        }
        catch( IOException e ) {
            JOptionPane.showMessageDialog( this, e.getMessage(), APP_NAME, JOptionPane.ERROR_MESSAGE ) ;
        }
    }

    @Override
    public void openWorkspace() {
        File f = chooseFolder( "Choose the workspace: the folder that holds “tutorials”",
                               model.getWorkspace() == null ? null : model.getWorkspace().root() ) ;
        if( f == null ) return ;
        if( f.getName().equals( Workspace.TUTORIALS ) && f.getParentFile() != null ) f = f.getParentFile() ;   // one level too deep
        setWorkspace( f ) ;
    }

    @Override
    public void openTutorialFolder() {
        File f = chooseFolder( "Choose a tutorial's folder", model.getWorkspace() == null ? null : model.getWorkspace().tutorialsDir() ) ;
        if( f == null ) return ;
        Entry e = Workspace.entry( f ) ;
        if( e == null ) JOptionPane.showMessageDialog( this, "“" + f.getName() + "” is not a tutorial: it has no tutorial.json.", APP_NAME,
                                                       JOptionPane.WARNING_MESSAGE ) ;
        else choose( e ) ;
    }

    private File chooseFolder( String title, File start ) {
        JFileChooser c = new JFileChooser( start != null && start.isDirectory() ? start : Prefs.lastDir( prefs, "dir" ) ) ;
        c.setFileSelectionMode( JFileChooser.DIRECTORIES_ONLY ) ;
        c.setDialogTitle( title ) ;
        if( c.showDialog( this, "Open" ) != JFileChooser.APPROVE_OPTION ) return null ;
        Prefs.rememberDir( prefs, "dir", c.getSelectedFile() ) ;
        return c.getSelectedFile() ;
    }

    @Override
    public void reveal() {
        if( model.getOpen() == null ) return ;
        try {
            Desktop.getDesktop().open( model.getOpen().folder() ) ;
        }
        catch( IOException | UnsupportedOperationException | IllegalArgumentException e ) {
            JOptionPane.showMessageDialog( this, "Could not open the folder: " + e.getMessage(), APP_NAME, JOptionPane.WARNING_MESSAGE ) ;
        }
    }

    @Override
    public void freeSpace() {
        if( model.getOpen() != null ) freeSpace( model.getOpen() ) ;
    }

    private void freeSpace( Entry e ) {
        display.closeVideo() ;                    // its file may be about to go
        if( FreeSpace.ask( this, e ) ) model.refresh() ;
    }

    @Override public void togglePane( Panes.Pane p ) { panes.toggle( p ) ; }
    @Override public void toggleMaximized()          { panes.toggleMaximized( Panes.Pane.DISPLAY ) ; }
    @Override public void zoom( int steps )          { display.zoom( steps ) ; }
    @Override public void resetView()                { display.resetView() ; }
    @Override public void toggleStack()              { display.toggleStack() ; }
    @Override public void togglePip()                { display.togglePip() ; }
    @Override public void toggleZone()               { display.toggleZone() ; }
    @Override public void toggleVideo()              { display.toggleVideo() ; }
    @Override public void placeVideo( VideoPlace p ) { display.placeVideo( p ) ; }
    @Override public void toggleToolbar()            { display.toggleToolbar() ; }
    @Override public void placeFrames( FramesPlace p ) { display.placeFrames( p ) ; }
    @Override public void togglePan()                { display.togglePan() ; }
    @Override public void showAllPanes()             { panes.showAll() ; }

    private void panesChanged() {
        actions.follow( panes ) ;
        saveSoon.restart() ;
    }

    @Override
    public void toggleGrid() {
        boolean on = !display.getGrid().showing() ;
        display.setGrid( display.getGrid().withShowing( on ) ) ;
        actions.get( Id.GRID ).putValue( Action.SELECTED_KEY, on ) ;
    }

    @Override
    public void requestExit() {
        if( wizard != null && wizard.isDisplayable() && !wizard.requestClose() ) return ;
        savePreferences() ;
        dispose() ;
        System.exit( 0 ) ;
    }

    @Override
    public void deleteStages( List<Integer> stages ) {
        if( model.getOpen() == null || stages.isEmpty() ) return ;
        model.pause() ;
        if( stages.size() >= model.getStages().size() ) {
            JOptionPane.showMessageDialog( this, "A tutorial needs at least one stage, so they can't all be deleted.", APP_NAME, JOptionPane.INFORMATION_MESSAGE ) ;
            return ;
        }
        String what = stages.size() == 1 ? "the stage at " + TimeCode.label( model.getStages().get( stages.get( 0 ) ).time() ) : "the " + stages.size() + " bookmarked stages"
                      + ( model.getShownGroups().isEmpty() ? "" : " in " + model.getShownGroups().stream().map( g -> g.isEmpty() ? "no group" : "“" + g + "”" ).collect( java.util.stream.Collectors.joining( ", " ) ) ) ;
        String then = stages.size() == 1 ? "Its picture goes to the Trash." : "Their pictures go to the Trash." ;
        Object[] options = { "Delete", "Cancel" } ;
        int a = JOptionPane.showOptionDialog( this, "Delete " + what + " from this tutorial?\n" + then, "Delete", JOptionPane.OK_CANCEL_OPTION,
                                              JOptionPane.WARNING_MESSAGE, null, options, options[1] ) ;
        if( a == 0 ) removeStages( stages, FreeSpace::trash ) ;
    }

    @Override
    public void findDuplicates() {
        if( model.getOpen() == null ) return ;
        model.pause() ;
        new Duplicates( this, model ).setVisible( true ) ;
    }

    void removeStages( List<Integer> stages, Predicate<File> trash ) {
        Set<String> images = stages.stream().map( i -> model.getStages().get( i ).image() ).collect( Collectors.toSet() ) ;
        try {
            Stages.Removed r = Stages.remove( model.getOpen().folder(), images, trash ) ;
            model.stagesRemoved( r.tutorial() ) ;
            model.refresh() ;                     // the list says how many there are
            if( !r.kept().isEmpty() ) JOptionPane.showMessageDialog( this, "Deleted, but these pictures couldn't be moved to the Trash and are still in the folder:\n"
                    + r.kept().stream().map( File::getName ).collect( Collectors.joining( ", " ) ), APP_NAME, JOptionPane.WARNING_MESSAGE ) ;
        }
        catch( IOException e ) {
            JOptionPane.showMessageDialog( this, "Could not delete: " + e.getMessage(), APP_NAME, JOptionPane.WARNING_MESSAGE ) ;
        }
    }

    private void saveBookmarks() {
        try {
            BookmarkFile.write( model.getOpen().folder(), model.getBookmarkedImages() ) ;
        }
        catch( IOException e ) {
            JOptionPane.showMessageDialog( this, "Could not save the bookmarks: " + e.getMessage(), APP_NAME, JOptionPane.WARNING_MESSAGE ) ;
        }
    }

    private void saveGroups() {
        try {
            GroupsFile.write( model.getOpen().folder(), model.getGroupsToSave() ) ;
        }
        catch( IOException e ) {
            JOptionPane.showMessageDialog( this, "Could not save the groups: " + e.getMessage(), APP_NAME, JOptionPane.WARNING_MESSAGE ) ;
        }
    }

    private void savePaintings() {
        try {
            PaintingsFile.write( model.getOpen().folder(), model.getPaintingsChoice() ) ;
        }
        catch( IOException e ) {
            JOptionPane.showMessageDialog( this, "Could not save the choice of paintings: " + e.getMessage(), APP_NAME, JOptionPane.WARNING_MESSAGE ) ;
        }
    }

    private void savePreferences() {
        saveSoon.stop() ;
        panes.save( prefs ) ;
        prefs.putBoolean( PREF_PIP, model.isPinShowing() ) ;
        prefs.put( PREF_LISTING, model.getListing().name() ) ;
        prefs.putDouble( PREF_SPEED, model.getSecondsPerPicture() ) ;
        boolean max = ( getExtendedState() & MAXIMIZED_BOTH ) == MAXIMIZED_BOTH ;
        prefs.putBoolean( PREF_MAXIMIZED, max ) ;
        if( !max ) prefs.put( PREF_BOUNDS, getX() + "," + getY() + "," + getWidth() + "," + getHeight() ) ;
        if( model.getOpen() != null ) {
            prefs.put( PREF_TUTORIAL, model.getOpen().folder().getPath() ) ;
            prefs.node( PREF_STAGES ).putInt( Prefs.key( model.getOpen().folder() ), model.getStage() ) ;
            prefs.node( PREF_PINS ).put( Prefs.key( model.getOpen().folder() ), Pin.toText( model.getPins().values() ) ) ;
        }
        Prefs.flush( prefs ) ;
    }

    @Override
    public void showAbout() {
        JOptionPane.showMessageDialog( this, APP_NAME + "\nMake painting tutorials from videos, and study them stage by stage.",
                                       "About " + APP_NAME, JOptionPane.INFORMATION_MESSAGE ) ;
    }

    private static Rectangle parse( String s ) {
        try {
            String[] p = s.split( "," ) ;
            return p.length != 4 ? null : new Rectangle( Integer.parseInt( p[0] ), Integer.parseInt( p[1] ), Integer.parseInt( p[2] ), Integer.parseInt( p[3] ) ) ;
        }
        catch( NumberFormatException e ) {
            return null ;
        }
    }
}
