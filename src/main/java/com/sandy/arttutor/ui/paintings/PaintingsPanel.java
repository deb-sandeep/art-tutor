package com.sandy.arttutor.ui.paintings;

import com.formdev.flatlaf.FlatClientProperties ;
import com.sandy.arttutor.model.Pin ;
import com.sandy.arttutor.model.Shown ;
import com.sandy.arttutor.model.TutorModel ;
import com.sandy.arttutor.model.event.TutorEvent ;
import com.sandy.arttutor.ui.common.ImageStore ;
import com.sandy.arttutor.ui.common.PictureView ;
import com.sandy.arttutor.ui.common.SectionPanel ;
import com.sandy.arttutor.ui.theme.UiKeys ;

import javax.swing.JLabel ;
import javax.swing.JPanel ;
import javax.swing.JPopupMenu ;
import java.awt.Dimension ;
import java.awt.Graphics ;
import java.util.EnumMap ;
import java.util.List ;
import java.util.Map ;

/**
 * The original above the final painting. Both grow and shrink with the
 * panel's width, up to what fits its height, so both are always in view.
 * Clicking one shows it in the display panel; clicking again goes back. A
 * tutorial without an original has the final painting alone.
 */
public class PaintingsPanel extends SectionPanel {

    private static final int PAD = 8, CAPTION_GAP = 2, GROUP_GAP = 14 ;

    private final Map<Shown, PictureView> views    = new EnumMap<>( Shown.class ) ;
    private final Map<Shown, JLabel>      captions = new EnumMap<>( Shown.class ) ;

    public PaintingsPanel( TutorModel model, ImageStore store ) {
        super( "Paintings" ) ;
        Stack body = new Stack() ;
        for( Shown s : new Shown[]{ Shown.REFERENCE, Shown.FINAL } ) {
            PictureView v = new PictureView( store ) ;
            v.setOnClick( () -> model.show( s ) ) ;
            v.setToolTipText( "Show in the display panel; click again to go back to the stage. Right-click to open it in a small window." ) ;
            JPopupMenu menu = new JPopupMenu() ;
            menu.add( "Open in a small window" ).addActionListener( e -> model.pin( new Pin( s, 0 ) ) ) ;
            v.setComponentPopupMenu( menu ) ;
            JLabel l = new JLabel( s.title() ) ;
            l.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
            views.put( s, v ) ;
            captions.put( s, l ) ;
            body.add( l ) ;
            body.add( v ) ;
        }
        setBody( body ) ;
        setMinimumSize( new Dimension( 140, 80 ) ) ;
        model.addListener( e -> {
            if( e instanceof TutorEvent.TutorialOpened ) {
                views.forEach( ( s, v ) -> v.setFile( model.picture( s ).map( p -> model.getOpen().file( p ) ).orElse( null ) ) ) ;
                for( Shown s : views.keySet() ) {
                    boolean has = model.getOpen() == null || model.picture( s ).isPresent() ;
                    views.get( s ).setVisible( has ) ;
                    captions.get( s ).setVisible( has ) ;
                }
                body.revalidate() ;
            }
            else if( e instanceof TutorEvent.PictureChanged p ) {
                views.forEach( ( s, v ) -> v.setChosen( s == p.shown() ) ) ;
            }
        } ) ;
    }

    /** Lays the two pictures out at one width, centred top to bottom. */
    private final class Stack extends JPanel {

        Stack() {
            super( null ) ;
        }

        @Override
        protected void paintComponent( Graphics g ) {
            g.setColor( UiKeys.color( UiKeys.EASEL ) ) ;
            g.fillRect( 0, 0, getWidth(), getHeight() ) ;
            for( JLabel l : captions.values() ) l.setForeground( UiKeys.color( UiKeys.EASEL_TEXT ) ) ;
        }

        @Override
        public void doLayout() {
            int frame = 10 ;                                  // the views' own room for their outlines
            int cap = captions.get( Shown.FINAL ).getPreferredSize().height ;
            int w = Math.max( 20, getWidth() - 2 * PAD - frame ) ;
            List<Shown> here = views.keySet().stream().filter( s -> views.get( s ).isVisible() ).toList() ;
            if( here.isEmpty() ) return ;
            double perWidth = 0 ;
            for( Shown s : here ) perWidth += 1 / views.get( s ).aspect() ;
            int around = here.size() * ( cap + CAPTION_GAP + frame ) + ( here.size() - 1 ) * GROUP_GAP ;
            int room = getHeight() - 2 * PAD - around ;
            w = (int) Math.max( 20, Math.min( w, room / perWidth ) ) ;
            int total = (int) ( w * perWidth ) + around ;
            int x = ( getWidth() - w - frame ) / 2, y = Math.max( PAD, ( getHeight() - total ) / 2 ) ;
            for( Shown s : here ) {
                PictureView v = views.get( s ) ;
                int h = (int) Math.round( w / v.aspect() ) + frame ;
                captions.get( s ).setBounds( x + frame / 2, y, w, cap ) ;
                v.setBounds( x, y + cap + CAPTION_GAP, w + frame, h ) ;
                y += cap + CAPTION_GAP + h + GROUP_GAP ;
            }
        }
    }
}
