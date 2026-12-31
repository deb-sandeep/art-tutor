package com.sandy.arttutor.ui.display;

import com.sandy.arttutor.core.TimeCode ;
import com.sandy.arttutor.core.Tutorial.Picture ;
import com.sandy.arttutor.model.Pin ;
import com.sandy.arttutor.model.Shown ;
import com.sandy.arttutor.model.TutorModel ;
import com.sandy.arttutor.model.event.TutorEvent ;
import com.sandy.arttutor.ui.common.ImageStore ;
import com.sandy.arttutor.ui.theme.UiKeys ;

import javax.swing.DefaultListModel ;
import javax.swing.JComponent ;
import javax.swing.JList ;
import javax.swing.JMenuItem ;
import javax.swing.JPopupMenu ;
import javax.swing.JScrollPane ;
import javax.swing.ListCellRenderer ;
import javax.swing.ListSelectionModel ;
import javax.swing.ScrollPaneConstants ;
import javax.swing.SwingUtilities ;
import java.awt.Component ;
import java.awt.Dimension ;
import java.awt.FontMetrics ;
import java.awt.Graphics ;
import java.awt.Graphics2D ;
import java.awt.Point ;
import java.awt.Rectangle ;
import java.awt.RenderingHints ;
import java.awt.event.ComponentAdapter ;
import java.awt.event.ComponentEvent ;
import java.awt.event.MouseAdapter ;
import java.awt.event.MouseEvent ;
import java.awt.image.BufferedImage ;

/**
 * Every stage as a thumbnail with its time in the video, sliding to keep the
 * current one in the middle. The thumbnails are as large as its height allows.
 */
public class FilmStrip extends JScrollPane {

    static final int MIN_HEIGHT = 78, DEFAULT_HEIGHT = 118 ;

    private static final int    PAD_X = 12, PAD_Y = 28 ;       // round a thumbnail in its cell; its time goes underneath
    private static final double SHAPE = 1.7 ;                  // a thumbnail's width over its height

    private int w = 128, h = 76 ;                              // the thumbnails' size now

    private final DefaultListModel<Picture> pictures = new DefaultListModel<>() ;
    private final JList<Picture>            list     = new JList<>( pictures ) ;
    private final ImageStore                thumbs   = new ImageStore( 640, 250 ) ;
    private final TutorModel                model ;

    /** @param onPlayVideo called to play the video from the stage on display */
    public FilmStrip( TutorModel model, Runnable onPlayVideo ) {
        super( ScrollPaneConstants.VERTICAL_SCROLLBAR_NEVER, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_ALWAYS ) ;
        this.model = model ;
        list.setLayoutOrientation( JList.HORIZONTAL_WRAP ) ;
        list.setVisibleRowCount( 1 ) ;
        list.setSelectionMode( ListSelectionModel.SINGLE_SELECTION ) ;
        list.setFocusable( false ) ;
        list.setCellRenderer( new Cell() ) ;
        list.addMouseListener( new MouseAdapter() {
            @Override
            public void mousePressed( MouseEvent e ) {
                if( e.isPopupTrigger() || e.getButton() != MouseEvent.BUTTON1 ) return ;
                int i = list.locationToIndex( e.getPoint() ) ;
                if( i >= 0 && list.getCellBounds( i, i ).contains( e.getPoint() ) ) model.showStage( i ) ;
            }
        } ) ;
        setViewportView( list ) ;
        setBorder( javax.swing.BorderFactory.createEmptyBorder() ) ;
        list.setComponentPopupMenu( menu( onPlayVideo ) ) ;
        setPreferredSize( new Dimension( 300, DEFAULT_HEIGHT ) ) ;
        setMinimumSize( new Dimension( 100, MIN_HEIGHT ) ) ;
        getViewport().addComponentListener( new ComponentAdapter() {
            @Override
            public void componentResized( ComponentEvent e ) {
                fit() ;
            }
        } ) ;
        fit() ;

        model.addListener( e -> {
            if( e instanceof TutorEvent.TutorialOpened ) {
                pictures.clear() ;
                model.getStages().forEach( pictures::addElement ) ;
            }
            else if( e instanceof TutorEvent.PictureChanged p ) {
                if( p.shown() == Shown.STAGE && p.stage() < pictures.size() ) {
                    list.setSelectedIndex( p.stage() ) ;
                    centre( p.stage() ) ;
                }
                else list.clearSelection() ;
            }
        } ) ;
    }

