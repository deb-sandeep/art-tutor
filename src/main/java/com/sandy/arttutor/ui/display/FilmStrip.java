package com.sandy.arttutor.ui.display;

import com.formdev.flatlaf.FlatClientProperties ;
import com.sandy.arttutor.core.TimeCode ;
import com.sandy.arttutor.core.Tutorial.Picture ;
import com.sandy.arttutor.model.Painting ;
import com.sandy.arttutor.model.Pin ;
import com.sandy.arttutor.model.Shown ;
import com.sandy.arttutor.model.TutorModel ;
import com.sandy.arttutor.model.TutorModel.Block ;
import com.sandy.arttutor.model.event.TutorEvent ;
import com.sandy.arttutor.ui.common.Finder ;
import com.sandy.arttutor.ui.common.ImageStore ;
import com.sandy.arttutor.ui.common.Ribbon ;
import com.sandy.arttutor.ui.common.Tag ;
import com.sandy.arttutor.ui.theme.UiKeys ;

import javax.swing.AbstractAction ;
import javax.swing.JMenuItem ;
import javax.swing.JPopupMenu ;
import javax.swing.JScrollPane ;
import javax.swing.JTextField ;
import javax.swing.KeyStroke ;
import javax.swing.ScrollPaneConstants ;
import javax.swing.SwingUtilities ;
import javax.swing.UIManager ;
import java.awt.BasicStroke ;
import java.awt.Component ;
import java.awt.Dimension ;
import java.awt.Font ;
import java.awt.FontMetrics ;
import java.awt.Graphics2D ;
import java.awt.KeyboardFocusManager ;
import java.awt.Point ;
import java.awt.Rectangle ;
import java.awt.RenderingHints ;
import java.awt.event.ActionEvent ;
import java.awt.event.ComponentAdapter ;
import java.awt.event.ComponentEvent ;
import java.awt.event.FocusAdapter ;
import java.awt.event.FocusEvent ;
import java.awt.event.MouseAdapter ;
import java.awt.event.MouseEvent ;
import java.awt.image.BufferedImage ;
import java.util.ArrayList ;
import java.util.LinkedHashSet ;
import java.util.List ;
import java.util.Set ;
import java.util.stream.IntStream ;
import java.util.stream.Stream ;

/**
 * Every stage as a thumbnail with its time in the video, sliding to keep the
 * current one in the middle, in a column or a row. The thumbnails are as wide
 * as the column, or as high as the row allows. While the video is on, the last
 * stage it has reached is outlined. Several can be selected, with shift or
 * command held, to put them in a group. They are always
 * in the order of the video: where a group begins, a divider has its name, and
 * again where it is come back to. Each collapses and expands what is under it.
 */
public class FilmStrip extends JScrollPane {

    static final int MIN_WIDTH = 170, DEFAULT_WIDTH = 200, MIN_HEIGHT = 130, DEFAULT_HEIGHT = 154 ;

    private static final int    PAD_X = 12, PAD_Y = 28 ;       // round a thumbnail in its cell; its time goes underneath
    private static final double SHAPE = 1.7 ;                  // a thumbnail's width over its height

    private int w = 128, h = 76 ;                              // the thumbnails' size now

    private boolean upright = true ;                           // a column
    private double  videoTime = Double.NaN ;                   // NaN while the video is off
    private int     reached = -1 ;                             // the last stage before it; -1 for none

    private final Set<String> chosen = new LinkedHashSet<>() ; // the images selected with shift or command; not the one on display
    private int      anchor = -1 ;                             // the stage a range starts from; -1 for the one on display
    private Runnable onSelection = () -> {} ;
    private GroupMenus groups ;

    /** A thumbnail, or a divider. @param stage -1 for a divider. @param block null for a thumbnail */
    private record Item( int stage, Block block ) {

        static Item of( int stage ) {
            return new Item( stage, null ) ;
        }

        boolean isDivider() {
            return block != null ;
        }
    }

