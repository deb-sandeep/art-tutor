package com.sandy.arttutor.ui;

import com.sandy.arttutor.ui.TutorActions.Id ;

import javax.swing.Action ;
import javax.swing.JFrame ;
import javax.swing.SwingUtilities ;
import javax.swing.text.JTextComponent ;
import java.awt.Component ;
import java.awt.KeyboardFocusManager ;
import java.awt.event.ActionEvent ;
import java.awt.event.KeyEvent ;
import java.util.Map ;
import java.util.function.IntPredicate ;

import static java.util.Map.entry ;

/** The player's plain keys, working anywhere in the main window except while typing in a field or using a menu. */
final class PlayerKeys {

    private static final Map<Integer, Id> KEYS = Map.ofEntries(
            entry( KeyEvent.VK_SPACE, Id.PLAY ),  entry( KeyEvent.VK_LEFT, Id.PREVIOUS ), entry( KeyEvent.VK_RIGHT, Id.NEXT ),
            entry( KeyEvent.VK_HOME, Id.FIRST ),  entry( KeyEvent.VK_END, Id.LAST ),      entry( KeyEvent.VK_DOWN, Id.SLOWER ),
            entry( KeyEvent.VK_UP, Id.FASTER ),   entry( KeyEvent.VK_G, Id.GRID ),        entry( KeyEvent.VK_P, Id.PIP ),
            entry( KeyEvent.VK_O, Id.SHOW_ORIGINAL ), entry( KeyEvent.VK_F, Id.SHOW_FINAL ),
            entry( KeyEvent.VK_EQUALS, Id.ZOOM_IN ), entry( KeyEvent.VK_PLUS, Id.ZOOM_IN ), entry( KeyEvent.VK_ADD, Id.ZOOM_IN ),
            entry( KeyEvent.VK_MINUS, Id.ZOOM_OUT ), entry( KeyEvent.VK_SUBTRACT, Id.ZOOM_OUT ), entry( KeyEvent.VK_0, Id.RESET_VIEW ),
            entry( KeyEvent.VK_Z, Id.FOCUS_ZONE ), entry( KeyEvent.VK_B, Id.BOOKMARK ),
            entry( KeyEvent.VK_DELETE, Id.DELETE_STAGE ), entry( KeyEvent.VK_BACK_SPACE, Id.DELETE_STAGE ),
            entry( KeyEvent.VK_V, Id.PLAY_VIDEO ), entry( KeyEvent.VK_L, Id.STACK ),
            entry( KeyEvent.VK_OPEN_BRACKET, Id.FASTER ), entry( KeyEvent.VK_CLOSE_BRACKET, Id.SLOWER ) ) ;

    /** While the frames are in a column, these step through them instead. */
    private static final Map<Integer, Id> UPRIGHT = Map.of( KeyEvent.VK_UP, Id.PREVIOUS, KeyEvent.VK_DOWN, Id.NEXT ) ;

    private PlayerKeys() {}

    /** @param video takes a key first while a video is playing; true if it used it */
    static void install( JFrame frame, TutorActions actions, IntPredicate video ) {
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher( e -> {
            Component c = e.getComponent() ;
            if( e.getID() != KeyEvent.KEY_PRESSED || c instanceof JTextComponent || c == null ) return false ;
            if( SwingUtilities.getWindowAncestor( c ) != frame && c != frame ) return false ;
            boolean plain = !e.isMetaDown() && !e.isControlDown() && !e.isAltDown()
                            && javax.swing.MenuSelectionManager.defaultManager().getSelectedPath().length == 0 ;
            return plain && video.test( e.getKeyCode() ) || press( e, actions ) ;
        } ) ;
    }

    /** @return true if the key was one of ours */
    static boolean press( KeyEvent e, TutorActions actions ) {
        if( e.isMetaDown() || e.isControlDown() || e.isAltDown() ) return false ;
        if( javax.swing.MenuSelectionManager.defaultManager().getSelectedPath().length > 0 ) return false ;
        Id id = actions.isUpright() ? UPRIGHT.getOrDefault( e.getKeyCode(), KEYS.get( e.getKeyCode() ) ) : KEYS.get( e.getKeyCode() ) ;
        if( id == null ) return false ;
        Action a = actions.get( id ) ;
        if( a.isEnabled() ) a.actionPerformed( new ActionEvent( e.getSource(), ActionEvent.ACTION_PERFORMED, id.name() ) ) ;
        return true ;
    }
}
