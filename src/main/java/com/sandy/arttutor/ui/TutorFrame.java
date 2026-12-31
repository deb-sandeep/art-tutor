package com.sandy.arttutor.ui;

import com.sandy.arttutor.io.Workspace ;
import com.sandy.arttutor.io.Workspace.Entry ;
import com.sandy.arttutor.io.Workspace.State ;
import com.sandy.arttutor.model.TutorModel ;
import com.sandy.arttutor.model.event.TutorEvent ;
import com.sandy.arttutor.ui.TutorActions.Id ;
import com.sandy.arttutor.ui.common.ImageStore ;
import com.sandy.arttutor.ui.common.Prefs ;
import com.sandy.arttutor.ui.common.UserSplit ;
import com.sandy.arttutor.ui.display.DisplayPanel ;
import com.sandy.arttutor.ui.library.LibraryPanel ;
import com.sandy.arttutor.ui.paintings.PaintingsPanel ;
import com.sandy.arttutor.ui.theme.ThemeManager ;
import com.sandy.arttutor.ui.wizard.NewTutorialWizard ;

import javax.swing.Action ;
import javax.swing.BorderFactory ;
import javax.swing.JComponent ;
import javax.swing.JFileChooser ;
import javax.swing.JFrame ;
import javax.swing.JOptionPane ;
import javax.swing.JPanel ;
import javax.swing.JSplitPane ;
import javax.swing.SwingUtilities ;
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
 * The two left panels can be hidden, or the display maximized over both.
 * The frame only assembles panels; it holds no application state.
 */
public class TutorFrame extends JFrame implements TutorActions.Host {

    public static final String APP_NAME = "Art Tutor" ;

    private static final String PREF_WORKSPACE = "workspace", PREF_TUTORIAL = "tutorial",
            PREF_LIBRARY_WIDTH = "libraryWidth", PREF_PAINTINGS = "paintingsFraction",
            PREF_SHOW_LIBRARY = "showLibrary", PREF_SHOW_PAINTINGS = "showPaintings",
            PREF_BOUNDS = "bounds", PREF_MAXIMIZED = "maximized",
            PREF_DISPLAY_ONLY = "displayOnly", PREF_SPEED = "secondsPerPicture", PREF_STAGES = "stages" ;

    private final Preferences    prefs = Preferences.userNodeForPackage( TutorFrame.class ) ;
    private final TutorModel     model ;
    private final TutorActions   actions ;
    private final LibraryPanel   library ;
    private final PaintingsPanel paintings ;
    private final DisplayPanel   display ;
    private final JPanel         body = new JPanel( new BorderLayout() ) ;
    private NewTutorialWizard    wizard ;

    private boolean showLibrary   = prefs.getBoolean( PREF_SHOW_LIBRARY, true ) ;
    private boolean showPaintings = prefs.getBoolean( PREF_SHOW_PAINTINGS, true ) ;
    private boolean maximized     = prefs.getBoolean( PREF_DISPLAY_ONLY, false ) ;
    private int     libraryWidth      = Math.max( 140, prefs.getInt( PREF_LIBRARY_WIDTH, 250 ) ) ;
    private double  paintingsFraction = Math.max( 0.08, Math.min( 0.8, prefs.getDouble( PREF_PAINTINGS, 0.32 ) ) ) ;
    private JSplitPane outer ;   // tutorials | the rest; null while one side is hidden
    private JSplitPane inner ;   // paintings | display
    private final Timer saveSoon = new Timer( 400, e -> savePreferences() ) ;

