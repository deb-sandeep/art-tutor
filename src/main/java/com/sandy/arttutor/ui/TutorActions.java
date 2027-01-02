package com.sandy.arttutor.ui;

import com.sandy.arttutor.model.Listing ;
import com.sandy.arttutor.model.Pin ;
import com.sandy.arttutor.model.Shown ;
import com.sandy.arttutor.model.TutorModel ;
import com.sandy.arttutor.ui.common.Icons ;
import com.sandy.arttutor.ui.display.FramesPlace ;
import com.sandy.arttutor.ui.display.VideoPlace ;
import com.sandy.arttutor.ui.common.Icons.Glyph ;
import com.sandy.arttutor.ui.theme.ThemeManager ;
import com.sandy.arttutor.ui.theme.ThemeManager.Theme ;

import javax.swing.AbstractAction ;
import javax.swing.Action ;
import javax.swing.KeyStroke ;
import java.awt.Toolkit ;
import java.awt.GraphicsEnvironment ;
import java.awt.event.ActionEvent ;
import java.awt.event.InputEvent ;
import java.awt.event.KeyEvent ;
import java.util.EnumMap ;
import java.util.List ;
import java.util.Map ;

/**
 * Every user command as one shared Action, so that its menu item and button
 * are always in step. The player's plain keys (Space, arrows, G …) are not
 * accelerators, which would also fire while typing a number: see
 * {@link PlayerKeys}. They are named in the descriptions instead.
 */
public final class TutorActions {

    public enum Id {
        NEW_TUTORIAL, OPEN_WORKSPACE, OPEN_TUTORIAL, REFRESH, REVEAL, FREE_SPACE, EXIT,
        THEME_LIGHT, THEME_DARK, LIBRARY, PAINTINGS, DISPLAY, MAXIMIZE_DISPLAY, SHOW_ALL, TOOLBAR, FRAMES_RIGHT, FRAMES_BOTTOM, FRAMES_LEFT, FRAMES_TOP, GRID, STACK, PIP, PIN_DISPLAYED,
        ZOOM_IN, ZOOM_OUT, RESET_VIEW, PAN, FOCUS_ZONE,
        PLAY, FIRST, PREVIOUS, NEXT, LAST, SLOWER, FASTER, BOOKMARK, BOOKMARKS_ONLY, BOOKMARKS_HIDDEN, FIND_DUPLICATES, DELETE_BOOKMARKED, DELETE_STAGE, SHOW_ORIGINAL, SHOW_FINAL, PLAY_VIDEO, VIDEO_DISPLAY, VIDEO_SMALL, VIDEO_WINDOW,
        ABOUT
    }

    /** What the actions need from the main window. */
    public interface Host {
        void newTutorial() ;
        void openWorkspace() ;
        void openTutorialFolder() ;
        void reveal() ;
        void freeSpace() ;
        void togglePane( Panes.Pane p ) ;
        void toggleMaximized() ;
        void showAllPanes() ;
        void toggleToolbar() ;
        void placeFrames( FramesPlace p ) ;
        void deleteStages( List<Integer> stages ) ;
        void findDuplicates() ;
        void toggleGrid() ;
        void toggleStack() ;
        void zoom( int steps ) ;
        void resetView() ;
        void togglePan() ;
        void toggleZone() ;
        void toggleVideo() ;
        void placeVideo( VideoPlace p ) ;
        void requestExit() ;
        void showAbout() ;
    }

    private static final int MENU  = GraphicsEnvironment.isHeadless() ? InputEvent.META_DOWN_MASK
                                                                      : Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx() ;
    private static final int SHIFT = InputEvent.SHIFT_DOWN_MASK ;

    private final Map<Id, Action> actions = new EnumMap<>( Id.class ) ;
    private final TutorModel      model ;
    private boolean               upright ;         // the frames are in a column

