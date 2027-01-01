package com.sandy.arttutor.ui.display;

import javax.swing.JComponent ;
import javax.swing.Scrollable ;
import javax.swing.SwingConstants ;
import javax.swing.ToolTipManager ;
import javax.swing.UIManager ;
import java.awt.Dimension ;
import java.awt.Graphics ;
import java.awt.Graphics2D ;
import java.awt.Point ;
import java.awt.Rectangle ;
import java.awt.event.MouseEvent ;
import java.util.List ;
import java.util.function.Function ;
import java.util.function.ToIntFunction ;

/**
 * Items one after another in a column or a row, each as long as it needs. A
 * JList can't do that in a row, where all its cells are equally wide.
 */
class Cells<T> extends JComponent implements Scrollable {

    /** Draws an item, in a cell of this size at 0,0. */
    interface Painter<T> {
        void paint( Graphics2D g, T item, boolean selected, int width, int height ) ;
    }

    private final ToIntFunction<T>    length ;
    private final Function<T, String> tip ;
    private final Painter<T>          painter ;
    private List<T> items = List.of() ;
    private int[]   starts = { 0 } ;          // where each begins, and the end of the last
    private boolean upright = true ;
    private int     selected = -1, step = 20 ;

    /** @param length of an item, along the column or row */
    Cells( ToIntFunction<T> length, Function<T, String> tip, Painter<T> painter ) {
        this.length  = length ;
        this.tip     = tip ;
        this.painter = painter ;
        setOpaque( true ) ;
        setFont( UIManager.getFont( "List.font" ) ) ;
        ToolTipManager.sharedInstance().registerComponent( this ) ;
    }

    void setItems( List<T> l ) {
        items    = List.copyOf( l ) ;
        selected = -1 ;
        measure() ;
    }

    List<T> getItems() {
        return items ;
    }

    void setUpright( boolean b ) {
        upright = b ;
        measure() ;
    }

    /** To be called when the lengths are others. @param step how far a turn of the wheel goes */
    void measure( int step ) {
        this.step = step ;
        measure() ;
    }

    private void measure() {
        int[] s = new int[items.size() + 1] ;
        for( int i = 0; i < items.size(); i++ ) s[i + 1] = s[i] + length.applyAsInt( items.get( i ) ) ;
        starts = s ;
        revalidate() ;
        repaint() ;
    }

    /** @param i -1 for none */
    void setSelected( int i ) {
        if( i == selected ) return ;
        selected = i ;
        repaint() ;
    }

    int getSelected() {
        return selected ;
    }

    Rectangle bounds( int i ) {
        return upright ? new Rectangle( 0, starts[i], getWidth(), starts[i + 1] - starts[i] )
                       : new Rectangle( starts[i], 0, starts[i + 1] - starts[i], getHeight() ) ;
    }

    /** The item at a point; -1 for none. */
    int at( Point p ) {
        for( int i = 0; i < items.size(); i++ ) if( bounds( i ).contains( p ) ) return i ;
        return -1 ;
    }

    @Override
    public String getToolTipText( MouseEvent e ) {
        int i = at( e.getPoint() ) ;
        return i < 0 ? null : tip.apply( items.get( i ) ) ;
    }

    @Override
    protected void paintComponent( Graphics g ) {
        g.setColor( UIManager.getColor( "List.background" ) ) ;
        g.fillRect( 0, 0, getWidth(), getHeight() ) ;
        Rectangle clip = g.getClipBounds() ;
        for( int i = 0; i < items.size(); i++ ) {
            Rectangle b = bounds( i ) ;
            if( clip != null && !clip.intersects( b ) ) continue ;
            Graphics2D g2 = (Graphics2D) g.create( b.x, b.y, b.width, b.height ) ;
            painter.paint( g2, items.get( i ), i == selected, b.width, b.height ) ;
            g2.dispose() ;
        }
    }

    // ---------------- In a scroll pane ----------------

    @Override
    public Dimension getPreferredSize() {
        int all = starts[starts.length - 1] ;
        return upright ? new Dimension( 1, all ) : new Dimension( all, 1 ) ;
    }

    @Override
    public Dimension getPreferredScrollableViewportSize() {
        return new Dimension( 100, 100 ) ;
    }

    @Override
    public int getScrollableUnitIncrement( Rectangle seen, int way, int by ) {
        return step ;
    }

    @Override
    public int getScrollableBlockIncrement( Rectangle seen, int way, int by ) {
        return Math.max( step, ( way == SwingConstants.VERTICAL ? seen.height : seen.width ) - step ) ;
    }

    @Override
    public boolean getScrollableTracksViewportWidth() {
        return upright || getParent().getWidth() > getPreferredSize().width ;
    }

    @Override
    public boolean getScrollableTracksViewportHeight() {
        return !upright || getParent().getHeight() > getPreferredSize().height ;
    }
}
