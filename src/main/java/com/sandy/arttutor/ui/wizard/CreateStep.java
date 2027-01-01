package com.sandy.arttutor.ui.wizard;

import com.sandy.arttutor.create.Draft ;
import com.sandy.arttutor.create.TutorialBuilder ;
import com.sandy.arttutor.ui.common.LatestTask ;

import javax.swing.BorderFactory ;
import javax.swing.Box ;
import javax.swing.BoxLayout ;
import javax.swing.JCheckBox ;
import javax.swing.JComponent ;
import javax.swing.JLabel ;
import javax.swing.JPanel ;
import javax.swing.SwingUtilities ;

/** Step 5: what will be made, and making it. */
class CreateStep implements WizardStep {

    private final Wizard    wizard ;
    private final JPanel    page    = new JPanel() ;
    private final JLabel    summary = new JLabel() ;
    private final JCheckBox keep    = new JCheckBox( "Also keep the uncropped frames, which show the artist's palette" ) ;
    private final LatestTask<Object> task = new LatestTask<>( false ) ;

    CreateStep( Wizard wizard ) {
        this.wizard = wizard ;
        page.setLayout( new BoxLayout( page, BoxLayout.Y_AXIS ) ) ;
        page.setBorder( BorderFactory.createEmptyBorder( 24, 46, 24, 46 ) ) ;
        for( JComponent c : new JComponent[]{ summary, keep } ) {
            c.setAlignmentX( 0 ) ;
            page.add( c ) ;
            page.add( Box.createVerticalStrut( 18 ) ) ;
        }
        keep.addActionListener( e -> {
            wizard.draft().setKeepFullFrames( keep.isSelected() ) ;
            wizard.changed() ;
        } ) ;
    }

    @Override public String     name()      { return "Create" ; }
    @Override public String     help()      { return "Everything is ready. The tutorial opens as soon as it is made." ; }
    @Override public JComponent component() { return page ; }
    @Override public String     blocked()   { return null ; }
    @Override public String     nextLabel() { return "Create tutorial" ; }
    @Override public void       cancel()    { task.cancel() ; }

    @Override
    public void enter() {
        Draft d = wizard.draft() ;
        keep.setSelected( d.keepFullFrames() ) ;
        int n = d.stages().size() ;
        summary.setText( "<html><b>" + d.title().replace( "&", "&amp;" ).replace( "<", "&lt;" ) + "</b><br><br>" + n + ( n == 1 ? " stage" : " stages" ) + ( d.sketch() == null ? "" : " with the sketch" )
                         + ( d.reference() == null ? " and the final painting (no original)<br>" : ", the original and the final painting<br>" ) + d.folder() + "</html>" ) ;
    }

    @Override
    public void next( Runnable proceed ) {
        Draft d = wizard.draft() ;
        wizard.busy( "Making the pictures…", 0 ) ;
        task.start( "build", cancelled -> TutorialBuilder.build( d, p -> SwingUtilities.invokeLater( () -> {
            if( task.isRunning() ) wizard.busy( "Making the pictures…", p ) ;
        } ), cancelled ), t -> wizard.finished(), e -> wizard.idle( "The tutorial could not be made. " + e.getMessage() ) ) ;
    }
}