    public TutorActions( TutorModel model, ThemeManager themes, Host host ) {
        this.model = model ;
        define( Id.NEW_TUTORIAL,   "New tutorial…",          key( KeyEvent.VK_N, MENU ),         host::newTutorial, "Make a tutorial from a YouTube video" ) ;
        define( Id.OPEN_WORKSPACE, "Open workspace…",        key( KeyEvent.VK_O, MENU | SHIFT ), host::openWorkspace, "Choose the folder that holds your tutorials folder" ) ;
        define( Id.OPEN_TUTORIAL,  "Open tutorial folder…",  key( KeyEvent.VK_O, MENU ),         host::openTutorialFolder, "Open one tutorial, wherever it is" ) ;
        define( Id.REFRESH,        "Refresh list",           key( KeyEvent.VK_R, MENU ),         model::refresh, "Look at the workspace's folders again" ) ;
        define( Id.REVEAL,         "Show in Finder",         null,                               host::reveal, "Show the open tutorial's folder" ) ;
        define( Id.FREE_SPACE,     "Free up space…",         null,                               host::freeSpace, "Move the open tutorial's archive, uncropped frames or video to the Trash" ) ;
        define( Id.EXIT,           "Exit",                   key( KeyEvent.VK_Q, MENU ),         host::requestExit, null ) ;

        define( Id.THEME_LIGHT, "Light", null, () -> themes.setTheme( Theme.LIGHT ), null ) ;
        define( Id.THEME_DARK,  "Dark",  null, () -> themes.setTheme( Theme.DARK ), null ) ;
        followTheme( themes.getTheme() ) ;
        themes.addListener( this::followTheme ) ;
        define( Id.LIBRARY,          "Tutorials",        key( KeyEvent.VK_1, MENU ), () -> host.togglePane( Panes.Pane.LIBRARY ), "Show or hide the list of tutorials" ) ;
        define( Id.PAINTINGS,        "Paintings",        key( KeyEvent.VK_2, MENU ), () -> host.togglePane( Panes.Pane.PAINTINGS ), "Show or hide the original and final painting" ) ;
        define( Id.DISPLAY,          "Display",          key( KeyEvent.VK_3, MENU ), () -> host.togglePane( Panes.Pane.DISPLAY ), "Show or hide the large picture and its controls" ) ;
        define( Id.SHOW_ALL,         "Restore all panes", key( KeyEvent.VK_0, MENU | SHIFT ), host::showAllPanes, "Open every pane that is hidden, minimised or covered" ) ;
        define( Id.MAXIMIZE_DISPLAY, "Maximise display", key( KeyEvent.VK_ENTER, MENU | SHIFT ), host::toggleMaximized, null ) ;
        define( Id.TOOLBAR,          "Display toolbar",  null, host::toggleToolbar, "Show or hide the row of buttons above the picture" ) ;
        define( Id.FRAMES_RIGHT,     "Frames on the right",  null, () -> host.placeFrames( FramesPlace.RIGHT ),  "In a column" ) ;
        define( Id.FRAMES_BOTTOM,    "Frames at the bottom", null, () -> host.placeFrames( FramesPlace.BOTTOM ), "In a row" ) ;
        define( Id.FRAMES_LEFT,      "Frames on the left",   null, () -> host.placeFrames( FramesPlace.LEFT ),   "In a column" ) ;
        define( Id.FRAMES_TOP,       "Frames at the top",    null, () -> host.placeFrames( FramesPlace.TOP ),    "In a row" ) ;
        define( Id.GRID,             "Grid",             null, host::toggleGrid, "Show or hide the grid (G)" ) ;

        define( Id.STACK,            "Layer stack",      null, host::toggleStack, "See the paint added at each stage as panes of glass, one behind the other (L)" ) ;
        define( Id.ZOOM_IN,          "Zoom in",          key( KeyEvent.VK_EQUALS, MENU ), () -> host.zoom( 1 ),  "Also +, or scroll with ⌘ held" ) ;
        define( Id.ZOOM_OUT,         "Zoom out",         key( KeyEvent.VK_MINUS, MENU ),  () -> host.zoom( -1 ), "Also −, or scroll with ⌘ held" ) ;
        define( Id.RESET_VIEW,       "Reset view",       key( KeyEvent.VK_0, MENU ),      host::resetView,        "Show the whole picture again (0)" ) ;
        define( Id.PAN,              "Pan",              null, host::togglePan, "When zoomed in, drag or scroll to move the picture. Turn off to hold it still." ) ;
        define( Id.FOCUS_ZONE,       "Focus zone",       null, host::toggleZone,
                "Drag over a part of the picture to see only that part of every picture; again for the whole (Z)" ) ;
        define( Id.PIP,              "Picture in picture", null, () -> model.setPinShowing( !model.isPinShowing() ),
                "Show or hide the small windows with pictures to compare with (P)" ) ;
        define( Id.PIN_DISPLAYED,    "Open this picture in a small window", null, () -> model.pin( new Pin( model.getShown(),
                model.getShown() == Shown.STAGE ? model.getStage() : 0 ) ), "Another small window, with the picture on display" ) ;

        define( Id.PLAY,     "Play",             null, model::togglePlay, "Space" ) ;
        define( Id.FIRST,    "Rewind to start",  null, model::first,      "Home" ) ;
        define( Id.PREVIOUS, "Previous stage",   null, model::previous,   "Left arrow" ) ;
        define( Id.NEXT,     "Next stage",       null, model::next,       "Right arrow" ) ;
        define( Id.LAST,     "Go to end",        null, model::last,       "End" ) ;
        define( Id.SLOWER,   "Slower",           null, model::slower,     "More time for each picture (Down arrow)" ) ;
        define( Id.FASTER,   "Faster",           null, model::faster,     "Less time for each picture (Up arrow)" ) ;
        define( Id.BOOKMARK, "Bookmark this stage", null, () -> model.toggleBookmark( model.getStage() ), "Set or remove a bookmark on the current stage (B)" ) ;
        define( Id.BOOKMARKS_ONLY, "Only bookmarks", null, () -> list( Listing.ONLY_BOOKMARKS ),
                "List, step through and play only the bookmarked stages" ) ;
        define( Id.BOOKMARKS_HIDDEN, "Hide bookmarks", null, () -> list( Listing.WITHOUT_BOOKMARKS ),
                "Leave the bookmarked stages out of the list, and of play" ) ;
        define( Id.FIND_DUPLICATES, "Bookmark duplicates…", null, host::findDuplicates, "Find stages that look the same and bookmark all but one of each" ) ;
        define( Id.DELETE_BOOKMARKED, "Delete bookmarked stages…", null, () -> host.deleteStages( model.getBookmarksInGroup() ), "Those in the group that is listed, or all. Asks first." ) ;
        define( Id.DELETE_STAGE, "Delete this stage…", null, () -> host.deleteStages( List.of( model.getStage() ) ), "Asks first (Delete)" ) ;
        define( Id.SHOW_ORIGINAL, "Show original",       null, () -> model.show( Shown.REFERENCE ), "O; again to go back to the stage" ) ;
        define( Id.SHOW_FINAL,    "Show final painting", null, () -> model.show( Shown.FINAL ),     "F; again to go back to the stage" ) ;
        define( Id.PLAY_VIDEO, "Play video from here", null, host::toggleVideo, "Play the video from the moment of the picture on display; again to go back (V)" ) ;
        define( Id.VIDEO_DISPLAY, "Video in the display",      null, () -> host.placeVideo( VideoPlace.DISPLAY ), "In place of the picture" ) ;
        define( Id.VIDEO_SMALL,   "Video in a small window",   null, () -> host.placeVideo( VideoPlace.SMALL ),   "Over the display, beside the stages" ) ;
        define( Id.VIDEO_WINDOW,  "Video in its own window",   null, () -> host.placeVideo( VideoPlace.WINDOW ),  "To put on another screen" ) ;
        define( Id.ABOUT, "About Art Tutor", null, host::showAbout, null ) ;

        icon( Id.NEW_TUTORIAL, Glyph.NEW_FILE ) ;      icon( Id.OPEN_WORKSPACE, Glyph.OPEN_FOLDER ) ;
        icon( Id.THEME_LIGHT,  Glyph.SUN ) ;           icon( Id.THEME_DARK, Glyph.MOON ) ;
        icon( Id.FIRST,        Glyph.FIRST ) ;         icon( Id.LAST, Glyph.LAST ) ;
        icon( Id.PREVIOUS,     Glyph.PREVIOUS ) ;      icon( Id.NEXT, Glyph.NEXT ) ;
        icon( Id.SLOWER,       Glyph.PLUS ) ;          icon( Id.FASTER, Glyph.MINUS ) ;      // of the seconds
        icon( Id.SHOW_ORIGINAL, Glyph.REFERENCE ) ;    icon( Id.SHOW_FINAL, Glyph.FINAL ) ;
        follow() ;
        model.addListener( e -> follow() ) ;
    }

