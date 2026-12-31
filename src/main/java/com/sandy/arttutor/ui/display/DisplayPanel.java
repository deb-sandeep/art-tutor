package com.sandy.arttutor.ui.display;

import com.sandy.arttutor.core.TimeCode ;
import com.sandy.arttutor.model.Shown ;
import com.sandy.arttutor.model.TutorModel ;
import com.sandy.arttutor.model.event.TutorEvent ;
import com.sandy.arttutor.ui.TutorActions ;
import com.sandy.arttutor.ui.TutorActions.Id ;
import com.sandy.arttutor.ui.common.Icons ;
import com.sandy.arttutor.ui.common.Icons.Glyph ;
import com.sandy.arttutor.ui.common.ImageStore ;
import com.sandy.arttutor.ui.common.PictureView ;
import com.sandy.arttutor.ui.common.SectionPanel ;
import com.sandy.arttutor.ui.theme.UiKeys ;

import javax.swing.BorderFactory ;
import javax.swing.Box ;
import javax.swing.JButton ;
import javax.swing.JLabel ;
import javax.swing.JPanel ;
import javax.swing.JToggleButton ;
import java.awt.BorderLayout ;
import java.awt.Dimension ;
import java.awt.FlowLayout ;
import java.awt.Graphics ;
import java.util.prefs.Preferences ;

/** The picture on display, large, with its grid; the player's controls and the film strip under it. */
public class DisplayPanel extends SectionPanel {

    private static final int AHEAD = 3 ;   // pictures read in advance, so that fast play keeps up

    private final Preferences prefs = Preferences.userNodeForPackage( DisplayPanel.class ) ;
    private final TutorModel   model ;
    private final ImageStore   store ;
    private final PictureView  view ;
    private final GridControls gridControls ;
    private final JLabel       speed = new JLabel() ;
    private GridOptions        grid ;

    public DisplayPanel( TutorModel model, TutorActions actions, ImageStore store ) {
        super( "Display" ) ;
        this.model = model ;
        this.store = store ;
        grid = GridOptions.load( prefs ) ;

        view = new PictureView( store ) ;
        view.setOverlay( ( g, w, h ) -> grid.paint( g, w, h ) ) ;
        view.setMessage( "Choose a tutorial on the left, or make a new one" ) ;

        gridControls = new GridControls( grid, this::setGrid ) ;
        addHeaderControl( gridControls ) ;
        addHeaderControl( Icons.iconOnly( new JToggleButton( actions.get( Id.GRID ) ), Glyph.GRID ) ) ;
        JButton max = Icons.iconOnly( new JButton( actions.get( Id.MAXIMIZE_DISPLAY ) ), Glyph.MAXIMIZE ) ;
        actions.get( Id.MAXIMIZE_DISPLAY ).addPropertyChangeListener( e -> {
            if( "SmallIcon".equals( e.getPropertyName() ) ) max.setIcon( (javax.swing.Icon) e.getNewValue() ) ;
        } ) ;
        addHeaderControl( max ) ;

        JPanel easel = new JPanel( new BorderLayout() ) {
            @Override
            protected void paintComponent( Graphics g ) {
                g.setColor( UiKeys.color( UiKeys.EASEL ) ) ;
                g.fillRect( 0, 0, getWidth(), getHeight() ) ;
            }
        } ;
        easel.setBorder( BorderFactory.createEmptyBorder( 12, 12, 12, 12 ) ) ;
        easel.add( view, BorderLayout.CENTER ) ;
        easel.addMouseListener( new java.awt.event.MouseAdapter() {
            @Override
            public void mousePressed( java.awt.event.MouseEvent e ) {
                requestFocusInWindow() ;          // the player's keys work again after typing in the grid settings
            }
        } ) ;

        JPanel south = new JPanel( new BorderLayout() ) ;
        south.add( transport( actions ), BorderLayout.NORTH ) ;
        south.add( new FilmStrip( model ), BorderLayout.CENTER ) ;

        JPanel body = new JPanel( new BorderLayout() ) ;
        body.add( easel, BorderLayout.CENTER ) ;
        body.add( south, BorderLayout.SOUTH ) ;
        setBody( body ) ;
        setMinimumSize( new Dimension( 420, 300 ) ) ;

        model.addListener( e -> {
            if( e instanceof TutorEvent.PictureChanged ) showPicture() ;
            else if( e instanceof TutorEvent.PlaybackChanged ) showSpeed() ;
        } ) ;
        showSpeed() ;
        actions.get( Id.GRID ).putValue( javax.swing.Action.SELECTED_KEY, grid.showing() ) ;
    }

    private JPanel transport( TutorActions actions ) {
        JPanel p = new JPanel( new FlowLayout( FlowLayout.CENTER, 4, 6 ) ) ;
        p.add( button( actions, Id.FIRST,    Glyph.FIRST ) ) ;
        p.add( button( actions, Id.PREVIOUS, Glyph.PREVIOUS ) ) ;
        JButton play = new JButton( actions.get( Id.PLAY ) ) ;
        play.setFocusable( false ) ;
        play.setPreferredSize( new Dimension( 96, play.getPreferredSize().height + 4 ) ) ;
        p.add( play ) ;
        p.add( button( actions, Id.NEXT, Glyph.NEXT ) ) ;
        p.add( button( actions, Id.LAST, Glyph.LAST ) ) ;
        p.add( Box.createHorizontalStrut( 18 ) ) ;
        p.add( button( actions, Id.SLOWER, Glyph.SLOWER ) ) ;
        speed.setHorizontalAlignment( JLabel.CENTER ) ;
        speed.setPreferredSize( new Dimension( 116, speed.getFontMetrics( speed.getFont() ).getHeight() ) ) ;
        p.add( speed ) ;
        p.add( button( actions, Id.FASTER, Glyph.FASTER ) ) ;
        return p ;
    }

    private static JButton button( TutorActions actions, Id id, Glyph g ) {
        return Icons.iconOnly( new JButton( actions.get( id ) ), g ) ;
    }

    public GridOptions getGrid() {
        return grid ;
    }

    public void setGrid( GridOptions g ) {
        grid = g ;
        grid.save( prefs ) ;
        gridControls.show( g ) ;
        view.repaint() ;
    }

    private void showPicture() {
        if( model.getOpen() == null ) {
            setSubtitle( "" ) ;
            view.setMessage( "Choose a tutorial on the left, or make a new one" ) ;
            return ;
        }
        view.setFile( model.displayedFile().orElse( null ) ) ;
        int i = model.getStage(), n = model.getStages().size() ;
        setSubtitle( model.getShown() == Shown.STAGE
                     ? "Stage " + ( i + 1 ) + " of " + n + " · " + TimeCode.label( model.getStages().get( i ).time() ) + " in the video"
                     : model.getShown().title() ) ;
        for( int k = 1; k <= AHEAD && i + k < n; k++ ) store.prepare( model.getOpen().file( model.getStages().get( i + k ) ) ) ;
    }

    private void showSpeed() {
        double s = model.getSecondsPerPicture() ;
        speed.setText( ( s == Math.rint( s ) ? String.valueOf( (int) s ) : String.valueOf( s ) ) + " s per picture" ) ;
    }
}
