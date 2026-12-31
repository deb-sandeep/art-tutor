package com.sandy.arttutor.ui.display;

import com.sandy.arttutor.core.TimeCode ;
import com.sandy.arttutor.ui.common.Icons ;
import com.sandy.arttutor.ui.common.Icons.Glyph ;

import javax.swing.BorderFactory ;
import javax.swing.Box ;
import javax.swing.BoxLayout ;
import javax.swing.JButton ;
import javax.swing.JComponent ;
import javax.swing.JLabel ;
import javax.swing.JPanel ;
import javax.swing.JSlider ;
import javax.swing.JToggleButton ;
import javax.swing.UIManager ;
import java.awt.BorderLayout ;
import java.awt.Dimension ;

/** The controls under a playing video, in place of the stages' own. */
class VideoBar extends JPanel {

    /** What the controls do. Times are in seconds. */
    interface Control {
        void togglePlay() ;
        void seek( double time ) ;
        void skip( double by ) ;
        void restart() ;
        void setVolume( double v ) ;
        void setPaintingOnly( boolean b ) ;
        void setFollowing( boolean b ) ;
    }

    static final double SKIP = 10 ;
    private static final int STEPS = 10 ;       // slider positions per second

    private final JButton play  = new JButton() ;
    private final JSlider place = new JSlider( 0, 1, 0 ), loud = new JSlider( 0, 100, 100 ) ;
    private final JLabel  time  = new JLabel() ;
    private final JToggleButton only = new JToggleButton( "Painting only" ) ;
    private final JToggleButton follow = new JToggleButton( "Follow stages" ) ;
    private double  duration ;
    private boolean showing ;                   // the slider is following the video, not the user

    VideoBar( Control c, double volume, boolean paintingOnly, boolean following ) {
        setLayout( new BorderLayout( 8, 4 ) ) ;
        setBorder( BorderFactory.createEmptyBorder( 4, 10, 6, 10 ) ) ;
        JButton restart = Icons.iconOnly( new JButton(), Glyph.FIRST ) ;
        restart.setToolTipText( "Back to where it started (Home)" ) ;
        restart.addActionListener( e -> c.restart() ) ;
        play.setFocusable( false ) ;
        play.setToolTipText( "Space" ) ;
        play.addActionListener( e -> c.togglePlay() ) ;
        setPlaying( false ) ;
        Dimension d = new Dimension( 92, play.getPreferredSize().height + 4 ) ;
        play.setPreferredSize( d ) ;
        play.setMaximumSize( d ) ;
        place.setFocusable( false ) ;
        place.addChangeListener( e -> {
            if( showing ) return ;
            if( place.getValueIsAdjusting() ) label( place.getValue() / (double) STEPS ) ;
            else c.seek( place.getValue() / (double) STEPS ) ;
        } ) ;
        loud.setFocusable( false ) ;
        loud.setValue( (int) Math.round( volume * 100 ) ) ;
        loud.setToolTipText( "Volume" ) ;
        loud.setPreferredSize( new Dimension( 80, loud.getPreferredSize().height ) ) ;
        loud.setMaximumSize( loud.getPreferredSize() ) ;
        loud.setMinimumSize( loud.getPreferredSize() ) ;
        loud.addChangeListener( e -> c.setVolume( loud.getValue() / 100.0 ) ) ;
        only.setFocusable( false ) ;
        only.setSelected( paintingOnly ) ;
        only.setToolTipText( "Show the same part of the video as the stages, without the table and palette" ) ;
        only.addActionListener( e -> c.setPaintingOnly( only.isSelected() ) ) ;
        follow.setFocusable( false ) ;
        follow.setSelected( following ) ;
        follow.setToolTipText( "Go to a stage's moment when you choose it. Turn off to leave the video where it is." ) ;
        follow.addActionListener( e -> c.setFollowing( follow.isSelected() ) ) ;
        add( place, BorderLayout.CENTER ) ;
        add( time, BorderLayout.EAST ) ;
        JPanel row = new JPanel() ;
        row.setLayout( new BoxLayout( row, BoxLayout.X_AXIS ) ) ;
        row.add( Box.createHorizontalGlue() ) ;
        for( JComponent x : new JComponent[]{ restart, skip( "−10 s", c, -SKIP ), play, skip( "+10 s", c, SKIP ), only, follow, new JLabel( "Volume" ), loud } ) {
            row.add( x ) ;
            row.add( Box.createHorizontalStrut( x == follow ? 14 : 6 ) ) ;
        }
        row.add( Box.createHorizontalGlue() ) ;
        add( row, BorderLayout.SOUTH ) ;
    }

    private static JButton skip( String text, Control c, double by ) {
        JButton b = new JButton( text ) ;
        b.setFocusable( false ) ;
        b.addActionListener( e -> c.skip( by ) ) ;
        return b ;
    }

    void setDuration( double seconds ) {
        duration = seconds ;
        showing  = true ;
        place.setMaximum( (int) ( seconds * STEPS ) ) ;
        showing  = false ;
        label( 0 ) ;
        Dimension d = new Dimension( time.getFontMetrics( time.getFont() ).stringWidth( "00:00:00 / 00:00:00" ), 20 ) ;
        time.setPreferredSize( d ) ;
        time.setMinimumSize( d ) ;
        time.setMaximumSize( d ) ;
    }

    /** @param b true if the stages are on display at the same time */
    void setBesideStages( boolean b ) {
        follow.setVisible( b ) ;
    }

    void setPaintingOnlyPossible( boolean b ) {
        only.setEnabled( b ) ;
    }

    /** Moves the slider along, unless the user is holding it. */
    void setTime( double t ) {
        if( place.getValueIsAdjusting() ) return ;
        showing = true ;
        place.setValue( (int) ( t * STEPS ) ) ;
        showing = false ;
        label( t ) ;
    }

    private void label( double t ) {
        time.setText( TimeCode.label( Math.floor( t ) ) + " / " + TimeCode.label( Math.floor( duration ) ) ) ;
    }

    void setPlaying( boolean p ) {
        play.setText( p ? "Pause" : "Play" ) ;
        play.setIcon( Icons.of( p ? Glyph.PAUSE : Glyph.PLAY ) ) ;
    }

    static {
        UIManager.put( "Slider.scrollOnTrackClick", false ) ;      // a click on the track goes there, as in any player
    }
}
