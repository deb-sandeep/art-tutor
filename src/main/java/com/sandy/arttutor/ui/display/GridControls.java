package com.sandy.arttutor.ui.display;

import com.formdev.flatlaf.FlatClientProperties ;

import javax.swing.Box ;
import javax.swing.BoxLayout ;
import javax.swing.Icon ;
import javax.swing.JButton ;
import javax.swing.JColorChooser ;
import javax.swing.JLabel ;
import javax.swing.JPanel ;
import javax.swing.JSpinner ;
import javax.swing.SpinnerNumberModel ;
import java.awt.Color ;
import java.awt.Component ;
import java.awt.Dimension ;
import java.awt.Graphics ;
import java.util.function.Consumer ;

/** The grid's settings, in the display panel's header while the grid shows: line colour and squares across. */
public class GridControls extends JPanel {

    private final Consumer<GridOptions> onChange ;
    private final JSpinner across ;
    private final JButton  color ;
    private GridOptions    options ;
    private boolean        updating ;

    public GridControls( GridOptions current, Consumer<GridOptions> onChange ) {
        this.onChange = onChange ;
        this.options  = current ;
        setLayout( new BoxLayout( this, BoxLayout.X_AXIS ) ) ;
        setOpaque( false ) ;

        color = new JButton( new Swatch() ) ;
        color.setFocusable( false ) ;
        color.setToolTipText( "Choose the colour of the grid lines" ) ;
        color.putClientProperty( FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_TOOLBAR_BUTTON ) ;
        color.addActionListener( e -> {
            Color c = JColorChooser.showDialog( color, "Grid line colour", options.color() ) ;
            if( c != null ) onChange.accept( options.withColor( c ) ) ;
        } ) ;

        across = new JSpinner( new SpinnerNumberModel( current.across(), GridOptions.MIN_ACROSS, GridOptions.MAX_ACROSS, 1 ) ) ;
        across.setToolTipText( "How many squares fit across the picture: more squares, closer lines" ) ;
        across.setMaximumSize( new Dimension( 64, across.getPreferredSize().height ) ) ;
        across.setPreferredSize( new Dimension( 64, across.getPreferredSize().height ) ) ;
        across.addChangeListener( e -> { if( !updating ) this.onChange.accept( options.withAcross( (Integer) across.getValue() ) ) ; } ) ;

        add( color ) ;
        add( Box.createHorizontalStrut( 6 ) ) ;
        add( across ) ;
        add( Box.createHorizontalStrut( 6 ) ) ;
        JLabel l = new JLabel( "squares across" ) ;
        l.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
        add( l ) ;
        show( current ) ;
    }

    /** Brings the controls in step with the options, without echoing them. */
    public void show( GridOptions o ) {
        options  = o ;
        updating = true ;
        across.setValue( o.across() ) ;
        updating = false ;
        color.repaint() ;
        setVisible( o.showing() ) ;
    }

    private final class Swatch implements Icon {
        @Override public int getIconWidth()  { return 22 ; }
        @Override public int getIconHeight() { return 14 ; }

        @Override
        public void paintIcon( Component c, Graphics g, int x, int y ) {
            g.setColor( options.color() ) ;
            g.fillRect( x, y, 22, 14 ) ;
            g.setColor( c.getForeground() ) ;
            g.drawRect( x, y, 21, 13 ) ;
        }
    }
}
