package com.sandy.arttutor.ui.common;

import javax.swing.JComponent ;
import javax.swing.JSplitPane ;
import javax.swing.SwingUtilities ;
import javax.swing.plaf.basic.BasicSplitPaneUI ;
import java.awt.event.MouseAdapter ;
import java.awt.event.MouseEvent ;

/**
 * Two panels with a divider, that says when the user has dragged the divider,
 * and only then. The divider also moves by itself, whenever the split is
 * laid out; taking those positions for the user's choice would lose it.
 */
public class UserSplit extends JSplitPane {

    private Runnable onDragged ;

    public UserSplit( JComponent left, JComponent right, Runnable onDragged ) {
        this( HORIZONTAL_SPLIT, left, right, onDragged ) ;
    }

    /** @param orientation HORIZONTAL_SPLIT for side by side, VERTICAL_SPLIT for one above the other */
    public UserSplit( int orientation, JComponent first, JComponent second, Runnable onDragged ) {
        super( orientation, true, first, second ) ;
        this.onDragged = onDragged ;
        setBorder( null ) ;
        setDividerSize( 8 ) ;
    }

    @Override
    public void updateUI() {
        super.updateUI() ;          // makes a new divider
        if( getUI() instanceof BasicSplitPaneUI ui ) {
            ui.getDivider().addMouseListener( new MouseAdapter() {
                @Override
                public void mouseReleased( MouseEvent e ) {
                    SwingUtilities.invokeLater( onDragged ) ;      // once the divider has settled
                }
            } ) ;
        }
    }
}
