package com.sandy.arttutor.ui.display;

import com.sandy.arttutor.core.TimeCode ;
import com.sandy.arttutor.core.Tutorial.Picture ;
import com.sandy.arttutor.model.Painting ;
import com.sandy.arttutor.model.Pin ;
import com.sandy.arttutor.model.Shown ;
import com.sandy.arttutor.model.TutorModel ;
import com.sandy.arttutor.model.event.TutorEvent ;
import com.sandy.arttutor.ui.common.ImageStore ;
import com.sandy.arttutor.ui.common.Ribbon ;
import com.sandy.arttutor.ui.common.Tag ;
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
import java.awt.BasicStroke ;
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
import java.util.Collections ;
import java.util.List ;

/**
 * Every stage as a thumbnail with its time in the video, sliding to keep the
 * current one in the middle, in a column or a row. The thumbnails are as wide
 * as the column, or as high as the row allows. While the video is on, the last
 * stage it has reached is outlined.
 */
public class FilmStrip extends JScrollPane {

    static final int MIN_WIDTH = 170, DEFAULT_WIDTH = 200, MIN_HEIGHT = 104, DEFAULT_HEIGHT = 124 ;

    private static final int    PAD_X = 12, PAD_Y = 28 ;       // round a thumbnail in its cell; its time goes underneath
    private static final double SHAPE = 1.7 ;                  // a thumbnail's width over its height

    private int w = 128, h = 76 ;                              // the thumbnails' size now

    private boolean upright = true ;                           // a column
    private double  videoTime = Double.NaN ;                   // NaN while the video is off
    private int     reached = -1 ;                             // the last stage before it; -1 for none

    private final DefaultListModel<Integer> stages = new DefaultListModel<>() ;       // those listed
    private final JList<Integer>            list     = new JList<>( stages ) ;
    private final ImageStore                thumbs   = new ImageStore( 640, 250 ) ;
    private final TutorModel                model ;

    /**
     * @param onPlayVideo called to play the video from the stage on display
     * @param onDelete    called to delete the stage on display
     */
    public FilmStrip( TutorModel model, Runnable onPlayVideo, Runnable onDelete ) {
        super( ScrollPaneConstants.VERTICAL_SCROLLBAR_ALWAYS, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER ) ;
        this.model = model ;
        list.setSelectionMode( ListSelectionModel.SINGLE_SELECTION ) ;
        list.setFocusable( false ) ;
        list.setCellRenderer( new Cell() ) ;
        list.addMouseListener( new MouseAdapter() {
            @Override
            public void mousePressed( MouseEvent e ) {
                if( e.isPopupTrigger() || e.getButton() != MouseEvent.BUTTON1 ) return ;
                int i = list.locationToIndex( e.getPoint() ) ;
                if( i >= 0 && list.getCellBounds( i, i ).contains( e.getPoint() ) ) model.showStage( stages.get( i ) ) ;
            }
        } ) ;
        setViewportView( list ) ;
        setBorder( javax.swing.BorderFactory.createEmptyBorder() ) ;
        list.setComponentPopupMenu( menu( onPlayVideo, onDelete ) ) ;
        setPreferredSize( new Dimension( DEFAULT_WIDTH, 300 ) ) ;
        setMinimumSize( new Dimension( 100, 60 ) ) ;
        getViewport().addComponentListener( new ComponentAdapter() {
            @Override
            public void componentResized( ComponentEvent e ) {
                fit() ;
            }
        } ) ;
        fit() ;

        model.addListener( e -> {
            if( e instanceof TutorEvent.TutorialOpened ) {
                fill() ;
            }
            else if( e instanceof TutorEvent.BookmarksChanged ) {
                fill() ;
                select() ;
            }
            else if( e instanceof TutorEvent.PaintingsChanged ) {
                list.repaint() ;
            }
            else if( e instanceof TutorEvent.PictureChanged ) {
                select() ;
            }
        } ) ;
    }

