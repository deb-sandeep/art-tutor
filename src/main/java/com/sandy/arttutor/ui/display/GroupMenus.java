package com.sandy.arttutor.ui.display;

import com.sandy.arttutor.model.TutorModel ;
import com.sandy.arttutor.model.event.TutorEvent ;

import javax.swing.JButton ;
import javax.swing.JComponent ;
import javax.swing.JMenu ;
import javax.swing.JMenuItem ;
import javax.swing.JOptionPane ;
import javax.swing.JPopupMenu ;
import javax.swing.JRadioButtonMenuItem ;
import java.util.List ;

/** The groups of stages: the button that says which is listed, and the menus to choose, fill, rename and delete them. */
final class GroupMenus {

    private final TutorModel model ;
    private final FilmStrip  strip ;
    private final JButton    button = new JButton() ;

    GroupMenus( TutorModel model, FilmStrip strip ) {
        this.model = model ;
        this.strip = strip ;
        button.setFocusable( false ) ;
        button.setToolTipText( "<html>Choose which group of stages to list, or rename and delete groups.<br>"
                               + "To make one, select stages with ⇧-click or ⌘-click, then right-click them.</html>" ) ;
        button.addActionListener( e -> menu().show( button, 0, button.getHeight() ) ) ;
        strip.setOnSelection( this::showText ) ;
        model.addListener( e -> {
            if( e instanceof TutorEvent.TutorialOpened || e instanceof TutorEvent.GroupsChanged || e instanceof TutorEvent.BookmarksChanged ) showText() ;
        } ) ;
        showText() ;
    }

    JComponent button() {
        return button ;
    }

    private void showText() {
        int n = strip.getSelection().size() ;
        String g = model.getShownGroup() ;
        button.setText( ( n > 1 ? n + " selected" : g == null ? "All stages" : title( g ) ) + "  ▾" ) ;
        button.setEnabled( model.getOpen() != null ) ;
    }

    private static String title( String group ) {
        return group.isEmpty() ? "Not in a group" : group ;
    }

    JPopupMenu menu() {
        JPopupMenu m = new JPopupMenu() ;
        List<Integer> chosen = strip.getSelection() ;
        if( chosen.size() > 1 ) {
            m.add( moveTo( chosen ) ) ;
            m.add( "Clear the selection" ).addActionListener( e -> strip.clearSelection() ) ;
            m.addSeparator() ;
        }
        List<String> groups = model.getGroups() ;
        show( m, "All stages", null, model.getStages().size() ) ;
        for( String g : groups ) show( m, g, g, model.groupSize( g ) ) ;
        if( !groups.isEmpty() ) show( m, title( "" ), "", model.groupSize( "" ) ) ;
        m.addSeparator() ;
        m.add( "Select all shown" ).addActionListener( e -> strip.selectAll() ) ;
        if( groups.isEmpty() ) return m ;
        JMenu rename = new JMenu( "Rename" ), delete = new JMenu( "Delete" ) ;
        for( String g : groups ) {
            rename.add( g + "…" ).addActionListener( e -> rename( g ) ) ;
            delete.add( g + "…" ).addActionListener( e -> delete( g ) ) ;
        }
        m.add( rename ) ;
        m.add( delete ) ;
        return m ;
    }

    private void show( JPopupMenu m, String title, String group, int size ) {
        JRadioButtonMenuItem i = new JRadioButtonMenuItem( title + "  (" + size + ")", java.util.Objects.equals( group, model.getShownGroup() ) ) ;
        i.setEnabled( size > 0 ) ;
        i.addActionListener( e -> model.showGroup( group ) ) ;
        m.add( i ) ;
    }

    /** The menu that puts these stages in a group. */
    JMenu moveTo( List<Integer> stages ) {
        JMenu m = new JMenu( stages.size() == 1 ? "Move to group" : "Move " + stages.size() + " stages to group" ) ;
        for( String g : model.getGroups() ) {
            JMenuItem i = m.add( g ) ;
            i.setEnabled( stages.stream().anyMatch( s -> !g.equals( model.groupOf( s ) ) ) ) ;
            i.addActionListener( e -> move( stages, g ) ) ;
        }
        if( m.getItemCount() > 0 ) m.addSeparator() ;
        m.add( "New group…" ).addActionListener( e -> {
            String s = ask( "Name of the new group:", "" ) ;
            if( s != null ) move( stages, s ) ;
        } ) ;
        if( stages.stream().anyMatch( s -> model.groupOf( s ) != null ) ) m.add( "No group" ).addActionListener( e -> move( stages, null ) ) ;
        return m ;
    }

    private void move( List<Integer> stages, String group ) {
        strip.clearSelection() ;
        model.moveToGroup( stages, group ) ;
    }

    private void rename( String group ) {
        String s = ask( "New name for “" + group + "”:", group ) ;
        if( s != null && !model.renameGroup( group, s ) ) {
            JOptionPane.showMessageDialog( button, "There is already a group called “" + s + "”.", "Rename group", JOptionPane.INFORMATION_MESSAGE ) ;
        }
    }

    private void delete( String group ) {
        int n = model.groupSize( group ) ;
        Object[] options = { "Delete group", "Cancel" } ;
        int a = n == 0 ? 0 : JOptionPane.showOptionDialog( button, "Delete the group “" + group + "”?\n" + ( n == 1 ? "Its stage stays" : "Its " + n + " stages stay" )
                + " in the tutorial, in no group.", "Delete group", JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE, null, options, options[1] ) ;
        if( a == 0 ) model.deleteGroup( group ) ;
    }

    /** @return null if cancelled or left empty */
    private String ask( String question, String now ) {
        Object s = JOptionPane.showInputDialog( button, question, "Groups", JOptionPane.PLAIN_MESSAGE, null, null, now ) ;
        return s == null || s.toString().isBlank() ? null : s.toString().strip() ;
    }
}
