package com.sandy.arttutor.ui;

import com.sandy.arttutor.ui.TutorActions.Id ;

import javax.swing.ButtonGroup ;
import javax.swing.JCheckBoxMenuItem ;
import javax.swing.JMenu ;
import javax.swing.JMenuBar ;
import javax.swing.JRadioButtonMenuItem ;

/** File, View, Play, Help; every item is a shared action from {@link TutorActions}. */
class TutorMenuBar extends JMenuBar {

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
        view.add( new JCheckBoxMenuItem( actions.get( Id.GRID ) ) ) ;
        view.add( new JCheckBoxMenuItem( actions.get( Id.PIP ) ) ) ;
        view.add( actions.get( Id.PIN_DISPLAYED ) ) ;
        view.addSeparator() ;
        for( Id id : new Id[]{ Id.ZOOM_IN, Id.ZOOM_OUT, Id.RESET_VIEW } ) view.add( actions.get( id ) ) ;
        view.add( new JCheckBoxMenuItem( actions.get( Id.PAN ) ) ) ;
        view.add( new JCheckBoxMenuItem( actions.get( Id.FOCUS_ZONE ) ) ) ;
        JMenu play = menu( actions, "Play", Id.PLAY, null, Id.FIRST, Id.PREVIOUS, Id.NEXT, Id.LAST, null, Id.SLOWER, Id.FASTER, null,
                           Id.SHOW_ORIGINAL, Id.SHOW_FINAL, null, Id.PLAY_VIDEO ) ;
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