    /** Lays the frames out in a column or a row. */
    void setUpright( boolean b ) {
        upright = b ;
        setVerticalScrollBarPolicy( b ? ScrollPaneConstants.VERTICAL_SCROLLBAR_ALWAYS : ScrollPaneConstants.VERTICAL_SCROLLBAR_NEVER ) ;
        setHorizontalScrollBarPolicy( b ? ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER : ScrollPaneConstants.HORIZONTAL_SCROLLBAR_ALWAYS ) ;
        list.setLayoutOrientation( b ? JList.VERTICAL : JList.HORIZONTAL_WRAP ) ;
        list.setVisibleRowCount( b ? 8 : 1 ) ;
        fit() ;
    }

    /** Outlines the last listed stage at or before this moment of the video. @param t NaN if it is off */
    void setVideoTime( double t ) {
        videoTime = t ;
        if( !findReached() ) return ;
        list.repaint() ;
        int i = stages.indexOf( reached ) ;
        if( i >= 0 && !list.getVisibleRect().contains( list.getCellBounds( i, i ) ) ) centre( i ) ;
    }

    /** @return true if it is another one now */
    private boolean findReached() {
        int i = Double.isNaN( videoTime ) ? -1 : VideoDeck.reached( model.getListedTimes(), videoTime ), was = reached ;
        reached = i < 0 ? -1 : model.getListed().get( i ) ;
        return reached != was ;
    }

    private void fill() {
        List<Integer> l = model.getListed() ;
        if( !l.equals( Collections.list( stages.elements() ) ) ) {
            stages.clear() ;
            l.forEach( stages::addElement ) ;
        }
        findReached() ;
        list.repaint() ;
    }

    /** Marks the stage on display and brings it to the middle; if it isn't listed, brings the nearest before it. */
    private void select() {
        int i = stages.indexOf( model.getStage() ) ;
        if( model.getShown() == Shown.STAGE && i >= 0 ) list.setSelectedIndex( i ) ;
        else                                            list.clearSelection() ;
        if( model.getShown() == Shown.STAGE ) centre() ;
    }

    /** Makes the thumbnails as large as the strip allows. */
    private void fit() {
        int across = getViewport().getWidth(), down = getViewport().getHeight() ;
        if( upright ) {
            w = Math.max( 40, ( across > 0 ? across : DEFAULT_WIDTH - 14 ) - PAD_X ) ;
            h = (int) Math.round( w / SHAPE ) ;
        }
        else {
            h = Math.max( 24, ( down > 0 ? down : DEFAULT_HEIGHT - 14 ) - PAD_Y ) ;
            w = (int) Math.round( h * SHAPE ) ;
        }
        SwingUtilities.invokeLater( this::centre ) ;     // once the list has its new size
        if( list.getFixedCellWidth() == w + PAD_X && list.getFixedCellHeight() == h + PAD_Y ) return ;
        list.setFixedCellWidth( w + PAD_X ) ;
        list.setFixedCellHeight( h + PAD_Y ) ;
        getVerticalScrollBar().setUnitIncrement( h / 3 ) ;
        getHorizontalScrollBar().setUnitIncrement( w / 3 ) ;
    }

