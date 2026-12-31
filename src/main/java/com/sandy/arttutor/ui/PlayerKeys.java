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

/** The player's plain keys, working anywhere in the main window except while typing in a field or using a menu. */
final class PlayerKeys {

    private static final Map<Integer, Id> KEYS = Map.of(
            KeyEvent.VK_SPACE, Id.PLAY,     KeyEvent.VK_LEFT, Id.PREVIOUS, KeyEvent.VK_RIGHT, Id.NEXT,
            KeyEvent.VK_HOME,  Id.FIRST,    KeyEvent.VK_END,  Id.LAST,     KeyEvent.VK_DOWN,  Id.SLOWER,
            KeyEvent.VK_UP,    Id.FASTER,   KeyEvent.VK_G,    Id.GRID,     KeyEvent.VK_O,     Id.SHOW_ORIGINAL,
            KeyEvent.VK_F,     Id.SHOW_FINAL ) ;

    private PlayerKeys() {}

    static void install( JFrame frame, TutorActions actions ) {
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher( e -> {
            Component c = e.getComponent() ;
            if( e.getID() != KeyEvent.KEY_PRESSED || c instanceof JTextComponent || c == null ) return false ;
            if( SwingUtilities.getWindowAncestor( c ) != frame && c != frame ) return false ;
            return press( e, actions ) ;
        } ) ;
    }

    /** @return true if the key was one of ours */
    static boolean press( KeyEvent e, TutorActions actions ) {
        if( e.isMetaDown() || e.isControlDown() || e.isAltDown() ) return false ;
        if( javax.swing.MenuSelectionManager.defaultManager().getSelectedPath().length > 0 ) return false ;
        Id id = KEYS.get( e.getKeyCode() ) ;
        if( id == null ) return false ;
        Action a = actions.get( id ) ;
        if( a.isEnabled() ) a.actionPerformed( new ActionEvent( e.getSource(), ActionEvent.ACTION_PERFORMED, id.name() ) ) ;
        return true ;
    }
}
