package com.sandy.arttutor.ui;

import com.sandy.arttutor.ui.TutorActions.Id ;

import javax.swing.ButtonGroup ;
import javax.swing.JCheckBoxMenuItem ;
import javax.swing.JMenu ;
import javax.swing.JMenuBar ;
import javax.swing.JRadioButtonMenuItem ;

/** File, View, Play, Help; every item is a shared action from {@link TutorActions}. */
class TutorMenuBar extends JMenuBar {

    private static final int BOOKMARKS_AT = 10 ;     // in the Play menu, after the speed

    TutorMenuBar( TutorActions actions ) {
        JMenu file = menu( actions, "File", Id.NEW_TUTORIAL, null, Id.OPEN_WORKSPACE, Id.OPEN_TUTORIAL, Id.REFRESH, null,
                           Id.REVEAL, Id.FREE_SPACE, null, Id.EXIT ) ;
        JMenu view = new JMenu( "View" ) ;
        JMenu theme = new JMenu( "Theme" ) ;
        ButtonGroup g = new ButtonGroup() ;
        for( Id id : new Id[]{ Id.THEME_LIGHT, Id.THEME_DARK } ) {
            JRadioButtonMenuItem i = new JRadioButtonMenuItem( actions.get( id ) ) ;
            g.add( i ) ;
            theme.add( i ) ;
        }
        view.add( theme ) ;
        view.addSeparator() ;
        view.add( new JCheckBoxMenuItem( actions.get( Id.LIBRARY ) ) ) ;
        view.add( new JCheckBoxMenuItem( actions.get( Id.PAINTINGS ) ) ) ;
        view.add( new JCheckBoxMenuItem( actions.get( Id.DISPLAY ) ) ) ;
        view.addSeparator() ;
        view.add( actions.get( Id.MAXIMIZE_DISPLAY ) ) ;
        view.add( actions.get( Id.SHOW_ALL ) ) ;
        view.addSeparator() ;
        view.add( new JCheckBoxMenuItem( actions.get( Id.TOOLBAR ) ) ) ;
        JMenu frames = new JMenu( "Frames" ) ;
        for( Id id : new Id[]{ Id.FRAMES_RIGHT, Id.FRAMES_BOTTOM, Id.FRAMES_LEFT, Id.FRAMES_TOP } ) frames.add( new JRadioButtonMenuItem( actions.get( id ) ) ) ;
        view.add( frames ) ;
        view.add( new JCheckBoxMenuItem( actions.get( Id.GRID ) ) ) ;
        view.add( new JCheckBoxMenuItem( actions.get( Id.STACK ) ) ) ;
        view.add( new JCheckBoxMenuItem( actions.get( Id.PIP ) ) ) ;
        view.add( actions.get( Id.PIN_DISPLAYED ) ) ;
        view.addSeparator() ;
        for( Id id : new Id[]{ Id.ZOOM_IN, Id.ZOOM_OUT, Id.RESET_VIEW } ) view.add( actions.get( id ) ) ;
        view.add( new JCheckBoxMenuItem( actions.get( Id.PAN ) ) ) ;
        view.add( new JCheckBoxMenuItem( actions.get( Id.FOCUS_ZONE ) ) ) ;
        JMenu play = menu( actions, "Play", Id.PLAY, null, Id.FIRST, Id.PREVIOUS, Id.NEXT, Id.LAST, null, Id.FASTER, Id.SLOWER, null,
                           Id.SHOW_ORIGINAL, Id.SHOW_FINAL, null, Id.PLAY_VIDEO ) ;
        play.insert( new JCheckBoxMenuItem( actions.get( Id.BOOKMARK ) ), BOOKMARKS_AT ) ;
        play.insert( new JCheckBoxMenuItem( actions.get( Id.BOOKMARKS_ONLY ) ), BOOKMARKS_AT + 1 ) ;
        play.insert( new JCheckBoxMenuItem( actions.get( Id.BOOKMARKS_HIDDEN ) ), BOOKMARKS_AT + 2 ) ;
        play.insert( actions.get( Id.FIND_DUPLICATES ), BOOKMARKS_AT + 3 ) ;
        play.insert( actions.get( Id.DELETE_BOOKMARKED ), BOOKMARKS_AT + 4 ) ;
        play.insert( actions.get( Id.DELETE_STAGE ), BOOKMARKS_AT + 5 ) ;
        play.insertSeparator( BOOKMARKS_AT + 6 ) ;
        for( Id id : new Id[]{ Id.VIDEO_DISPLAY, Id.VIDEO_SMALL, Id.VIDEO_WINDOW } ) play.add( new JRadioButtonMenuItem( actions.get( id ) ) ) ;
        add( file ) ;
        add( view ) ;
        add( play ) ;
        add( menu( actions, "Help", Id.ABOUT ) ) ;
    }

    private static JMenu menu( TutorActions actions, String name, Id... ids ) {
        JMenu m = new JMenu( name ) ;
        for( Id id : ids ) {
            if( id == null ) m.addSeparator() ;
            else m.add( actions.get( id ) ) ;
        }
        return m ;
    }
}
