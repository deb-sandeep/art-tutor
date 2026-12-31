package com.sandy.arttutor.ui.wizard;

import com.formdev.flatlaf.FlatClientProperties ;
import com.sandy.arttutor.core.TimeCode ;
import com.sandy.arttutor.core.Tutorial.Source ;
import com.sandy.arttutor.create.Draft ;
import com.sandy.arttutor.io.Workspace ;
import com.sandy.arttutor.media.VideoSite ;
import com.sandy.arttutor.ui.common.LatestTask ;

import javax.swing.BorderFactory ;
import javax.swing.JButton ;
import javax.swing.JComponent ;
import javax.swing.JLabel ;
import javax.swing.JPanel ;
import javax.swing.JTextField ;
import javax.swing.event.DocumentEvent ;
import javax.swing.event.DocumentListener ;
import java.awt.GridBagConstraints ;
import java.awt.GridBagLayout ;
import java.awt.Insets ;
import java.io.File ;

/** Step 1: the video's link, the tutorial's title and its folder. */
class LinkStep implements WizardStep {

    private final Wizard     wizard ;
    private final JPanel     page   = new JPanel( new GridBagLayout() ) ;
    private final JTextField link   = new JTextField( 48 ), title = new JTextField( 48 ), folder = new JTextField( 48 ) ;
    private final JButton    lookUp = new JButton( "Look up" ) ;
    private final JLabel     found  = new JLabel( " " ), where = new JLabel( " " ) ;
    private final LatestTask<VideoSite.Info> task = new LatestTask<>( false ) ;
    private VideoSite.Info   info ;
    private boolean          folderEdited, filling ;

    LinkStep( Wizard wizard ) {
        this.wizard = wizard ;
        page.setBorder( BorderFactory.createEmptyBorder( 20, 40, 20, 40 ) ) ;
        link.putClientProperty( FlatClientProperties.PLACEHOLDER_TEXT, "https://www.youtube.com/watch?v=…" ) ;
        found.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
        where.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
        row( 0, "Video link", link, lookUp ) ;
        row( 1, "", found, null ) ;
        row( 2, "Title", title, null ) ;
        row( 3, "Folder name", folder, null ) ;
        row( 4, "", where, null ) ;
        GridBagConstraints fill = new GridBagConstraints() ;
        fill.gridy = 5 ;
        fill.weighty = 1 ;
        page.add( new JLabel(), fill ) ;

        lookUp.addActionListener( e -> lookUp() ) ;
        link.addActionListener( e -> lookUp() ) ;
        onEdit( link, () -> {
            info = null ;
            task.cancel() ;
            found.setText( " " ) ;
            wizard.idle( null ) ;
        } ) ;
        onEdit( title, () -> {
            if( !folderEdited ) fill( folder, Workspace.slug( title.getText() ) ) ;
            wizard.changed() ;
        } ) ;
        onEdit( folder, () -> { folderEdited = true ; wizard.changed() ; } ) ;
        onEditAlways( folder, () -> where.setText( folder.getText().isBlank() ? " " : "Will be made as " + target() ) ) ;
    }

    private void row( int y, String label, JComponent c, JComponent extra ) {
        GridBagConstraints g = new GridBagConstraints() ;
        g.gridy = y ;
        g.insets = new Insets( 6, 6, 6, 6 ) ;
        g.anchor = GridBagConstraints.LINE_START ;
        page.add( new JLabel( label ), g ) ;
        g.gridx = 1 ;
        g.weightx = 1 ;
        g.fill = GridBagConstraints.HORIZONTAL ;
        page.add( c, g ) ;
        g.gridx = 2 ;
        g.weightx = 0 ;
        page.add( extra == null ? new JLabel() : extra, g ) ;
    }

    private void onEditAlways( JTextField f, Runnable r ) {
        f.getDocument().addDocumentListener( new DocumentListener() {
            @Override public void insertUpdate( DocumentEvent e )  { r.run() ; }
            @Override public void removeUpdate( DocumentEvent e )  { r.run() ; }
            @Override public void changedUpdate( DocumentEvent e ) { r.run() ; }
        } ) ;
    }

    /** Runs when the user edits the field, not when the app fills it in. */
    private void onEdit( JTextField f, Runnable r ) {
        onEditAlways( f, () -> { if( !filling ) r.run() ; } ) ;
    }

    private void fill( JTextField f, String text ) {
        filling = true ;
        f.setText( text ) ;
        filling = false ;
    }

    private void lookUp() {
        try {
            VideoSite.checkLink( link.getText() ) ;
        }
        catch( IllegalArgumentException e ) {
            wizard.idle( e.getMessage() ) ;
            return ;
        }
        String url = link.getText() ;
        wizard.busy( "Looking up the video…", -1 ) ;
        task.start( url, cancelled -> VideoSite.lookUp( url, cancelled ), this::show,
                    e -> wizard.idle( "The video could not be looked up. " + e.getMessage() ) ) ;
    }

    /** Fills the page in from what was found. */
    void show( VideoSite.Info i ) {
        info = i ;
        found.setText( i.title() + "  ·  " + i.channel() + "  ·  " + TimeCode.label( Math.floor( i.duration() ) ) + "  ·  " + i.width() + " × " + i.height() ) ;
        fill( title, i.title() ) ;
        if( !folderEdited ) fill( folder, Workspace.slug( i.title() ) ) ;
        wizard.idle( null ) ;
    }

    private File target() {
        return new File( wizard.workspace().tutorialsDir(), folder.getText().trim() ) ;
    }

    @Override public String     name()      { return "Video" ; }
    @Override public String     help()      { return "Paste a YouTube link and look it up. Then check the title and the folder's name." ; }
    @Override public JComponent component() { return page ; }
    @Override public void       enter()     { link.requestFocusInWindow() ; }
    @Override public void       cancel()    { task.cancel() ; }

    @Override
    public String blocked() {
        String f = folder.getText().trim() ;
        if( info == null )              return link.getText().isBlank() ? "Paste a link to begin" : "Press Look up" ;
        if( title.getText().isBlank() ) return "Give the tutorial a title" ;
        if( f.isEmpty() )               return "Give the folder a name" ;
        if( !f.matches( "[A-Za-z0-9][A-Za-z0-9 _.-]*" ) ) return "Use only letters, digits, spaces, dots, dashes and underscores in the folder's name" ;
        if( target().exists() )         return "There is already a folder called " + f ;
        return null ;
    }

    @Override
    public void next( Runnable proceed ) {
        File f = target() ;
        if( !f.mkdirs() ) {
            wizard.idle( "Could not make the folder " + f ) ;
            return ;
        }
        Draft d = new Draft( f, title.getText().trim(), new Source( info.url(), info.channel(), null, info.duration() ) ) ;
        d.setInterval( NewTutorialWizard.PREFS.getInt( "interval", (int) Draft.DEFAULT_INTERVAL ) ) ;
        wizard.setDraft( d ) ;
        proceed.run() ;
    }
}
