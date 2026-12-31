package com.sandy.arttutor.ui.wizard;

import com.formdev.flatlaf.FlatClientProperties ;
import com.sandy.arttutor.core.TimeCode ;
import com.sandy.arttutor.core.Tutorial.Source ;
import com.sandy.arttutor.create.Draft ;
import com.sandy.arttutor.io.Workspace ;
import com.sandy.arttutor.media.Video ;
import com.sandy.arttutor.media.VideoSite ;
import com.sandy.arttutor.ui.common.LatestTask ;
import com.sandy.arttutor.ui.common.Prefs ;

import javax.swing.BorderFactory ;
import javax.swing.Box ;
import javax.swing.ButtonGroup ;
import javax.swing.JButton ;
import javax.swing.JComponent ;
import javax.swing.JFileChooser ;
import javax.swing.JLabel ;
import javax.swing.JPanel ;
import javax.swing.JRadioButton ;
import javax.swing.JTextField ;
import javax.swing.event.DocumentEvent ;
import javax.swing.event.DocumentListener ;
import javax.swing.filechooser.FileNameExtensionFilter ;
import java.awt.Component ;
import java.awt.FlowLayout ;
import java.awt.GridBagConstraints ;
import java.awt.GridBagLayout ;
import java.awt.Insets ;
import java.io.File ;

/** Step 1: the video's link or a video file already on this computer, the tutorial's title and its folder. */
class LinkStep implements WizardStep {

    private final Wizard     wizard ;
    private final JPanel     page   = new JPanel( new GridBagLayout() ) ;
    private final JTextField link   = new JTextField( 48 ), title = new JTextField( 48 ), folder = new JTextField( 48 ) ;
    private final JButton    lookUp = new JButton( "Look up" ) ;
    private final JTextField file    = new JTextField( 48 ) ;
    private final JButton    choose  = new JButton( "Choose…" ), clear = new JButton( "Clear" ) ;
    private final JRadioButton copy  = new JRadioButton( "Copy it into the tutorial's folder" ), move = new JRadioButton( "Move it there" ) ;
    private final JPanel     how     = new JPanel( new FlowLayout( FlowLayout.LEFT, 0, 0 ) ) ;
    private final JLabel     about   = new JLabel( " " ) ;
    private final LatestTask<Video.Info> looking = new LatestTask<>( false ) ;
    private File             own ;             // the video file chosen; null to download
    private Video.Info       ownInfo ;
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
        file.setEditable( false ) ;
        file.putClientProperty( FlatClientProperties.PLACEHOLDER_TEXT, "Optional: a video you have already downloaded" ) ;
        about.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
        JPanel buttons = new JPanel( new FlowLayout( FlowLayout.LEFT, 0, 0 ) ) ;
        buttons.add( choose ) ;
        buttons.add( Box.createHorizontalStrut( 6 ) ) ;
        buttons.add( clear ) ;
        ButtonGroup g = new ButtonGroup() ;
        g.add( copy ) ;
        g.add( move ) ;
        boolean moveLast = NewTutorialWizard.PREFS.getBoolean( "moveVideo", false ) ;
        copy.setSelected( !moveLast ) ;
        move.setSelected( moveLast ) ;
        how.add( copy ) ;
        how.add( Box.createHorizontalStrut( 16 ) ) ;
        how.add( move ) ;
        how.add( Box.createHorizontalStrut( 16 ) ) ;
        how.add( about ) ;
        row( 2, "Video file", file, buttons ) ;
        row( 3, "", how, null ) ;
        row( 4, "Title", title, null ) ;
        row( 5, "Folder name", folder, null ) ;
        row( 6, "", where, null ) ;
        choose.addActionListener( e -> choose() ) ;
        clear.addActionListener( e -> {
            setFile( null, null ) ;
            wizard.idle( null ) ;
        } ) ;
        setFile( null, null ) ;
        GridBagConstraints fill = new GridBagConstraints() ;
        fill.gridy = 7 ;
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

