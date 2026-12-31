package com.sandy.arttutor.ui.display;

import com.sandy.arttutor.core.TimeCode ;
import com.sandy.arttutor.core.Tutorial.Picture ;
import com.sandy.arttutor.model.Shown ;
import com.sandy.arttutor.model.TutorModel ;
import com.sandy.arttutor.model.event.TutorEvent ;
import com.sandy.arttutor.ui.common.ImageStore ;
import com.sandy.arttutor.ui.theme.UiKeys ;

import javax.swing.DefaultListModel ;
import javax.swing.JComponent ;
import javax.swing.JList ;
import javax.swing.JScrollPane ;
import javax.swing.ListCellRenderer ;
import javax.swing.ListSelectionModel ;
import javax.swing.ScrollPaneConstants ;
import java.awt.Component ;
import java.awt.Dimension ;
import java.awt.FontMetrics ;
import java.awt.Graphics ;
import java.awt.Graphics2D ;
import java.awt.Rectangle ;
import java.awt.RenderingHints ;
import java.awt.event.MouseAdapter ;
import java.awt.event.MouseEvent ;
import java.awt.image.BufferedImage ;

/** Every stage as a thumbnail with its time in the video, sliding to keep the current one in the middle. */
public class FilmStrip extends JScrollPane {

    private static final int W = 128, H = 76, CELL_W = W + 12, CELL_H = H + 28 ;

    private final DefaultListModel<Picture> pictures = new DefaultListModel<>() ;
    private final JList<Picture>            list     = new JList<>( pictures ) ;
    private final ImageStore                thumbs   = new ImageStore( W * 2, 400 ) ;
    private final TutorModel                model ;

    public FilmStrip( TutorModel model ) {
        super( ScrollPaneConstants.VERTICAL_SCROLLBAR_NEVER, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_ALWAYS ) ;
        this.model = model ;
        list.setLayoutOrientation( JList.HORIZONTAL_WRAP ) ;
        list.setVisibleRowCount( 1 ) ;
        list.setFixedCellWidth( CELL_W ) ;
        list.setFixedCellHeight( CELL_H ) ;
        list.setSelectionMode( ListSelectionModel.SINGLE_SELECTION ) ;
        list.setFocusable( false ) ;
        list.setCellRenderer( new Cell() ) ;
        list.addMouseListener( new MouseAdapter() {
            @Override
            public void mousePressed( MouseEvent e ) {
                int i = list.locationToIndex( e.getPoint() ) ;
                if( i >= 0 && list.getCellBounds( i, i ).contains( e.getPoint() ) ) model.showStage( i ) ;
            }
        } ) ;
        setViewportView( list ) ;
        setBorder( javax.swing.BorderFactory.createEmptyBorder() ) ;
        getHorizontalScrollBar().setUnitIncrement( CELL_W / 2 ) ;
        setPreferredSize( new Dimension( 300, CELL_H + 14 ) ) ;
        setMinimumSize( new Dimension( 100, CELL_H + 14 ) ) ;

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
                g.fillRoundRect( 2, 2, CELL_W - 4, CELL_H - 4, 8, 8 ) ;
            }
            ImageStore.Loaded t = model.getOpen() == null ? null : thumbs.get( model.getOpen().file( picture ), list::repaint ) ;
            if( t != null && t.image() != null ) {
                BufferedImage i = t.image() ;
                double s = Math.min( W / (double) i.getWidth(), H / (double) i.getHeight() ) ;
                int w = (int) Math.round( i.getWidth() * s ), h = (int) Math.round( i.getHeight() * s ) ;
                g.drawImage( i, ( CELL_W - w ) / 2, 6 + ( H - h ) / 2, w, h, null ) ;
            }
            g.setColor( selected ? UiKeys.color( UiKeys.CHOSEN_TEXT ) : list.getForeground() ) ;
            String s = t != null && t.problem() != null ? "missing" : TimeCode.label( picture.time() ) ;
            FontMetrics f = g.getFontMetrics() ;
            g.setRenderingHint( RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON ) ;
            g.drawString( s, ( CELL_W - f.stringWidth( s ) ) / 2, H + 7 + f.getAscent() ) ;
        }
    }
}