    private JPopupMenu menu( Runnable onPlayVideo, Runnable onDelete ) {
        int[] at = { -1 } ;
        JMenuItem video = new JMenuItem( "Play video from here" ), mark = new JMenuItem() ;
        JMenuItem painting = new JMenuItem(), seen = new JMenuItem(), sketch = new JMenuItem() ;
        JPopupMenu m = new JPopupMenu() {
            @Override
            public void show( Component c, int x, int y ) {
                video.setEnabled( model.videoFile().isPresent() ) ;
                int i = list.locationToIndex( new Point( x, y ) ) ;
                if( i < 0 || !list.getCellBounds( i, i ).contains( x, y ) ) return ;
                at[0] = stages.get( i ) ;
                mark.setText( model.isBookmarked( at[0] ) ? "Remove bookmark" : "Bookmark" ) ;
                Painting p = model.paintingOf( at[0] ).orElse( null ) ;
                boolean isSketch = p != null && p.kind() == Painting.Kind.SKETCH ;
                painting.setText( p == null ? "Add to Paintings" : "Remove from Paintings" ) ;
                painting.setVisible( !isSketch ) ;
                seen.setVisible( p != null ) ;
                seen.setText( p != null && model.isPaintingVisible( p ) ? "Hide in Paintings" : "Show in Paintings" ) ;
                sketch.setText( isSketch ? "This isn't the sketch" : "This is the sketch" ) ;
                super.show( c, x, y ) ;
            }
        } ;
        mark.addActionListener( e -> model.toggleBookmark( at[0] ) ) ;
        painting.addActionListener( e -> {
            if( model.paintingOf( at[0] ).isPresent() ) model.removePainting( at[0] ) ;
            else                                        model.addPainting( at[0] ) ;
        } ) ;
        seen.addActionListener( e -> model.paintingOf( at[0] ).ifPresent( p -> model.setPaintingVisible( p, !model.isPaintingVisible( p ) ) ) ) ;
        sketch.addActionListener( e -> model.setSketch( model.getSketch() == at[0] ? -1 : at[0] ) ) ;
        m.add( mark ) ;
        m.add( painting ) ;
        m.add( seen ) ;
        m.add( sketch ) ;
        m.addSeparator() ;
        m.add( "Open in a small window" ).addActionListener( e -> model.pin( new Pin( Shown.STAGE, at[0] ) ) ) ;
        video.addActionListener( e -> {
            model.showStage( at[0] ) ;
            onPlayVideo.run() ;
        } ) ;
        m.add( video ) ;
        m.addSeparator() ;
        m.add( "Delete…" ).addActionListener( e -> {
            model.showStage( at[0] ) ;            // to see which it is
            onDelete.run() ;
        } ) ;
        return m ;
    }

    private void centre() {
        int i = 0 ;
        while( i + 1 < stages.size() && stages.get( i + 1 ) <= model.getStage() ) i++ ;
        if( !stages.isEmpty() ) centre( i ) ;
    }

    private void centre( int i ) {
        Rectangle r = list.getCellBounds( i, i ) ;
        if( r == null ) return ;
        if( upright ) r.grow( 0, Math.max( 0, getViewport().getHeight() - r.height ) / 2 ) ;
        else          r.grow( Math.max( 0, getViewport().getWidth() - r.width ) / 2, 0 ) ;
        list.scrollRectToVisible( r ) ;
    }

    private final class Cell extends JComponent implements ListCellRenderer<Integer> {
        private int     stage ;
        private boolean selected ;

        @Override
        public Component getListCellRendererComponent( JList<? extends Integer> l, Integer s, int index, boolean sel, boolean focus ) {
            stage    = s ;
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
            if( stage >= model.getStages().size() ) return ;
            Picture picture = model.getStages().get( stage ) ;
            ImageStore.Loaded t = model.getOpen() == null ? null : thumbs.get( model.getOpen().file( picture ), list::repaint ) ;
            if( t != null && t.image() != null ) {
                BufferedImage i = t.image() ;
                double s = Math.min( w / (double) i.getWidth(), h / (double) i.getHeight() ) ;
                int iw = (int) Math.round( i.getWidth() * s ), ih = (int) Math.round( i.getHeight() * s ) ;
                g.drawImage( i, ( w + PAD_X - iw ) / 2, 6 + ( h - ih ) / 2, iw, ih, null ) ;
            }
            if( stage == reached ) {
                g.setColor( UiKeys.color( UiKeys.REACHED ) ) ;
                g.setStroke( new BasicStroke( 4 ) ) ;
                g.drawRect( PAD_X / 2, 6, w, h ) ;
                g.setStroke( new BasicStroke( 1 ) ) ;
            }
            if( model.isBookmarked( stage ) ) Ribbon.paint( g, w + PAD_X / 2, 6, 11 ) ;
            model.paintingOf( stage ).ifPresent( p -> Tag.paint( g, PAD_X / 2 + 5, 11, 18, model.isPaintingVisible( p ) ) ) ;
            g.setColor( selected ? UiKeys.color( UiKeys.CHOSEN_TEXT ) : list.getForeground() ) ;
            String s = t != null && t.problem() != null ? "missing" : TimeCode.label( picture.time() ) ;
            FontMetrics f = g.getFontMetrics() ;
            g.setRenderingHint( RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON ) ;
            g.drawString( s, ( w + PAD_X - f.stringWidth( s ) ) / 2, h + 7 + f.getAscent() ) ;
        }
    }
}
