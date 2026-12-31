package com.sandy.arttutor.ui.library;

import com.formdev.flatlaf.FlatClientProperties ;
import com.sandy.arttutor.io.Workspace.Entry ;
import com.sandy.arttutor.io.Workspace.State ;
import com.sandy.arttutor.model.TutorModel ;
import com.sandy.arttutor.model.event.TutorEvent ;
import com.sandy.arttutor.ui.TutorActions ;
import com.sandy.arttutor.ui.TutorActions.Id ;
import com.sandy.arttutor.ui.common.Icons ;
import com.sandy.arttutor.ui.common.ImageStore ;
import com.sandy.arttutor.ui.common.SectionPanel ;
import com.sandy.arttutor.ui.theme.UiKeys ;

import javax.swing.BorderFactory ;
import javax.swing.DefaultListModel ;
import javax.swing.ImageIcon ;
import javax.swing.JButton ;
import javax.swing.JLabel ;
import javax.swing.JList ;
import javax.swing.JPanel ;
import javax.swing.JPopupMenu ;
import javax.swing.JScrollPane ;
import javax.swing.ListCellRenderer ;
import javax.swing.ListSelectionModel ;
import javax.swing.ScrollPaneConstants ;
import java.awt.BorderLayout ;
import java.awt.Component ;
import java.awt.Dimension ;
import java.awt.event.MouseAdapter ;
import java.awt.event.MouseEvent ;
import java.util.function.Consumer ;

/** The workspace's tutorials, one row each. A click opens a tutorial, or carries on with an unfinished one. */
public class LibraryPanel extends SectionPanel {

    private static final int THUMB = 88 ;

    private final DefaultListModel<Entry> rows   = new DefaultListModel<>() ;
    private final JList<Entry>            list   = new JList<>( rows ) ;
    private final ImageStore              thumbs = new ImageStore( THUMB * 2, 200 ) ;
    private final TutorModel              model ;

    /**
     * @param onChoose    takes the entry clicked, whatever its state
     * @param onFreeSpace takes a finished tutorial to be made smaller
     */
    public LibraryPanel( TutorModel model, TutorActions actions, Consumer<Entry> onChoose, Consumer<Entry> onFreeSpace ) {
        super( "Tutorials" ) ;
        this.model = model ;
        addHeaderControl( Icons.iconOnly( new JButton( actions.get( Id.NEW_TUTORIAL ) ), Icons.Glyph.NEW_FILE ) ) ;

        list.setSelectionMode( ListSelectionModel.SINGLE_SELECTION ) ;
        list.setFocusable( false ) ;              // keys belong to the player
        list.setCellRenderer( new Row() ) ;
        list.addMouseListener( new MouseAdapter() {
            @Override
            public void mousePressed( MouseEvent e ) {
                int i = list.locationToIndex( e.getPoint() ) ;
                boolean on = i >= 0 && list.getCellBounds( i, i ).contains( e.getPoint() ) ;
                if( on && ( e.isPopupTrigger() || e.getButton() == MouseEvent.BUTTON3 ) ) {
                    Entry t = rows.get( i ) ;
                    JPopupMenu m = new JPopupMenu() ;
                    m.add( "Free up space…" ).addActionListener( x -> onFreeSpace.accept( t ) ) ;
                    m.getComponent( 0 ).setEnabled( t.state() == State.READY ) ;
                    m.show( list, e.getX(), e.getY() ) ;
                }
                else if( on ) onChoose.accept( rows.get( i ) ) ;
                showSelection() ;                 // an entry that didn't open isn't left looking open
            }
        } ) ;
        JScrollPane sp = new JScrollPane( list, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                                          ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER ) ;
        sp.setBorder( BorderFactory.createEmptyBorder() ) ;
        setBody( sp ) ;
        setMinimumSize( new Dimension( 140, 80 ) ) ;

        model.addListener( e -> {
            if( e instanceof TutorEvent.WorkspaceChanged w ) {
                rows.clear() ;
                w.tutorials().forEach( rows::addElement ) ;
                showSelection() ;
            }
            else if( e instanceof TutorEvent.TutorialOpened ) showSelection() ;
        } ) ;
    }