    /** Makes the thumbnails as large as the strip's height allows. */
    private void fit() {
        int room = getViewport().getHeight() > 0 ? getViewport().getHeight() : DEFAULT_HEIGHT - 14 ;
        h = Math.max( 24, room - PAD_Y ) ;
        w = (int) Math.round( h * SHAPE ) ;
        SwingUtilities.invokeLater( () -> centre( model.getStage() ) ) ;     // once the list has its new width
        if( list.getFixedCellHeight() == h + PAD_Y ) return ;
        list.setFixedCellWidth( w + PAD_X ) ;
        list.setFixedCellHeight( h + PAD_Y ) ;
        getHorizontalScrollBar().setUnitIncrement( w / 2 ) ;
    }

    private JPopupMenu menu( Runnable onPlayVideo ) {
        int[] at = { -1 } ;
        JMenuItem video = new JMenuItem( "Play video from here" ) ;
        JPopupMenu m = new JPopupMenu() {
            @Override
            public void show( Component c, int x, int y ) {
                video.setEnabled( model.videoFile().isPresent() ) ;
                at[0] = list.locationToIndex( new Point( x, y ) ) ;
                if( at[0] >= 0 && list.getCellBounds( at[0], at[0] ).contains( x, y ) ) super.show( c, x, y ) ;
            }
        } ;
        m.add( "Show in picture-in-picture" ).addActionListener( e -> model.pin( new Pin( Shown.STAGE, at[0] ) ) ) ;
        video.addActionListener( e -> {
            model.showStage( at[0] ) ;
            onPlayVideo.run() ;
        } ) ;
        m.add( video ) ;
        return m ;
    }

    private void centre( int i ) {
        Rectangle r = list.getCellBounds( i, i ) ;
        if( r == null ) return ;
        int extra = Math.max( 0, getViewport().getWidth() - r.width ) / 2 ;
        list.scrollRectToVisible( new Rectangle( r.x - extra, r.y, r.width + 2 * extra, r.height ) ) ;
    }

    private final class Cell extends JComponent implements ListCellRenderer<Picture> {
        private Picture picture ;
        private boolean selected ;

        @Override
        public Component getListCellRendererComponent( JList<? extends Picture> l, Picture p, int index, boolean sel, boolean focus ) {
            picture  = p ;
            selected = sel ;
            setFont( l.getFont().deriveFont( l.getFont().getSize2D() - 1 ) ) ;
            return this ;
        }

        @Override
        protected void paintComponent( Graphics g0 ) {
            Graphics2D g = (Graphics2D) g0 ;
            g.setRenderingHint( RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON ) ;
            g.setRenderingHint( RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR ) ;
            if( selected ) {
                g.setColor( UiKeys.color( UiKeys.CHOSEN ) ) ;
                g.fillRoundRect( 2, 2, w + PAD_X - 4, h + PAD_Y - 4, 8, 8 ) ;
            }
            ImageStore.Loaded t = model.getOpen() == null ? null : thumbs.get( model.getOpen().file( picture ), list::repaint ) ;
            if( t != null && t.image() != null ) {
                BufferedImage i = t.image() ;
                double s = Math.min( w / (double) i.getWidth(), h / (double) i.getHeight() ) ;
                int iw = (int) Math.round( i.getWidth() * s ), ih = (int) Math.round( i.getHeight() * s ) ;
                g.drawImage( i, ( w + PAD_X - iw ) / 2, 6 + ( h - ih ) / 2, iw, ih, null ) ;
            }
            g.setColor( selected ? UiKeys.color( UiKeys.CHOSEN_TEXT ) : list.getForeground() ) ;
            String s = t != null && t.problem() != null ? "missing" : TimeCode.label( picture.time() ) ;
            FontMetrics f = g.getFontMetrics() ;
            g.setRenderingHint( RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON ) ;
            g.drawString( s, ( w + PAD_X - f.stringWidth( s ) ) / 2, h + 7 + f.getAscent() ) ;
        }
    }
}
