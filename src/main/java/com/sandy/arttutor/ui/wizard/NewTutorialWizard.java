package com.sandy.arttutor.ui.wizard;

import com.sandy.arttutor.create.Draft ;
import com.sandy.arttutor.io.DraftFile ;
import com.sandy.arttutor.io.Workspace ;
import com.sandy.arttutor.ui.theme.UiKeys ;

import javax.swing.BorderFactory ;
import javax.swing.Box ;
import javax.swing.BoxLayout ;
import javax.swing.JButton ;
import javax.swing.JDialog ;
import javax.swing.JFrame ;
import javax.swing.JLabel ;
import javax.swing.JOptionPane ;
import javax.swing.JPanel ;
import javax.swing.JProgressBar ;
import java.awt.BorderLayout ;
import java.awt.CardLayout ;
import java.awt.Desktop ;
import java.awt.Dimension ;
import java.awt.Font ;
import java.awt.Rectangle ;
import java.awt.event.WindowAdapter ;
import java.awt.event.WindowEvent ;
import java.io.File ;
import java.io.IOException ;
import java.util.List ;
import java.util.function.Consumer ;
import java.util.prefs.Preferences ;

/**
 * Makes a tutorial from a YouTube video in five steps: the link, the
 * download, picking frames, cropping to the paper, and creating it. Every
 * change is saved in the tutorial's folder as a draft, so the wizard can be
 * closed at any point and carried on later from the tutorial list.
 */
public class NewTutorialWizard extends JDialog implements WizardStep.Wizard {

    static final Preferences PREFS = Preferences.userNodeForPackage( NewTutorialWizard.class ) ;

    private final Workspace      workspace ;
    private final Runnable       onListChanged ;
    private final Consumer<File> onFinished ;
    private final List<WizardStep> steps ;
    private final CardLayout cards = new CardLayout() ;
    private final JPanel     pages = new JPanel( cards ) ;
    private final JLabel     trail = new JLabel(), help = new JLabel(), note = new JLabel() ;
    private final JProgressBar progress = new JProgressBar( 0, 1000 ) ;
    private final JButton    back = new JButton( "Back" ), next = new JButton( "Next" ), discard = new JButton( "Discard…" ) ;

    private Draft   draft ;
    private int     current ;
    private boolean busy ;
    private String  problem ;

    /**
     * @param draftFolder   an unfinished tutorial to carry on with; null to start a new one
     * @param onListChanged called when a tutorial folder was made or removed
     * @param onFinished    takes the finished tutorial's folder
     */
    public NewTutorialWizard( JFrame owner, Workspace workspace, File draftFolder, Runnable onListChanged, Consumer<File> onFinished )
            throws IOException {
        super( owner, "New tutorial", false ) ;
        this.workspace     = workspace ;
        this.onListChanged = onListChanged ;
        this.onFinished    = onFinished ;
        if( draftFolder != null ) draft = DraftFile.read( draftFolder ) ;
        steps = List.of( new LinkStep( this ), new DownloadStep( this ), new FramesStep( this ), new CropStep( this ), new CreateStep( this ) ) ;
        for( WizardStep s : steps ) pages.add( s.component(), s.name() ) ;

        JPanel head = new JPanel( new BorderLayout( 0, 4 ) ) ;
        head.setBorder( BorderFactory.createEmptyBorder( 14, 18, 10, 18 ) ) ;
        help.setFont( help.getFont().deriveFont( Font.PLAIN ) ) ;
        head.add( trail, BorderLayout.NORTH ) ;
        head.add( help, BorderLayout.CENTER ) ;

        JPanel foot = new JPanel() ;
        foot.setLayout( new BoxLayout( foot, BoxLayout.X_AXIS ) ) ;
        foot.setBorder( BorderFactory.createEmptyBorder( 10, 18, 14, 18 ) ) ;
        progress.setMaximumSize( new Dimension( 260, 12 ) ) ;
        progress.setPreferredSize( new Dimension( 260, 12 ) ) ;
        discard.setToolTipText( "Move this unfinished tutorial, with its video, to the Trash" ) ;
        foot.add( discard ) ;
        foot.add( Box.createHorizontalStrut( 14 ) ) ;
        foot.add( progress ) ;
        foot.add( Box.createHorizontalStrut( 10 ) ) ;
        foot.add( note ) ;
        foot.add( Box.createHorizontalGlue() ) ;
        foot.add( Box.createHorizontalStrut( 10 ) ) ;
        foot.add( back ) ;
        foot.add( Box.createHorizontalStrut( 8 ) ) ;
        foot.add( next ) ;
        getRootPane().setDefaultButton( next ) ;

        back.addActionListener( e -> go( current - 1 ) ) ;
        next.addActionListener( e -> steps.get( current ).next( () -> {
            if( current < steps.size() - 1 ) go( current + 1 ) ;
        } ) ) ;
        discard.addActionListener( e -> discard() ) ;

        JPanel content = new JPanel( new BorderLayout() ) ;
        content.add( head, BorderLayout.NORTH ) ;
        content.add( pages, BorderLayout.CENTER ) ;
        content.add( foot, BorderLayout.SOUTH ) ;
        setContentPane( content ) ;

        setDefaultCloseOperation( DO_NOTHING_ON_CLOSE ) ;
        addWindowListener( new WindowAdapter() {
            @Override
            public void windowClosing( WindowEvent e ) {
                requestClose() ;
            }
        } ) ;
        Rectangle screen = owner == null ? new Rectangle( 0, 0, 1440, 900 ) : owner.getGraphicsConfiguration().getBounds() ;
        setSize( Math.min( PREFS.getInt( "width", 1360 ), screen.width - 60 ), Math.min( PREFS.getInt( "height", 860 ), screen.height - 100 ) ) ;
        setMinimumSize( new Dimension( 900, 600 ) ) ;
        setLocationRelativeTo( owner ) ;
        addComponentListener( new java.awt.event.ComponentAdapter() {
            @Override
            public void componentResized( java.awt.event.ComponentEvent e ) {
                PREFS.putInt( "width", getWidth() ) ;
                PREFS.putInt( "height", getHeight() ) ;
            }
        } ) ;
        go( draft == null ? 0 : Math.max( 1, Math.min( steps.size() - 1, draft.step() ) ) ) ;
    }

