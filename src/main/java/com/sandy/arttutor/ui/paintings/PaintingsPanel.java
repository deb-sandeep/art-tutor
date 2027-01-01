package com.sandy.arttutor.ui.paintings;

import com.formdev.flatlaf.FlatClientProperties ;
import com.sandy.arttutor.model.Painting ;
import com.sandy.arttutor.model.Painting.Kind ;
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
import javax.swing.JToggleButton ;
import java.awt.Dimension ;
import java.awt.Graphics ;
import java.util.ArrayList ;
import java.util.HashMap ;
import java.util.List ;
import java.util.Map ;

/**
 * The original, the sketch, the final painting and the stages the user has
 * added, one above the other. They grow and shrink with the panel so that all
 * are in view; when there are many, in columns. Clicking one shows it in the
 * display panel; clicking again goes back. The buttons underneath show and
 * hide each.
 */
public class PaintingsPanel extends SectionPanel {

    private static final int PAD = 8, CAPTION_GAP = 2, GROUP_GAP = 14, CHIP_GAP = 5 ;
    private static final int FRAME = 10 ;                      // the views' own room for their outlines

    /** One painting and what shows it. */
    private record Row( Painting painting, PictureView view, JLabel caption, JToggleButton chip ) {}

    private final TutorModel  model ;
    private final ImageStore  store ;
    private final Body        body  = new Body() ;
    private final JLabel      empty = new JLabel( "All are hidden", JLabel.CENTER ) ;
    private List<Row>         rows  = List.of() ;
    private final Map<String, PictureView> views = new HashMap<>() ;       // by key, kept so that they don't flash

    public PaintingsPanel( TutorModel model, ImageStore store ) {
        super( "Paintings" ) ;
        this.model = model ;
        this.store = store ;
        setBody( body ) ;
        setMinimumSize( new Dimension( 140, 80 ) ) ;
        model.addListener( e -> {
            if( e instanceof TutorEvent.TutorialOpened ) {
                views.clear() ;
                fill() ;
            }
            else if( e instanceof TutorEvent.PaintingsChanged ) fill() ;
            else if( e instanceof TutorEvent.PictureChanged )   showChosen() ;
        } ) ;
    }

    private void fill() {
        body.removeAll() ;
        List<Row> l = new ArrayList<>() ;
        for( Painting p : model.getPaintings() ) {
            boolean seen = model.isPaintingVisible( p ) ;
            PictureView v = views.computeIfAbsent( p.key(), k -> new PictureView( store ) ) ;
            v.setOnClick( () -> model.show( p ) ) ;       // again: the stage may have another number now
            v.setToolTipText( "Show in the display panel; click again to go back. Right-click for more." ) ;
            v.setComponentPopupMenu( menu( p ) ) ;
            JLabel c = new JLabel( p.title() ) ;
            c.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
            JToggleButton b = new JToggleButton( p.kind() == Kind.FINAL ? "Final" : p.title(), seen ) ;
            b.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
            b.putClientProperty( FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_ROUND_RECT ) ;
            b.putClientProperty( FlatClientProperties.STYLE, "selectedBackground: $" + UiKeys.CHOSEN + "; selectedForeground: $" + UiKeys.CHOSEN_TEXT ) ;      // filled like the tags
            b.setFocusable( false ) ;
            b.setToolTipText( ( seen ? "Hide " : "Show " ) + name( p ) ) ;
            b.addActionListener( e -> model.setPaintingVisible( p, b.isSelected() ) ) ;
            b.setComponentPopupMenu( menu( p ) ) ;
            l.add( new Row( p, v, c, b ) ) ;
            body.add( b ) ;
            if( !seen ) continue ;
            v.setFile( model.getOpen().file( p.picture() ) ) ;
            body.add( c ) ;
            body.add( v ) ;
        }
        rows = l ;
        if( !l.isEmpty() && seen().isEmpty() ) body.add( empty ) ;
        showChosen() ;
        body.revalidate() ;
        body.repaint() ;
    }

    private static String name( Painting p ) {
        return p.kind() == Kind.ADDED ? "the stage at " + p.title() : "the " + p.title().toLowerCase() ;
    }

    private JPopupMenu menu( Painting p ) {
        JPopupMenu m = new JPopupMenu() ;
        m.add( "Open in a small window" ).addActionListener( e -> model.pin( p.pin() ) ) ;
        boolean seen = model.isPaintingVisible( p ) ;
        m.add( seen ? "Hide" : "Show" ).addActionListener( e -> model.setPaintingVisible( p, !seen ) ) ;
        if( p.kind() == Kind.ADDED )  m.add( "Remove from Paintings" ).addActionListener( e -> model.removePainting( p.stage() ) ) ;
        if( p.kind() == Kind.SKETCH ) m.add( "This isn't the sketch" ).addActionListener( e -> model.setSketch( -1 ) ) ;
        return m ;
    }

