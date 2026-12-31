package com.sandy.arttutor.ui.library;

import com.formdev.flatlaf.FlatClientProperties ;
import com.sandy.arttutor.io.Extras ;
import com.sandy.arttutor.io.Extras.Extra ;
import com.sandy.arttutor.io.Extras.Kind ;
import com.sandy.arttutor.io.Workspace.Entry ;

import javax.swing.Box ;
import javax.swing.BoxLayout ;
import javax.swing.JCheckBox ;
import javax.swing.JLabel ;
import javax.swing.JOptionPane ;
import javax.swing.JPanel ;
import java.awt.Component ;
import java.awt.Desktop ;
import java.io.File ;
import java.io.IOException ;
import java.util.ArrayList ;
import java.util.List ;

/** Asks which of a tutorial's extra folders to move to the Trash, and moves them. */
public final class FreeSpace {

    private static final String TITLE = "Free up space" ;

    private FreeSpace() {}

    /** @return true if anything was removed */
    public static boolean ask( Component parent, Entry e ) {
        List<Extra> extras ;
        try {
            extras = Extras.of( e ) ;
        }
        catch( IOException x ) {
            JOptionPane.showMessageDialog( parent, "The folder could not be read: " + x.getMessage(), TITLE, JOptionPane.WARNING_MESSAGE ) ;
            return false ;
        }
        if( extras.isEmpty() ) {
            JOptionPane.showMessageDialog( parent, "“" + e.title() + "” has nothing to spare: only the pictures it shows.", TITLE, JOptionPane.INFORMATION_MESSAGE ) ;
            return false ;
        }
        List<JCheckBox> boxes = new ArrayList<>() ;
        JPanel form = form( e, extras, boxes ) ;
        Object[] options = { "Move to Trash", "Cancel" } ;
        int a = JOptionPane.showOptionDialog( parent, form, TITLE, JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE, null, options, options[1] ) ;
        if( a != 0 ) return false ;
        boolean any = false ;
        for( int i = 0; i < extras.size(); i++ ) {
            if( !boxes.get( i ).isSelected() ) continue ;
            try {
                Extras.remove( e, extras.get( i ), FreeSpace::trash ) ;
                any = true ;
            }
            catch( IOException x ) {
                JOptionPane.showMessageDialog( parent, x.getMessage(), TITLE, JOptionPane.WARNING_MESSAGE ) ;
                break ;
            }
        }
        return any ;
    }

    /** The choices, with everything ticked but the video. @param boxes is filled with one box per extra */
    static JPanel form( Entry e, List<Extra> extras, List<JCheckBox> boxes ) {
        JPanel p = new JPanel() ;
        p.setLayout( new BoxLayout( p, BoxLayout.Y_AXIS ) ) ;
        p.add( new JLabel( "Move these parts of “" + e.title() + "” to the Trash?" ) ) ;
        p.add( Box.createVerticalStrut( 12 ) ) ;
        for( Extra x : extras ) {
            JCheckBox b = new JCheckBox( x.kind().title() + "  (" + size( x.bytes() ) + ")", x.kind() != Kind.VIDEO ) ;
            JLabel about = new JLabel( x.kind().about() ) ;
            about.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
            about.setBorder( javax.swing.BorderFactory.createEmptyBorder( 0, 24, 10, 0 ) ) ;
            boxes.add( b ) ;
            p.add( b ) ;
            p.add( about ) ;
        }
        p.add( new JLabel( "The tutorial looks the same without them. The space is free once you empty the Trash." ) ) ;
        for( Component c : p.getComponents() ) if( c instanceof javax.swing.JComponent j ) j.setAlignmentX( 0 ) ;
        return p ;
    }

    static String size( long bytes ) {
        return bytes < 1_000_000 ? Math.max( 1, bytes / 1000 ) + " KB" : bytes < 1_000_000_000 ? bytes / 1_000_000 + " MB"
               : String.format( "%.1f GB", bytes / 1e9 ) ;
    }

    /** Moves a file or folder to the Trash. @return false if it couldn't be */
    public static boolean trash( File f ) {
        try {
            return Desktop.getDesktop().moveToTrash( f ) ;
        }
        catch( UnsupportedOperationException | IllegalArgumentException x ) {
            return false ;
        }
    }
}