    /** The folder of the tutorial being made; null before there is one. */
    public File getFolder() {
        return draft == null ? null : draft.folder() ;
    }

    /** Stops any work under way and closes; the draft stays. @return true, always */
    public boolean requestClose() {
        steps.forEach( WizardStep::cancel ) ;
        save() ;
        dispose() ;
        onListChanged.run() ;
        return true ;
    }

    /** For tests: jumps to a step. */
    void go( int step ) {
        steps.get( current ).cancel() ;
        current = step ;
        busy    = false ;
        problem = null ;
        if( draft != null ) {
            draft.setStep( step ) ;
            save() ;
        }
        WizardStep s = steps.get( step ) ;
        cards.show( pages, s.name() ) ;
        help.setText( s.help() ) ;
        StringBuilder b = new StringBuilder( "<html>" ) ;
        for( int i = 0; i < steps.size(); i++ ) {
            String n = ( i + 1 ) + " " + steps.get( i ).name() ;
            b.append( i == step ? "<b>" + n + "</b>" : n ).append( i < steps.size() - 1 ? " &nbsp;›&nbsp; " : "" ) ;
        }
        trail.setText( b.append( "</html>" ).toString() ) ;
        s.enter() ;
        refresh() ;
    }

    WizardStep step() {
        return steps.get( current ) ;
    }

    private void discard() {
        if( draft == null ) return ;
        File f = draft.folder() ;
        int a = JOptionPane.showConfirmDialog( this, "Move the unfinished tutorial “" + draft.title() + "”, with its downloaded video, to the Trash?",
                                               "Discard", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE ) ;
        if( a != JOptionPane.OK_OPTION ) return ;
        steps.forEach( WizardStep::cancel ) ;
        boolean gone ;
        try {
            gone = Desktop.getDesktop().moveToTrash( f ) ;
        }
        catch( UnsupportedOperationException | IllegalArgumentException e ) {
            gone = false ;
        }
        if( !gone ) {
            idle( "Could not move " + f + " to the Trash" ) ;
            return ;
        }
        draft = null ;
        dispose() ;
        onListChanged.run() ;
    }

    /** Next, Back and the note at the bottom follow the step's state. */
    private void refresh() {
        String blocked = steps.get( current ).blocked() ;
        next.setText( steps.get( current ).nextLabel() ) ;
        next.setEnabled( !busy && blocked == null ) ;
        back.setEnabled( !busy && current > ( draft == null ? 0 : 1 ) ) ;
        discard.setVisible( draft != null ) ;
        progress.setVisible( busy && !steps.get( current ).showsProgress() ) ;
        if( busy ) return ;
        String text = problem != null ? problem : blocked ;
        note.setForeground( problem != null ? UiKeys.color( UiKeys.WARNING ) : null ) ;
        note.setText( text == null ? "" : "<html>" + text.replace( "&", "&amp;" ).replace( "<", "&lt;" ).replace( "\n", "<br>" ) + "</html>" ) ;
    }

    private void save() {
        if( draft == null || !draft.folder().isDirectory() ) return ;
        try {
            DraftFile.write( draft ) ;
        }
        catch( IOException e ) {
            problem = "Your work could not be saved: " + e.getMessage() ;
        }
    }

    // ---------------- WizardStep.Wizard ----------------

    @Override public Workspace workspace() { return workspace ; }
    @Override public Draft     draft()     { return draft ; }

    @Override
    public void setDraft( Draft d ) {
        draft = d ;
        save() ;
        onListChanged.run() ;
    }

    @Override
    public void changed() {
        problem = null ;
        save() ;
        refresh() ;
    }

    @Override
    public void busy( String what, double share ) {
        busy    = true ;
        problem = null ;
        progress.setIndeterminate( share < 0 ) ;
        if( share >= 0 ) progress.setValue( (int) ( share * 1000 ) ) ;
        note.setForeground( null ) ;
        note.setText( steps.get( current ).showsProgress() ? "" : what ) ;
        refresh() ;
    }

    @Override
    public void idle( String p ) {
        busy    = false ;
        problem = p ;
        save() ;
        refresh() ;
    }

    @Override
    public void finished() {
        File f = draft.folder() ;
        draft = null ;             // it is a tutorial now: nothing left to save
        dispose() ;
        onFinished.accept( f ) ;
    }
}