    public TutorFrame( TutorModel model, ThemeManager themes ) {
        super( APP_NAME ) ;
        this.model = model ;
        actions = new TutorActions( model, themes, this ) ;
        ImageStore pictures = new ImageStore( 0, 24 ) ;
        library   = new LibraryPanel( model, actions, this::choose ) ;
        paintings = new PaintingsPanel( model, pictures ) ;
        display   = new DisplayPanel( model, actions, pictures ) ;
        model.setSecondsPerPicture( prefs.getDouble( PREF_SPEED, model.getSecondsPerPicture() ) ) ;
        new Player( model ) ;
        PlayerKeys.install( this, actions ) ;

        // A hidden panel misses the theme switch
        themes.addListener( t -> { for( JComponent c : new JComponent[]{ library, paintings, display } ) SwingUtilities.updateComponentTreeUI( c ) ; } ) ;

        body.setBorder( BorderFactory.createEmptyBorder( 8, 8, 8, 8 ) ) ;
        JPanel content = new JPanel( new BorderLayout() ) ;
        content.add( body, BorderLayout.CENTER ) ;
        content.add( new StatusBar( model ), BorderLayout.SOUTH ) ;
        setContentPane( content ) ;
        setJMenuBar( new TutorMenuBar( actions ) ) ;
        arrange() ;

        model.addListener( e -> {
            if( e instanceof TutorEvent.TutorialOpened o ) {
                setTitle( o.entry() == null ? APP_NAME : o.entry().title() + " — " + APP_NAME ) ;
                display.requestFocusInWindow() ;
            }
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
        display.setFocusable( true ) ;
        setDefaultCloseOperation( DO_NOTHING_ON_CLOSE ) ;
        addWindowListener( new WindowAdapter() {
            @Override
            public void windowClosing( WindowEvent e ) {
                requestExit() ;
            }
        } ) ;
        body.addComponentListener( new ComponentAdapter() {
            @Override
            public void componentResized( ComponentEvent e ) {
                applySizes() ;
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

    /** Opens a tutorial at the stage it was last left at. */
    private void open( Entry e ) {
        model.open( e, prefs.node( PREF_STAGES ).getInt( stageKey( e.folder() ), 0 ) ) ;
    }

    /** Preference keys are limited in length, and paths aren't. */
    private static String stageKey( File folder ) {
        return Integer.toHexString( folder.getPath().hashCode() ) ;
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

    @Override public void toggleLibrary()   { if( maximized ) maximized = false ; else showLibrary   = !showLibrary ;   arrange() ; }
    @Override public void togglePaintings() { if( maximized ) maximized = false ; else showPaintings = !showPaintings ; arrange() ; }
    @Override public void toggleMaximized() { maximized = !maximized ; arrange() ; }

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

    private void savePreferences() {
        saveSoon.stop() ;
        prefs.putInt( PREF_LIBRARY_WIDTH, libraryWidth ) ;
        prefs.putDouble( PREF_PAINTINGS, paintingsFraction ) ;
        prefs.putBoolean( PREF_SHOW_LIBRARY, showLibrary ) ;
        prefs.putBoolean( PREF_SHOW_PAINTINGS, showPaintings ) ;
        prefs.putBoolean( PREF_DISPLAY_ONLY, maximized ) ;
        prefs.putDouble( PREF_SPEED, model.getSecondsPerPicture() ) ;
        boolean max = ( getExtendedState() & MAXIMIZED_BOTH ) == MAXIMIZED_BOTH ;
        prefs.putBoolean( PREF_MAXIMIZED, max ) ;
        if( !max ) prefs.put( PREF_BOUNDS, getX() + "," + getY() + "," + getWidth() + "," + getHeight() ) ;
        if( model.getOpen() != null ) {
            prefs.put( PREF_TUTORIAL, model.getOpen().folder().getPath() ) ;
            prefs.node( PREF_STAGES ).putInt( stageKey( model.getOpen().folder() ), model.getStage() ) ;
        }
        Prefs.flush( prefs ) ;
    }

    @Override
    public void showAbout() {
        JOptionPane.showMessageDialog( this, APP_NAME + "\nMake painting tutorials from videos, and study them stage by stage.",
                                       "About " + APP_NAME, JOptionPane.INFORMATION_MESSAGE ) ;
    }

    // ---------------- Layout ----------------

    /** Builds the split panes from the panels that are showing, so that a hidden one leaves no gap. */
    private void arrange() {
        boolean lib = showLibrary && !maximized, pic = showPaintings && !maximized ;
        inner = pic ? new UserSplit( paintings, display, this::rememberSizes ) : null ;
        JComponent right = inner != null ? inner : display ;
        outer = lib ? new UserSplit( library, right, this::rememberSizes ) : null ;
        body.removeAll() ;
        body.add( outer != null ? outer : right, BorderLayout.CENTER ) ;
        body.revalidate() ;
        body.repaint() ;
        actions.get( Id.LIBRARY )  .putValue( Action.SELECTED_KEY, lib ) ;
        actions.get( Id.PAINTINGS ).putValue( Action.SELECTED_KEY, pic ) ;
        actions.showMaximized( maximized ) ;
        applySizes() ;
        saveSoon.restart() ;
    }

    /** Puts the remembered sizes on the splits; the paintings keep their share when the window is resized. */
    private void applySizes() {
        if( body.getWidth() == 0 ) return ;        // not on screen yet; sized once it is
        body.validate() ;
        if( outer != null ) {
            outer.setDividerLocation( Math.min( libraryWidth, Math.max( 140, outer.getWidth() / 3 ) ) ) ;
            outer.validate() ;
        }
        if( inner != null ) {
            inner.setDividerLocation( (int) Math.round( inner.getWidth() * paintingsFraction ) ) ;
            inner.validate() ;
        }
    }

    /** The user dragged a divider: that is how wide the panels are to be from now on. */
    private void rememberSizes() {
        if( outer != null && outer.getWidth() > 0 ) libraryWidth = outer.getDividerLocation() ;
        if( inner != null && inner.getWidth() > 0 ) paintingsFraction = inner.getDividerLocation() / (double) inner.getWidth() ;
        saveSoon.restart() ;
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