    private List<Row> seen() {
        return rows.stream().filter( r -> model.isPaintingVisible( r.painting() ) ).toList() ;
    }

    private void showChosen() {
        for( Row r : rows ) r.view().setChosen( model.isOnDisplay( r.painting() ) ) ;
    }

    /** Lays the pictures out at one width, centred top to bottom, with the buttons underneath. */
    private final class Body extends JPanel {

        Body() {
            super( null ) ;
        }

        @Override
        protected void paintComponent( Graphics g ) {
            g.setColor( UiKeys.color( UiKeys.EASEL ) ) ;
            g.fillRect( 0, 0, getWidth(), getHeight() ) ;
            empty.setForeground( UiKeys.color( UiKeys.EASEL_TEXT ) ) ;
            for( Row r : rows ) r.caption().setForeground( UiKeys.color( UiKeys.EASEL_TEXT ) ) ;
        }

        /** Places the buttons in as many rows as they need. @return where they start */
        private int layChips() {
            List<List<JToggleButton>> lines = new ArrayList<>() ;
            int x = getWidth(), high = 0 ;
            for( Row r : rows ) {
                Dimension d = r.chip().getPreferredSize() ;
                high = Math.max( high, d.height ) ;
                if( x + d.width > getWidth() - PAD ) {
                    lines.add( new ArrayList<>() ) ;
                    x = PAD ;
                }
                lines.get( lines.size() - 1 ).add( r.chip() ) ;
                x += d.width + CHIP_GAP ;
            }
            int top = getHeight() - PAD - lines.size() * ( high + CHIP_GAP ) + CHIP_GAP, y = top ;
            for( List<JToggleButton> line : lines ) {
                int all = line.stream().mapToInt( b -> b.getPreferredSize().width + CHIP_GAP ).sum() - CHIP_GAP ;
                x = Math.max( PAD, ( getWidth() - all ) / 2 ) ;
                for( JToggleButton b : line ) {
                    int w = Math.min( b.getPreferredSize().width, getWidth() - 2 * PAD ) ;
                    b.setBounds( x, y, w, high ) ;
                    x += w + CHIP_GAP ;
                }
                y += high + CHIP_GAP ;
            }
            return top ;
        }

        @Override
        public void doLayout() {
            if( rows.isEmpty() ) return ;
            int bottom = layChips() - PAD ;
            List<Row> here = seen() ;
            empty.setBounds( 0, 0, getWidth(), Math.max( 0, bottom ) ) ;
            if( here.isEmpty() ) return ;
            int cap = here.get( 0 ).caption().getPreferredSize().height, columns = 1, w = 0 ;
            for( int c = 1; c <= ( here.size() < 3 ? 1 : here.size() ); c++ ) {
                int fits = width( here, c, cap, bottom ) ;
                if( fits > w ) {
                    w       = fits ;
                    columns = c ;
                }
            }
            w = Math.max( 20, w ) ;
            int lines = ( here.size() + columns - 1 ) / columns ;
            int total = (int) ( w * tall( here, columns ) ) + around( lines, cap ) ;
            int left = ( getWidth() - columns * ( w + FRAME ) - ( columns - 1 ) * PAD ) / 2, y = Math.max( PAD, ( bottom - total ) / 2 ) ;
            for( int i = 0; i < here.size(); i += columns ) {
                int high = 0 ;
                for( int k = i; k < Math.min( here.size(), i + columns ); k++ ) {
                    Row r = here.get( k ) ;
                    int x = left + ( k - i ) * ( w + FRAME + PAD ), h = (int) Math.round( w / r.view().aspect() ) + FRAME ;
                    r.caption().setBounds( x + FRAME / 2, y, w, cap ) ;
                    r.view().setBounds( x, y + cap + CAPTION_GAP, w + FRAME, h ) ;
                    high = Math.max( high, h ) ;
                }
                y += cap + CAPTION_GAP + high + GROUP_GAP ;
            }
        }

        /** The widest the pictures can be in this many columns. */
        private int width( List<Row> here, int columns, int cap, int bottom ) {
            int across = ( getWidth() - 2 * PAD - ( columns - 1 ) * PAD ) / columns - FRAME ;
            int room = bottom - PAD - around( ( here.size() + columns - 1 ) / columns, cap ) ;
            return (int) Math.min( across, room / tall( here, columns ) ) ;
        }

        /** What isn't picture, top to bottom. */
        private int around( int lines, int cap ) {
            return lines * ( cap + CAPTION_GAP + FRAME ) + ( lines - 1 ) * GROUP_GAP ;
        }

        /** The height of all rows of pictures for each pixel of a picture's width. */
        private double tall( List<Row> here, int columns ) {
            double t = 0 ;
            for( int i = 0; i < here.size(); i += columns ) {
                t += here.subList( i, Math.min( here.size(), i + columns ) ).stream().mapToDouble( r -> 1 / r.view().aspect() ).max().orElse( 0 ) ;
            }
            return t ;
        }
    }
}