    public Action get( Id id ) {
        return actions.get( id ) ;
    }

    /** Brings the View menu in step with the panes. */
    void follow( Panes panes ) {
        get( Id.LIBRARY )  .putValue( Action.SELECTED_KEY, panes.isSeen( Panes.Pane.LIBRARY ) ) ;
        get( Id.PAINTINGS ).putValue( Action.SELECTED_KEY, panes.isSeen( Panes.Pane.PAINTINGS ) ) ;
        get( Id.DISPLAY )  .putValue( Action.SELECTED_KEY, panes.isSeen( Panes.Pane.DISPLAY ) ) ;
        boolean max = panes.isMaximized( Panes.Pane.DISPLAY ) ;
        Action a = get( Id.MAXIMIZE_DISPLAY ) ;
        a.putValue( Action.NAME, max ? "Restore display" : "Maximise display" ) ;
        a.putValue( Action.SMALL_ICON, Icons.of( max ? Glyph.RESTORE : Glyph.MAXIMIZE ) ) ;
    }

    /** Lists the stages this way, or all again if they are already. */
    private void list( Listing l ) {
        model.setListing( model.getListing() == l ? Listing.ALL : l ) ;
        follow() ;                                // the buttons change even if the list couldn't
    }

    private void follow() {
        boolean open = model.getOpen() != null ;
        Action play = get( Id.PLAY ) ;
        play.putValue( Action.NAME, model.isPlaying() ? "Pause" : "Play" ) ;
        play.putValue( Action.SMALL_ICON, Icons.of( model.isPlaying() ? Glyph.PAUSE : Glyph.PLAY ) ) ;
        play.setEnabled( model.canPlay() ) ;
        get( Id.BOOKMARK ).setEnabled( open && model.getShown() == Shown.STAGE ) ;
        get( Id.BOOKMARK ).putValue( Action.SELECTED_KEY, model.isBookmarked( model.getStage() ) ) ;
        get( Id.FIND_DUPLICATES ).setEnabled( model.getStages().size() > 1 ) ;
        boolean marked = !model.getBookmarksInGroup().isEmpty() ;
        for( Id id : new Id[]{ Id.BOOKMARKS_ONLY, Id.BOOKMARKS_HIDDEN, Id.DELETE_BOOKMARKED } ) get( id ).setEnabled( marked ) ;
        get( Id.BOOKMARKS_ONLY )  .putValue( Action.SELECTED_KEY, model.getListing() == Listing.ONLY_BOOKMARKS ) ;
        get( Id.BOOKMARKS_HIDDEN ).putValue( Action.SELECTED_KEY, model.getListing() == Listing.WITHOUT_BOOKMARKS ) ;
        get( Id.DELETE_STAGE ).setEnabled( model.getShown() == Shown.STAGE && model.getStages().size() > 1 ) ;
        get( Id.FIRST )   .setEnabled( model.canGoBack() ) ;
        get( Id.PREVIOUS ).setEnabled( model.canGoBack() ) ;
        get( Id.NEXT )    .setEnabled( model.canGoForward() ) ;
        get( Id.LAST )    .setEnabled( model.canGoForward() ) ;
        get( Id.SLOWER )  .setEnabled( model.canSlow() ) ;
        get( Id.FASTER )  .setEnabled( model.canSpeed() ) ;
        get( Id.REVEAL )  .setEnabled( open ) ;
        get( Id.FREE_SPACE )  .setEnabled( open ) ;
        get( Id.PIN_DISPLAYED ).setEnabled( open ) ;
        get( Id.STACK ).setEnabled( model.getStages().size() > 1 ) ;
        get( Id.PIP ).setEnabled( open ) ;
        boolean video = model.videoFile().isPresent() ;
        for( Id id : new Id[]{ Id.PLAY_VIDEO, Id.VIDEO_DISPLAY, Id.VIDEO_SMALL, Id.VIDEO_WINDOW } ) get( id ).setEnabled( video ) ;
        get( Id.FOCUS_ZONE ).setEnabled( open ) ;
        get( Id.PIP ).putValue( Action.SELECTED_KEY, model.isPinShowing() ) ;
        get( Id.SHOW_ORIGINAL ).setEnabled( model.picture( Shown.REFERENCE ).isPresent() ) ;
        get( Id.SHOW_FINAL )   .setEnabled( model.picture( Shown.FINAL ).isPresent() ) ;
    }

