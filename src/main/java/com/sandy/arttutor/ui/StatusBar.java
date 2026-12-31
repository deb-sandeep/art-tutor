package com.sandy.arttutor.ui;

import com.formdev.flatlaf.FlatClientProperties ;
import com.sandy.arttutor.model.TutorModel ;
import com.sandy.arttutor.model.event.TutorEvent ;

import javax.swing.BorderFactory ;
import javax.swing.JLabel ;
import javax.swing.JPanel ;
import javax.swing.UIManager ;
import java.awt.BorderLayout ;
import java.awt.FlowLayout ;

/** Bottom strip: the workspace and how many tutorials it has; on the right, where the open one came from. */
class StatusBar extends JPanel {

    private final JLabel workspace = small(), source = small() ;

    StatusBar( TutorModel model ) {
        super( new BorderLayout() ) ;
        JPanel left  = new JPanel( new FlowLayout( FlowLayout.LEFT,  14, 3 ) ) ;
        JPanel right = new JPanel( new FlowLayout( FlowLayout.RIGHT, 14, 3 ) ) ;
        left.setOpaque( false ) ;
        right.setOpaque( false ) ;
        left.add( workspace ) ;
        right.add( source ) ;
        add( left, BorderLayout.WEST ) ;
        add( right, BorderLayout.EAST ) ;
        workspace.setText( "No workspace open" ) ;
        model.addListener( e -> {
            if( e instanceof TutorEvent.WorkspaceChanged w && model.getWorkspace() != null ) {
                int n = w.tutorials().size() ;
                workspace.setText( model.getWorkspace().root() + "   ·   " + n + ( n == 1 ? " tutorial" : " tutorials" ) ) ;
            }
            else if( e instanceof TutorEvent.TutorialOpened o ) {
                var s = o.entry() == null ? null : o.entry().tutorial().source() ;
                source.setText( s == null || s.channel() == null || s.channel().isBlank() ? "" : "From " + s.channel() ) ;
                source.setToolTipText( s == null ? null : s.url() ) ;
            }
        } ) ;
    }

    @Override
    public void updateUI() {
        super.updateUI() ;
        setBorder( BorderFactory.createMatteBorder( 1, 0, 0, 0, UIManager.getColor( "Component.borderColor" ) ) ) ;
    }

    private static JLabel small() {
        JLabel l = new JLabel() ;
        l.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
        return l ;
    }
}
