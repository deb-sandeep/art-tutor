package com.sandy.arttutor.ui.display;

import com.sandy.arttutor.model.TutorModel ;
import com.sandy.arttutor.model.TutorModel.Block ;
import com.sandy.arttutor.model.event.TutorEvent ;
import com.sandy.arttutor.ui.common.Icons ;
import com.sandy.arttutor.ui.common.Icons.Glyph ;

import javax.swing.BorderFactory ;
import javax.swing.JButton ;
import javax.swing.JCheckBoxMenuItem ;
import javax.swing.JComponent ;
import javax.swing.JMenu ;
import javax.swing.JMenuItem ;
import javax.swing.JOptionPane ;
import javax.swing.JPanel ;
import javax.swing.JPopupMenu ;
import javax.swing.JRadioButtonMenuItem ;
import java.awt.BorderLayout ;
import java.awt.FlowLayout ;
import java.util.List ;

/** The groups of stages: the button that says which is listed, and the menus to choose, fill, rename and delete them. */
final class GroupMenus {

    private final TutorModel model ;
    private final FilmStrip  strip ;
    private final JButton    button = new JButton() ;
    private final JButton    collapse = Icons.iconOnly( new JButton(), Glyph.COLLAPSE_ALL ), expand = Icons.iconOnly( new JButton(), Glyph.EXPAND_ALL ) ;
    private final JPanel     row = new JPanel( new BorderLayout() ) ;

    GroupMenus( TutorModel model, FilmStrip strip ) {
        this.model = model ;
        this.strip = strip ;
        button.setFocusable( false ) ;
        button.setToolTipText( "<html>Choose which groups of stages to list, or rename and delete groups.<br>"
                               + "To make one, select stages with ⇧-click or ⌘-click, then right-click them.</html>" ) ;
        button.addActionListener( e -> menu().show( button, 0, button.getHeight() ) ) ;
        collapse.setToolTipText( "Collapse all groups" ) ;
        expand.setToolTipText( "Expand all groups" ) ;
        collapse.addActionListener( e -> model.setAllCollapsed( true ) ) ;
        expand.addActionListener( e -> model.setAllCollapsed( false ) ) ;
        JPanel both = new JPanel( new FlowLayout( FlowLayout.RIGHT, 0, 0 ) ) ;
        both.add( collapse ) ;
        both.add( expand ) ;
        row.setBorder( BorderFactory.createEmptyBorder( 2, 4, 2, 4 ) ) ;
        row.add( button, BorderLayout.WEST ) ;
        row.add( both, BorderLayout.EAST ) ;
        strip.setOnSelection( this::showText ) ;
        model.addListener( e -> {
            if( e instanceof TutorEvent.TutorialOpened || e instanceof TutorEvent.GroupsChanged || e instanceof TutorEvent.BookmarksChanged ) showText() ;
        } ) ;
        showText() ;
    }

    /** What goes above the thumbnails. */
    JComponent row() {
        return row ;
    }

    private void showText() {
        int n = strip.getSelection().size() ;
        List<String> shown = model.getShownGroups().stream().map( GroupMenus::title ).toList() ;
        String names = String.join( ", ", shown ) ;
        button.setText( ( n > 1 ? n + " selected" : shown.isEmpty() ? "All stages" : shown.size() == 1 || names.length() <= 20 ? names : shown.size() + " groups" ) + "  ▾" ) ;
        button.setEnabled( model.getOpen() != null ) ;
        List<Block> blocks = model.getBlocks() ;
        boolean sections = !blocks.isEmpty() ;
        collapse.setVisible( sections ) ;
        expand.setVisible( sections ) ;
        collapse.setEnabled( blocks.stream().anyMatch( b -> !model.isCollapsed( b ) ) ) ;
        expand.setEnabled( blocks.stream().anyMatch( model::isCollapsed ) ) ;
    }

    static String title( String group ) {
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
        JRadioButtonMenuItem every = new JRadioButtonMenuItem( "All stages  (" + model.getStages().size() + ")", model.getShownGroups().isEmpty() ) ;
        every.addActionListener( e -> model.showGroups( List.of() ) ) ;
        m.add( every ) ;
        for( String g : groups ) show( m, g, every ) ;
        if( !groups.isEmpty() ) show( m, "", every ) ;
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

    /** For a group's divider. */
    JPopupMenu dividerMenu( Block block ) {
        String group = block.group() ;
        JPopupMenu m = new JPopupMenu() ;
        boolean closed = model.isCollapsed( block ) ;
        if( !group.isEmpty() ) m.add( "Rename" ).addActionListener( e -> strip.editName( block ) ) ;
        m.add( closed ? "Expand" : "Collapse" ).addActionListener( e -> model.setCollapsed( block, !closed ) ) ;
        m.add( "Collapse all" ).addActionListener( e -> model.setAllCollapsed( true ) ) ;
        m.add( "Expand all" ).addActionListener( e -> model.setAllCollapsed( false ) ) ;
        m.addSeparator() ;
        m.add( "List only this group" ).addActionListener( e -> model.showGroups( List.of( group ) ) ) ;
        m.add( "Select the stages under it" ).addActionListener( e -> {
            model.setCollapsed( block, false ) ;       // to see what is selected
            strip.select( block.stages() ) ;
        } ) ;
        if( group.isEmpty() ) return m ;
        m.addSeparator() ;
        m.add( "Delete group…" ).addActionListener( e -> delete( group ) ) ;
        return m ;
    }

    /** A group to tick. The menu stays open, to tick several. */
    private void show( JPopupMenu m, String group, JRadioButtonMenuItem every ) {
        int size = model.groupSize( group ) ;
        JCheckBoxMenuItem i = new JCheckBoxMenuItem( title( group ) + "  (" + size + ")", model.getShownGroups().contains( group ) ) ;
        i.putClientProperty( "CheckBoxMenuItem.doNotCloseOnMouseClick", true ) ;
        i.setEnabled( size > 0 ) ;
        i.addActionListener( e -> {
            model.setGroupShown( group, i.isSelected() ) ;
            every.setSelected( model.getShownGroups().isEmpty() ) ;
        } ) ;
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
        strip.stay( () -> model.moveToGroup( stages, group ) ) ;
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
