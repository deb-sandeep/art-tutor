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
import java.awt.FlowLayout ;
import java.awt.GridLayout ;
import java.awt.event.ComponentAdapter ;
import java.awt.event.ComponentEvent ;

/** The controls under a playing video, in place of the stages' own. */
class VideoBar extends JPanel {

    /** What the controls do. Times are in seconds. */
    interface Control {
        void togglePlay() ;
        void seek( double time ) ;
        void skip( double by ) ;
        void restart() ;
        void nextFrame() ;
        void setVolume( double v ) ;
        void changeSpeed( int steps ) ;
        void setPaintingOnly( boolean b ) ;
        void setFollowing( boolean b ) ;
        void setStopping( boolean b ) ;
        void setLeading( boolean b ) ;
    }

    static final double SKIP = 10 ;
    private static final int STEPS = 10 ;       // slider positions per second

    private final JButton play  = new JButton() ;
    private final JSlider place = new JSlider( 0, 1, 0 ), loud = new JSlider( 0, 100, 100 ) ;
    private final JLabel  time  = new JLabel(), speed = new JLabel( "1×", JLabel.CENTER ) ;
    private final JToggleButton only = new JToggleButton( "Painting only" ) ;
    private final JToggleButton follow = new JToggleButton( "Follow stages" ), stop = new JToggleButton( "Stop at frames" ),
            lead = new JToggleButton( "Move display image with video" ) ;
    private final JPanel keys     = new JPanel( new FlowLayout( FlowLayout.CENTER, 6, 1 ) ),
                         switches = new JPanel( new FlowLayout( FlowLayout.CENTER, 6, 1 ) ),
                         rows     = new JPanel( new FlowLayout( FlowLayout.CENTER, 8, 0 ) ) ;
    private double  duration ;
    private boolean showing ;                   // the slider is following the video, not the user

    VideoBar( Control c, double volume, boolean paintingOnly, boolean following, boolean stopping, boolean leading ) {
        setLayout( new BorderLayout( 8, 4 ) ) ;
        setBorder( BorderFactory.createEmptyBorder( 4, 10, 6, 10 ) ) ;
        JButton restart = Icons.iconOnly( new JButton(), Glyph.FIRST ) ;
        restart.setToolTipText( "Back to where it started (Home)" ) ;
        restart.addActionListener( e -> c.restart() ) ;
        JButton next = Icons.iconOnly( new JButton(), Glyph.NEXT_FRAME ) ;
        next.setToolTipText( "Jump to the next frame in the list (N)" ) ;
        next.addActionListener( e -> c.nextFrame() ) ;
        stop.setFocusable( false ) ;
        stop.setSelected( stopping ) ;
        stop.setToolTipText( "Pause each time the video reaches the next frame in the list; Play goes on to the one after" ) ;
        stop.addActionListener( e -> c.setStopping( stop.isSelected() ) ) ;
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
        lead.setFocusable( false ) ;
        lead.setSelected( leading ) ;
        lead.setToolTipText( "Each time the video reaches a frame, select it and show it in the display" ) ;
        lead.addActionListener( e -> c.setLeading( lead.isSelected() ) ) ;
        add( place, BorderLayout.CENTER ) ;
        JPanel right = new JPanel() ;
        right.setLayout( new BoxLayout( right, BoxLayout.X_AXIS ) ) ;
        JButton slower = Icons.iconOnly( new JButton(), Glyph.MINUS ), faster = Icons.iconOnly( new JButton(), Glyph.PLUS ) ;
        slower.setToolTipText( "Slower (Down arrow)" ) ;
        slower.addActionListener( e -> c.changeSpeed( -1 ) ) ;
        faster.setToolTipText( "Faster (Up arrow)" ) ;
        faster.addActionListener( e -> c.changeSpeed( 1 ) ) ;
        Dimension s = new Dimension( speed.getFontMetrics( speed.getFont() ).stringWidth( "0.00×" ) + 4, 20 ) ;
        speed.setPreferredSize( s ) ;
        speed.setMinimumSize( s ) ;
        speed.setMaximumSize( s ) ;
        speed.setToolTipText( "Speed" ) ;
        for( JComponent x : new JComponent[]{ time, slower, speed, faster, new JLabel( "Volume" ), loud } ) {
            right.add( x ) ;
            right.add( Box.createHorizontalStrut( 6 ) ) ;
        }
        add( right, BorderLayout.EAST ) ;
        for( JComponent x : new JComponent[]{ restart, skip( "−10 s", c, -SKIP ), play, skip( "+10 s", c, SKIP ), next } ) keys.add( x ) ;
        for( JComponent x : new JComponent[]{ stop, only, follow, lead } ) switches.add( x ) ;
        rows.add( keys ) ;
        rows.add( switches ) ;
        add( rows, BorderLayout.SOUTH ) ;
        addComponentListener( new ComponentAdapter() {
            @Override
            public void componentResized( ComponentEvent e ) {
                fit() ;
            }
        } ) ;
    }

    /** The buttons and the switches share a row if there is room, else they have one each. */
    private void fit() {
        boolean two = keys.getPreferredSize().width + switches.getPreferredSize().width + 40 > getWidth() ;
        if( two == rows.getLayout() instanceof GridLayout ) return ;
        rows.setLayout( two ? new GridLayout( 2, 1 ) : new FlowLayout( FlowLayout.CENTER, 8, 0 ) ) ;
        revalidate() ;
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

    void setSpeed( double s ) {
        speed.setText( ( s == Math.rint( s ) ? String.valueOf( (int) s ) : String.valueOf( s ) ) + "×" ) ;
    }

    /** @param b true if the stages are on display at the same time */
    void setBesideStages( boolean b ) {
        follow.setVisible( b ) ;
        fit() ;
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