    private void choose() {
        JFileChooser c = new JFileChooser( Prefs.lastDir( NewTutorialWizard.PREFS, "videoFolder" ) ) ;
        c.setDialogTitle( "Choose a video" ) ;
        c.setFileFilter( new FileNameExtensionFilter( "Videos", "mp4", "m4v", "mkv", "webm", "mov", "avi" ) ) ;
        if( c.showOpenDialog( page ) == JFileChooser.APPROVE_OPTION ) use( c.getSelectedFile() ) ;
    }

    /** Looks into a video file, then takes it in place of a download. */
    void use( File f ) {
        Prefs.rememberDir( NewTutorialWizard.PREFS, "videoFolder", f ) ;
        wizard.busy( "Looking at the video…", -1 ) ;
        looking.start( f, cancelled -> Video.look( f ), i -> {
            setFile( f.getAbsoluteFile(), i ) ;
            String url = VideoSite.linkFromName( f.getName() ) ;
            if( link.getText().isBlank() && url != null ) fill( link, url ) ;
            if( info == null || title.getText().isBlank() ) {
                fill( title, VideoSite.titleFromName( f.getName() ) ) ;
                if( !folderEdited ) fill( folder, Workspace.slug( title.getText() ) ) ;
            }
            wizard.idle( null ) ;
        }, e -> wizard.idle( "That file can't be used. " + e.getMessage() ) ) ;
    }

    private void setFile( File f, Video.Info i ) {
        looking.cancel() ;
        own     = f ;
        ownInfo = i ;
        file.setText( f == null ? "" : f.getPath() ) ;
        about.setText( f == null ? " " : TimeCode.label( Math.floor( i.duration() ) ) + "  ·  " + i.width() + " × " + i.height() + "  ·  " + f.length() / 1_000_000 + " MB" ) ;
        clear.setEnabled( f != null ) ;
        for( Component c : how.getComponents() ) c.setEnabled( f != null ) ;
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
    @Override public String     help()      { return "Paste a YouTube link and look it up, or choose a video file you already have. Then check the title and the folder's name." ; }
    @Override public JComponent component() { return page ; }
    @Override public void       enter()     { link.requestFocusInWindow() ; }

    @Override
    public void cancel() {
        task.cancel() ;
        looking.cancel() ;
    }

    @Override
    public String blocked() {
        String f = folder.getText().trim() ;
        if( info == null && own == null ) return link.getText().isBlank() ? "Paste a link or choose a video file to begin" : "Press Look up" ;
        if( info == null && !link.getText().isBlank() && !isLink() ) return "The link isn't a full one, starting with https://. Correct it, or leave it empty" ;
        if( title.getText().isBlank() ) return "Give the tutorial a title" ;
        if( f.isEmpty() )               return "Give the folder a name" ;
        if( !f.matches( "[A-Za-z0-9][A-Za-z0-9 _.-]*" ) ) return "Use only letters, digits, spaces, dots, dashes and underscores in the folder's name" ;
        if( target().exists() )         return "There is already a folder called " + f ;
        return null ;
    }

    private boolean isLink() {
        try {
            VideoSite.checkLink( link.getText() ) ;
            return true ;
        }
        catch( IllegalArgumentException e ) {
            return false ;
        }
    }

    @Override
    public void next( Runnable proceed ) {
        File f = target() ;
        if( own != null && !own.isFile() ) {
            wizard.idle( own + " is no longer there" ) ;
            return ;
        }
        if( !f.mkdirs() ) {
            wizard.idle( "Could not make the folder " + f ) ;
            return ;
        }
        Draft d = new Draft( f, title.getText().trim(), new Source(
                info != null ? info.url() : link.getText().isBlank() ? null : link.getText().trim(),
                info != null ? info.channel() : null, null, own != null ? ownInfo.duration() : info.duration() ) ) ;
        if( own != null ) {
            d.setImport( own, move.isSelected() ) ;
            NewTutorialWizard.PREFS.putBoolean( "moveVideo", move.isSelected() ) ;
        }
        d.setInterval( NewTutorialWizard.PREFS.getInt( "interval", (int) Draft.DEFAULT_INTERVAL ) ) ;
        wizard.setDraft( d ) ;
        proceed.run() ;
    }
}