    private void followTheme( Theme t ) {
        get( Id.THEME_LIGHT ).putValue( Action.SELECTED_KEY, t == Theme.LIGHT ) ;
        get( Id.THEME_DARK ) .putValue( Action.SELECTED_KEY, t == Theme.DARK ) ;
    }

    private void icon( Id id, Glyph g ) {
        Icons.withIcon( get( id ), g ) ;
    }

    /** Turns the buttons, and the arrow keys, for stepping through the frames the way the frames run: up and down, or left and right. */
    public void setUpright( boolean b ) {
        upright = b ;
        icon( Id.FIRST,    b ? Glyph.FIRST_UP    : Glyph.FIRST ) ;
        icon( Id.PREVIOUS, b ? Glyph.PREVIOUS_UP : Glyph.PREVIOUS ) ;
        icon( Id.NEXT,     b ? Glyph.NEXT_DOWN   : Glyph.NEXT ) ;
        icon( Id.LAST,     b ? Glyph.LAST_DOWN   : Glyph.LAST ) ;
        describe( Id.PREVIOUS, b ? "Up or left arrow" : "Left arrow" ) ;
        describe( Id.NEXT,     b ? "Down or right arrow" : "Right arrow" ) ;
        describe( Id.SLOWER,   "More time for each picture (" + ( b ? "]" : "] or down arrow" ) + ")" ) ;
        describe( Id.FASTER,   "Less time for each picture (" + ( b ? "[" : "[ or up arrow" ) + ")" ) ;
    }

    boolean isUpright() {
        return upright ;
    }

    private void describe( Id id, String s ) {
        get( id ).putValue( Action.SHORT_DESCRIPTION, s ) ;
    }

    private void define( Id id, String name, KeyStroke accel, Runnable body, String description ) {
        Action a = new AbstractAction( name ) {
            @Override
            public void actionPerformed( ActionEvent e ) {
                body.run() ;
            }
        } ;
        if( accel != null )       a.putValue( Action.ACCELERATOR_KEY, accel ) ;
        if( description != null ) a.putValue( Action.SHORT_DESCRIPTION, description ) ;
        actions.put( id, a ) ;
    }

    private static KeyStroke key( int code, int modifiers ) {
        return KeyStroke.getKeyStroke( code, modifiers ) ;
    }
}