    private void showSelection() {
        Entry open = model.getOpen() ;
        list.clearSelection() ;
        for( int i = 0; open != null && i < rows.size(); i++ ) {
            if( rows.get( i ).folder().equals( open.folder() ) ) list.setSelectedIndex( i ) ;
        }
    }

    private final class Row extends JPanel implements ListCellRenderer<Entry> {
        private final JLabel picture = new JLabel(), title = new JLabel(), note = new JLabel() ;

        Row() {
            super( new BorderLayout( 10, 0 ) ) ;
            setBorder( BorderFactory.createEmptyBorder( 6, 8, 6, 8 ) ) ;
            note.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
            JPanel text = new JPanel( new BorderLayout() ) ;
            text.setOpaque( false ) ;
            text.add( title, BorderLayout.CENTER ) ;
            text.add( note, BorderLayout.SOUTH ) ;
            picture.setHorizontalAlignment( JLabel.CENTER ) ;
            picture.setPreferredSize( new Dimension( THUMB, 54 ) ) ;
            add( picture, BorderLayout.WEST ) ;
            add( text, BorderLayout.CENTER ) ;
        }

        @Override
        public Component getListCellRendererComponent( JList<? extends Entry> l, Entry e, int index, boolean selected, boolean focus ) {
            setBackground( selected ? l.getSelectionBackground() : l.getBackground() ) ;
            title.setForeground( selected ? l.getSelectionForeground() : l.getForeground() ) ;
            note.setForeground( selected ? l.getSelectionForeground() : e.state() == State.READY ? l.getForeground() : UiKeys.color( UiKeys.WARNING ) ) ;
            int w = Math.max( 60, l.getWidth() - THUMB - 34 ) ;
            title.setText( "<html><body style='width:" + (int)( w * 0.75 ) + "px'>" + escape( e.title() ) + "</body></html>" ) ;
            picture.setIcon( null ) ;
            switch( e.state() ) {
                case READY -> {
                    int n = e.tutorial().stages().size() ;
                    note.setText( n + ( n == 1 ? " stage" : " stages" ) ) ;
                    var p = e.tutorial().finished() != null ? e.tutorial().finished() : e.tutorial().stages().get( n - 1 ) ;
                    ImageStore.Loaded t = thumbs.get( e.file( p ), list::repaint ) ;
                    if( t != null && t.image() != null ) {
                        int h = THUMB * t.image().getHeight() / t.image().getWidth() ;
                        picture.setIcon( new Scaled( t.image(), THUMB, h ) ) ;
                    }
                }
                case UNFINISHED -> note.setText( "Unfinished: click to carry on" ) ;
                case BROKEN     -> note.setText( "Can't be read: click for why" ) ;
            }
            return this ;
        }
    }

    private static String escape( String s ) {
        return s.replace( "&", "&amp;" ).replace( "<", "&lt;" ) ;
    }

    /** An image drawn at half its pixels, sharp on a high-resolution screen. */
    private static final class Scaled extends ImageIcon {
        private final int w, h ;

        Scaled( java.awt.Image i, int w, int h ) {
            super( i ) ;
            this.w = w ;
            this.h = h ;
        }

        @Override public int getIconWidth()  { return w ; }
        @Override public int getIconHeight() { return h ; }

        @Override
        public void paintIcon( Component c, java.awt.Graphics g, int x, int y ) {
            ( (java.awt.Graphics2D) g ).setRenderingHint( java.awt.RenderingHints.KEY_INTERPOLATION,
                                                          java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR ) ;
            g.drawImage( getImage(), x, y, w, h, null ) ;
        }
    }
}