    private static final int EDITOR = 170 ;                    // the width of the box for a name, in a row
    private static final int DIVIDER = 30, ARROW = 26 ;        // a divider's height in a column, or width in a row; the room for its arrow

    private final Cells<Item> list = new Cells<>( this::length, this::tip, this::paint ) ;
    private boolean                      staying ;             // while the groups change: the list stays where it is
    private JTextField                   editor ;              // a group's name being changed; null while none is
    private final ImageStore                thumbs   = new ImageStore( 640, 250 ) ;
    private final TutorModel                model ;

    /**
     * @param onPlayVideo called to play the video from the stage on display
     * @param onDelete    called to delete the stage on display
     */
    public FilmStrip( TutorModel model, Runnable onPlayVideo, Runnable onDelete ) {
        super( ScrollPaneConstants.VERTICAL_SCROLLBAR_ALWAYS, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER ) ;
        this.model = model ;
        list.addMouseListener( new MouseAdapter() {
            @Override
            public void mousePressed( MouseEvent e ) {
                if( e.isPopupTrigger() || e.getButton() != MouseEvent.BUTTON1 ) return ;
                int i = list.at( e.getPoint() ) ;
                if( i < 0 ) return ;
                Item at = list.getItems().get( i ) ;
                if( at.isDivider() ) {
                    Rectangle b = list.bounds( i ) ;
                    if( upright ? e.getX() < b.x + ARROW : e.getY() < b.y + ARROW ) toggle( at.block() ) ;
                    else if( e.getClickCount() == 2 )                               editName( at.block() ) ;
                }
                else if( e.isShiftDown() ) chooseTo( i, e.isMetaDown() ) ;
                else if( e.isMetaDown() )  chooseAlso( at.stage() ) ;
                else {
                    clearSelection() ;
                    anchor = at.stage() ;
                    model.showStage( at.stage() ) ;
                }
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
                chosen.clear() ;
                anchor = -1 ;
                fill() ;
            }
            else if( e instanceof TutorEvent.BookmarksChanged || e instanceof TutorEvent.GroupsChanged ) {
                fill() ;
                if( staying ) mark() ;
                else          select() ;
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
        stopEditing() ;
        list.setUpright( b ) ;
        fit() ;
    }

    /** Outlines the last listed stage at or before this moment of the video. @param t NaN if it is off */
    void setVideoTime( double t ) {
        videoTime = t ;
        if( !findReached() ) return ;
        list.repaint() ;
        int i = place( reached ) ;
        if( i >= 0 && !list.getVisibleRect().contains( list.bounds( i ) ) ) centre( i ) ;
    }

    /** @return true if it is another one now */
    private boolean findReached() {
        int i = Double.isNaN( videoTime ) ? -1 : VideoDeck.reached( model.getListedTimes(), videoTime ), was = reached ;
        reached = i < 0 ? -1 : model.getListed().get( i ) ;
        return reached != was ;
    }

    private void fill() {
        List<Item> l = new ArrayList<>() ;
        List<Block> blocks = model.getBlocks() ;
        for( Block b : blocks ) {
            l.add( new Item( -1, b ) ) ;
            if( !model.isCollapsed( b ) ) b.stages().forEach( i -> l.add( Item.of( i ) ) ) ;
        }
        if( blocks.isEmpty() ) model.getListed().forEach( i -> l.add( Item.of( i ) ) ) ;
        if( !l.equals( list.getItems() ) ) {
            stopEditing() ;
            Point was = getViewport().getViewPosition() ;
            list.setItems( l ) ;
            if( staying ) {
                validate() ;
                getViewport().setViewPosition( new Point( Math.max( 0, Math.min( was.x, list.getWidth()  - getViewport().getWidth() ) ),
                                                          Math.max( 0, Math.min( was.y, list.getHeight() - getViewport().getHeight() ) ) ) ) ;
            }
        }
        findReached() ;
        if( chosen.retainAll( seen().map( this::image ).toList() ) ) onSelection.run() ;       // never one that can't be seen
        list.repaint() ;
    }

    /** The stages whose thumbnails are there. */
    private Stream<Integer> seen() {
        return list.getItems().stream().filter( i -> !i.isDivider() ).map( Item::stage ) ;
    }

    /** Where a stage is in the list: its thumbnail, or the divider it is collapsed under; -1 for nowhere. */
    private int place( int stage ) {
        List<Item> items = list.getItems() ;
        int i = items.indexOf( Item.of( stage ) ) ;
        for( int k = 0; i < 0 && k < items.size(); k++ ) if( items.get( k ).isDivider() && items.get( k ).block().stages().contains( stage ) ) i = k ;
        return i ;
    }

    // ---------------- Dividers ----------------

    private void toggle( Block b ) {
        stay( () -> model.setCollapsed( b, !model.isCollapsed( b ) ) ) ;
    }

    /** Changes the groups without going to the stage on display: the user is at work here. */
    void stay( Runnable change ) {
        staying = true ;
        try {
            change.run() ;
        }
        finally {
            staying = false ;
        }
    }

    private boolean rename( String from, String to ) {
        boolean[] done = { false } ;
        stay( () -> done[0] = model.renameGroup( from, to ) ) ;
        return done[0] ;
    }

    /** Lets the user type another name on the divider itself. */
    void editName( Block block ) {
        String group = block.group() ;
        stopEditing() ;
        int i = list.getItems().indexOf( new Item( -1, block ) ) ;
        if( i < 0 || group.isEmpty() ) return ;
        Rectangle b = list.bounds( i ) ;
        list.scrollRectToVisible( b ) ;
        Component before = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner() ;
        JTextField f = new JTextField( group ) ;
        Runnable done = () -> {
            stopEditing() ;
            if( before != null ) before.requestFocusInWindow() ;      // the keys are the player's again
        } ;
        if( upright ) f.setBounds( b.x + ARROW, b.y + 2, b.width - ARROW - 4, DIVIDER - 4 ) ;
        else {                                                   // over what is beside it, as the divider is narrow
            f.setBounds( Math.max( 0, Math.min( b.x + 2, list.getWidth() - EDITOR ) ), ARROW, EDITOR, DIVIDER - 4 ) ;
            list.scrollRectToVisible( f.getBounds() ) ;
        }
        f.addActionListener( e -> {
            String name = f.getText().strip() ;
            if( name.equals( group ) || name.isEmpty() ) done.run() ;
            else if( rename( group, name ) )  done.run() ;
            else {
                f.putClientProperty( FlatClientProperties.OUTLINE, FlatClientProperties.OUTLINE_ERROR ) ;
                f.setToolTipText( "There is already a group with this name" ) ;
                f.selectAll() ;
            }
        } ) ;
        f.getInputMap().put( KeyStroke.getKeyStroke( "ESCAPE" ), "cancel" ) ;
        f.getActionMap().put( "cancel", new AbstractAction() {
            @Override
            public void actionPerformed( ActionEvent e ) {
                done.run() ;
            }
        } ) ;
        f.addFocusListener( new FocusAdapter() {
            @Override
            public void focusLost( FocusEvent e ) {
                if( editor != f || e.isTemporary() ) return ;
                stopEditing() ;                   // first, as renaming fills the list again
                if( !f.getText().isBlank() ) rename( group, f.getText() ) ;       // stays as it was if it can't be
            }
        } ) ;
        editor = f ;
        list.add( f ) ;
        f.selectAll() ;
        f.requestFocusInWindow() ;
        list.repaint() ;
    }

    private void stopEditing() {
        if( editor == null ) return ;
        JTextField f = editor ;
        editor = null ;
        list.remove( f ) ;
        list.repaint() ;
    }

    // ---------------- Selecting several ----------------

    void setGroups( GroupMenus g ) {
        groups = g ;
    }

    /** @param r called when other stages are selected */
    void setOnSelection( Runnable r ) {
        onSelection = r ;
    }

    private String image( int stage ) {
        return model.getStages().get( stage ).image() ;
    }

    /** The stages selected together, in order; none if only the one on display is. */
    List<Integer> getSelection() {
        return IntStream.range( 0, model.getStages().size() ).filter( i -> chosen.contains( image( i ) ) ).boxed().toList() ;
    }

    void clearSelection() {
        anchor = -1 ;
        if( chosen.isEmpty() ) return ;
        chosen.clear() ;
        chosenChanged() ;
    }

    void selectAll() {
        select( seen().toList() ) ;
    }

    void select( List<Integer> stages ) {
        chosen.clear() ;
        stages.forEach( i -> chosen.add( image( i ) ) ) ;
        chosenChanged() ;
    }

    private void chosenChanged() {
        list.repaint() ;
        onSelection.run() ;
    }

    /** Selects all from the anchor to this place in the list. @param also true to keep what is selected */
    private void chooseTo( int i, boolean also ) {
        List<Item> items = list.getItems() ;
        int from = items.indexOf( Item.of( anchor ) ) ;
        if( from < 0 ) from = items.indexOf( Item.of( model.getStage() ) ) ;
        if( from < 0 ) from = i ;
        anchor = items.get( from ).stage() ;
        if( !also ) chosen.clear() ;
        for( int k = Math.min( from, i ); k <= Math.max( from, i ); k++ ) {
            if( !items.get( k ).isDivider() ) chosen.add( image( items.get( k ).stage() ) ) ;
        }
        chosenChanged() ;
    }

    /** Selects a stage too, or no longer. The one on display is where selecting starts. */
    private void chooseAlso( int stage ) {
        if( chosen.isEmpty() && model.getShown() == Shown.STAGE && list.getItems().contains( Item.of( model.getStage() ) ) ) chosen.add( image( model.getStage() ) ) ;
        if( !chosen.remove( image( stage ) ) ) chosen.add( image( stage ) ) ;
        anchor = stage ;
        chosenChanged() ;
    }

    /** Marks the stage on display and brings it to the middle; if it isn't listed, brings the nearest before it. */
    private void select() {
        mark() ;
        if( model.getShown() == Shown.STAGE ) centre() ;
    }

    private void mark() {
        int i = place( model.getStage() ) ;
        if( model.getShown() == Shown.STAGE && i >= 0 ) list.setSelected( i ) ;
        else                                            list.setSelected( -1 ) ;
    }

    /** Makes the thumbnails as large as the strip allows. */
    private void fit() {
        int wasW = w, wasH = h ;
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
        if( wasW == w && wasH == h ) return ;
        stopEditing() ;
        list.measure( ( upright ? h : w ) / 3 ) ;
        getVerticalScrollBar().setUnitIncrement( h / 3 ) ;
        getHorizontalScrollBar().setUnitIncrement( w / 3 ) ;
    }

    private void showInFinder( List<Integer> l ) {
        Finder.show( this, l.stream().map( i -> model.getOpen().file( model.getStages().get( i ) ) ).toList() ) ;
    }

    private JPopupMenu menu( Runnable onPlayVideo, Runnable onDelete ) {
        int[] at = { -1 } ;
        JMenuItem video = new JMenuItem( "Play video from here" ), mark = new JMenuItem() ;
        JMenuItem painting = new JMenuItem(), seen = new JMenuItem(), sketch = new JMenuItem() ;
        List<Component> added = new java.util.ArrayList<>() ;
        JPopupMenu m = new JPopupMenu() {
            @Override
            public void show( Component c, int x, int y ) {
                video.setEnabled( model.videoFile().isPresent() ) ;
                int i = list.at( new Point( x, y ) ) ;
                if( i < 0 ) return ;
                Item item = list.getItems().get( i ) ;
                if( item.isDivider() ) {
                    groups.dividerMenu( item.block() ).show( c, x, y ) ;
                    return ;
                }
                at[0] = item.stage() ;
                if( !chosen.contains( image( at[0] ) ) ) clearSelection() ;
                added.forEach( this::remove ) ;
                added.clear() ;
                List<Integer> several = getSelection() ;
                boolean one = several.size() < 2 ;
                for( Component k : getComponents() ) k.setVisible( one ) ;       // the rest is about a single stage
                added.add( groups.moveTo( one ? List.of( at[0] ) : several ) ) ;
                if( one ) added.add( new JPopupMenu.Separator() ) ;
                else {
                    JMenuItem all = new JMenuItem( "Bookmark them" ), clear = new JMenuItem( "Clear the selection" ) ;
                    all.addActionListener( e -> model.bookmark( several, false ) ) ;
                    clear.addActionListener( e -> clearSelection() ) ;
                    JMenuItem finder = new JMenuItem( Finder.LABEL ) ;
                    finder.addActionListener( e -> showInFinder( several ) ) ;
                    added.add( all ) ;
                    added.add( finder ) ;
                    added.add( clear ) ;
                }
                for( int k = 0; k < added.size(); k++ ) add( added.get( k ), k ) ;
                if( !one ) {
                    super.show( c, x, y ) ;
                    return ;
                }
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
        m.add( Finder.LABEL ).addActionListener( e -> showInFinder( List.of( at[0] ) ) ) ;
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
        int i = place( model.getStage() ) ;
        List<Item> items = list.getItems() ;
        if( i < 0 ) for( int k = 0; k < items.size(); k++ ) if( first( items.get( k ) ) <= model.getStage() ) i = k ;       // the nearest before it
        if( i >= 0 && !items.isEmpty() ) centre( i ) ;
    }

    private void centre( int i ) {
        Rectangle r = list.bounds( i ) ;
        if( upright ) r.grow( 0, Math.max( 0, getViewport().getHeight() - r.height ) / 2 ) ;
        else          r.grow( Math.max( 0, getViewport().getWidth() - r.width ) / 2, 0 ) ;
        list.scrollRectToVisible( r ) ;
    }

    private static int first( Item i ) {
        return i.isDivider() ? i.block().stages().get( 0 ) : i.stage() ;
    }

    // ---------------- Drawing ----------------

    private int length( Item i ) {
        return i.isDivider() ? DIVIDER : upright ? h + PAD_Y : w + PAD_X ;
    }

    private String tip( Item i ) {
        if( !i.isDivider() ) return null ;
        List<Integer> l = i.block().stages() ;
        return "<html><b>" + GroupMenus.title( i.block().group() ).replace( "&", "&amp;" ).replace( "<", "&lt;" ) + "</b>, " + label( l.get( 0 ) )
               + ( l.size() == 1 ? "" : " – " + label( l.get( l.size() - 1 ) ) ) + "<br>Click the arrow to collapse or expand"
               + ( i.block().group().isEmpty() ? "" : "; double-click the name to change it" ) + "</html>" ;
    }

    private String label( int stage ) {
        return TimeCode.label( model.getStages().get( stage ).time() ) ;
    }

    private void paint( Graphics2D g, Item item, boolean selected, int width, int height ) {
        g.setFont( list.getFont().deriveFont( list.getFont().getSize2D() - 1 ) ) ;
        g.setRenderingHint( RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON ) ;
        g.setRenderingHint( RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR ) ;
        g.setRenderingHint( RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON ) ;
        if( item.isDivider() ) paintDivider( g, item.block(), selected, width, height ) ;
        else                   paintStage( g, item.stage(), selected ) ;
    }

    /** The arrow, the group's name and how many there are. In a row the name runs down, like on the spine of a book. */
    private void paintDivider( Graphics2D g, Block b, boolean selected, int width, int height ) {
        boolean closed = model.isCollapsed( b ) ;
        g.setColor( selected ? UiKeys.color( UiKeys.CHOSEN ) : UIManager.getColor( "Panel.background" ) ) ;      // chosen: the stage on display is in it
        g.fillRoundRect( 2, 2, width - 4, height - 4, 8, 8 ) ;
        if( closed && b.stages().contains( reached ) ) {
            g.setColor( UiKeys.color( UiKeys.REACHED ) ) ;
            g.setStroke( new BasicStroke( 2 ) ) ;
            g.drawRoundRect( 3, 3, width - 7, height - 7, 8, 8 ) ;
            g.setStroke( new BasicStroke( 1 ) ) ;
        }
        g.setColor( selected ? UiKeys.color( UiKeys.CHOSEN_TEXT ) : UIManager.getColor( "List.foreground" ) ) ;
        int x = upright ? 14 : width / 2, y = upright ? height / 2 : 14 ;
        if( closed ) g.fillPolygon( new int[]{ x - 3, x + 4, x - 3 }, new int[]{ y - 5, y, y + 5 }, 3 ) ;
        else         g.fillPolygon( new int[]{ x - 5, x + 5, x }, new int[]{ y - 3, y - 3, y + 4 }, 3 ) ;
        FontMetrics f = g.getFontMetrics() ;
        String count = String.valueOf( b.stages().size() ) ;
        int wide = f.stringWidth( count ), middle = ( f.getAscent() - f.getDescent() ) / 2, end ;
        if( upright ) {
            end = width - 10 - wide ;
            g.drawString( count, end, height / 2 + middle ) ;
        }
        else {
            g.drawString( count, ( width - wide ) / 2, height - 9 ) ;
            end = height - 9 - f.getAscent() ;
            g.rotate( Math.PI / 2 ) ;              // x is down now, and y to the left
            g.translate( 0, -width ) ;
        }
        g.setFont( g.getFont().deriveFont( b.group().isEmpty() ? Font.ITALIC : Font.BOLD ) ) ;
        f = g.getFontMetrics() ;
        String s = GroupMenus.title( b.group() ) ;
        while( f.stringWidth( s ) > end - ARROW - 6 && s.length() > 2 ) s = s.substring( 0, s.length() - ( s.endsWith( "…" ) ? 2 : 1 ) ) + "…" ;
        g.drawString( s, ARROW, DIVIDER / 2 + middle ) ;
    }

    private void paintStage( Graphics2D g, int stage, boolean selected ) {
        if( selected ) {
            g.setColor( UiKeys.color( UiKeys.CHOSEN ) ) ;
            g.fillRoundRect( 2, 2, w + PAD_X - 4, h + PAD_Y - 4, 8, 8 ) ;
        }
        if( stage >= model.getStages().size() ) return ;
        Picture picture = model.getStages().get( stage ) ;
        boolean several = chosen.contains( picture.image() ) ;
        if( several && !selected ) {          // the look's colours: the list's own are the pale ones for no focus
            g.setColor( UIManager.getColor( "List.selectionBackground" ) ) ;
            g.fillRoundRect( 2, 2, w + PAD_X - 4, h + PAD_Y - 4, 8, 8 ) ;
        }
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
        if( several ) {
            int d = 18, x = w + PAD_X / 2 - d - 4, y = h + 2 - d ;
            g.setColor( UIManager.getColor( "List.selectionBackground" ) ) ;
            g.fillOval( x, y, d, d ) ;
            g.setColor( UIManager.getColor( "List.selectionForeground" ) ) ;
            g.setStroke( new BasicStroke( 2 ) ) ;
            g.drawOval( x, y, d, d ) ;
            g.drawPolyline( new int[]{ x + 5, x + 8, x + 13 }, new int[]{ y + 9, y + 13, y + 6 }, 3 ) ;
            g.setStroke( new BasicStroke( 1 ) ) ;
        }
        g.setColor( selected ? UiKeys.color( UiKeys.CHOSEN_TEXT ) : several ? UIManager.getColor( "List.selectionForeground" ) : UIManager.getColor( "List.foreground" ) ) ;
        String s = t != null && t.problem() != null ? "missing" : TimeCode.label( picture.time() ) ;
        FontMetrics f = g.getFontMetrics() ;
        g.setRenderingHint( RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON ) ;
        g.drawString( s, ( w + PAD_X - f.stringWidth( s ) ) / 2, h + 7 + f.getAscent() ) ;
    }
}
