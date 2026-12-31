package com.sandy.arttutor.ui;

import com.sandy.arttutor.core.TimeCode ;
import com.sandy.arttutor.image.LookAlikes ;
import com.sandy.arttutor.model.TutorModel ;
import com.sandy.arttutor.ui.common.ImageStore ;
import com.sandy.arttutor.ui.common.LatestTask ;
import com.sandy.arttutor.ui.common.Ribbon ;
import com.sandy.arttutor.ui.theme.UiKeys ;

import javax.swing.BorderFactory ;
import javax.swing.Box ;
import javax.swing.BoxLayout ;
import javax.swing.JButton ;
import javax.swing.JCheckBox ;
import javax.swing.JComponent ;
import javax.swing.JDialog ;
import javax.swing.JFrame ;
import javax.swing.JLabel ;
import javax.swing.JPanel ;
import javax.swing.JScrollPane ;
import javax.swing.JSlider ;
import javax.swing.KeyStroke ;
import javax.swing.SwingUtilities ;
import java.awt.BorderLayout ;
import java.awt.Color ;
import java.awt.Cursor ;
import java.awt.Dimension ;
import java.awt.FlowLayout ;
import java.awt.FontMetrics ;
import java.awt.Graphics ;
import java.awt.Graphics2D ;
import java.awt.RenderingHints ;
import java.awt.event.KeyEvent ;
import java.awt.event.MouseAdapter ;
import java.awt.event.MouseEvent ;
import java.awt.image.BufferedImage ;
import java.io.File ;
import java.text.DecimalFormat ;
import java.util.ArrayList ;
import java.util.HashSet ;
import java.util.List ;
import java.util.Set ;

/**
 * Groups neighbouring stages that look the same and bookmarks all but one of
 * each group. The last is kept, as it has the most paint on it, unless the
 * user clicks another. It only bookmarks: hiding or deleting comes after.
 */
class Duplicates extends JDialog {

    /** How much of the painting may have changed, in percent, for each place of the slider. */
    static final double[] LIMITS = { 0.05, 0.1, 0.15, 0.25, 0.35, 0.5, 0.75, 1, 1.5, 2 } ;
    static final int      STRICT = 1 ;

    private static final int W = 200, H = 118 ;

    private final TutorModel model ;
    private final ImageStore thumbs = new ImageStore( W * 2, 250 ) ;
    private final JSlider    limit  = new JSlider( 0, LIMITS.length - 1, STRICT ) ;
    private final JLabel     means  = new JLabel(), count = new JLabel() ;
    private final JCheckBox  clear  = new JCheckBox() ;
    private final JButton    mark   = new JButton() ;
    private final JPanel     rows   = new JPanel() ;
    private final Set<Integer>          chosen = new HashSet<>() ;      // stages the user clicked to keep
    private final LatestTask<LookAlikes> task  = new LatestTask<>( false ) ;
    private LookAlikes          alike ;                                 // null until they have been compared
    private List<List<Integer>> groups = List.of() ;

    Duplicates( JFrame owner, TutorModel model ) {
        super( owner, "Bookmark duplicates", true ) ;
        this.model = model ;

        JPanel head = new JPanel( new BorderLayout( 0, 8 ) ) ;
        head.setBorder( BorderFactory.createEmptyBorder( 14, 18, 10, 18 ) ) ;
        head.add( new JLabel( "In each group of stages that look the same, the one marked “keep” stays and the others get a bookmark. Click another to keep that one." ),
                  BorderLayout.NORTH ) ;
        JPanel how = new JPanel( new FlowLayout( FlowLayout.LEFT, 8, 0 ) ) ;
        limit.setSnapToTicks( true ) ;
        limit.setMajorTickSpacing( 1 ) ;
        limit.setPreferredSize( new Dimension( 260, limit.getPreferredSize().height ) ) ;
        limit.addChangeListener( e -> group() ) ;
        how.add( new JLabel( "Strict" ) ) ;
        how.add( limit ) ;
        how.add( new JLabel( "Loose" ) ) ;
        how.add( Box.createHorizontalStrut( 10 ) ) ;
        how.add( means ) ;
        head.add( how, BorderLayout.CENTER ) ;

        rows.setLayout( new BoxLayout( rows, BoxLayout.Y_AXIS ) ) ;
        JPanel top = new JPanel( new BorderLayout() ) ;       // keeps a few rows at the top
        top.add( rows, BorderLayout.NORTH ) ;
        JScrollPane sp = new JScrollPane( top ) ;
        sp.setBorder( BorderFactory.createMatteBorder( 1, 0, 1, 0, UiKeys.color( UiKeys.EASEL ) ) ) ;
        sp.getVerticalScrollBar().setUnitIncrement( 24 ) ;

        int marked = model.getBookmarks().size() ;
        clear.setText( marked == 1 ? "Remove the bookmark there is now" : "Remove the " + marked + " bookmarks there are now" ) ;
        if( marked > 0 ) {
            JLabel warning = new JLabel( ( marked == 1 ? "1 stage is" : marked + " stages are" ) + " bookmarked already and left out here. "
                                         + "“Delete bookmarked stages” would delete those along with the duplicates." ) ;
            warning.setForeground( UiKeys.color( UiKeys.WARNING ) ) ;
            head.add( warning, BorderLayout.SOUTH ) ;
            clear.addActionListener( e -> warning.setVisible( !clear.isSelected() ) ) ;
        }
        clear.setVisible( marked > 0 ) ;
        clear.addActionListener( e -> group() ) ;
        JButton cancel = new JButton( "Cancel" ) ;
        cancel.addActionListener( e -> dispose() ) ;
        mark.addActionListener( e -> mark() ) ;
        JPanel foot = new JPanel() ;
        foot.setLayout( new BoxLayout( foot, BoxLayout.X_AXIS ) ) ;
        foot.setBorder( BorderFactory.createEmptyBorder( 10, 18, 14, 18 ) ) ;
        foot.add( count ) ;
        foot.add( Box.createHorizontalStrut( 18 ) ) ;
        foot.add( clear ) ;
        foot.add( Box.createHorizontalGlue() ) ;
        foot.add( cancel ) ;
        foot.add( Box.createHorizontalStrut( 8 ) ) ;
        foot.add( mark ) ;

        JPanel content = new JPanel( new BorderLayout() ) ;
        content.add( head, BorderLayout.NORTH ) ;
        content.add( sp, BorderLayout.CENTER ) ;
        content.add( foot, BorderLayout.SOUTH ) ;
        setContentPane( content ) ;
        getRootPane().setDefaultButton( mark ) ;
        getRootPane().registerKeyboardAction( e -> dispose(), KeyStroke.getKeyStroke( KeyEvent.VK_ESCAPE, 0 ), JComponent.WHEN_IN_FOCUSED_WINDOW ) ;
        setDefaultCloseOperation( DISPOSE_ON_CLOSE ) ;
        setSize( 980, 700 ) ;
        setLocationRelativeTo( owner ) ;
        group() ;
        compare() ;
    }

    @Override
    public void dispose() {
        task.cancel() ;
        super.dispose() ;
    }

    private void compare() {
        List<File> files = model.getStages().stream().map( p -> model.getOpen().file( p ) ).toList() ;
        task.start( "compare", cancelled -> LookAlikes.compare( files, p -> SwingUtilities.invokeLater( () -> {
            if( task.isRunning() ) count.setText( "Comparing the stages… " + (int) ( p * 100 ) + "%" ) ;
        } ), cancelled ), a -> {
            alike = a ;
            group() ;
        }, e -> count.setText( "The stages could not be compared. " + e.getMessage() ) ) ;
    }

    /** Puts the stages in groups again, for the slider's place. */
    private void group() {
        means.setText( "Less than " + new DecimalFormat( "0.##" ).format( LIMITS[limit.getValue()] ) + "% of the painting changed"
                       + ( limit.getValue() >= 5 ? ". Small new details may be missed." : "" ) ) ;
        mark.setEnabled( false ) ;
        mark.setText( "Bookmark" ) ;
        if( alike == null ) return ;
        groups = alike.groups( LIMITS[limit.getValue()] / 100, clear.isSelected() ? Set.of() : new HashSet<>( model.getBookmarks() ) ) ;
        rows.removeAll() ;
        for( List<Integer> g : groups ) {
            JPanel row = new JPanel( new FlowLayout( FlowLayout.LEFT, 6, 6 ) ) ;
            row.setBorder( BorderFactory.createEmptyBorder( 2, 12, 2, 12 ) ) ;
            for( int stage : g ) row.add( new Tile( stage, g ) ) ;
            rows.add( row ) ;
        }
        if( groups.isEmpty() ) {
            JLabel none = new JLabel( "No two neighbouring stages are this much alike. Move the slider towards Loose to find more." ) ;
            none.setBorder( BorderFactory.createEmptyBorder( 24, 18, 24, 18 ) ) ;
            rows.add( none ) ;
        }
        rows.revalidate() ;
        rows.repaint() ;
        int n = duplicates().size() ;
        count.setText( groups.size() + ( groups.size() == 1 ? " group" : " groups" ) ) ;
        mark.setText( n == 0 ? "Bookmark" : n == 1 ? "Bookmark 1 stage" : "Bookmark " + n + " stages" ) ;
        mark.setEnabled( n > 0 ) ;
    }

    /** The stage of a group that stays: the one the user clicked, or the last. */
    private int kept( List<Integer> group ) {
        return group.stream().filter( chosen::contains ).findFirst().orElse( group.get( group.size() - 1 ) ) ;
    }

    /** Every stage that isn't the one kept of its group. */
    List<Integer> duplicates() {
        List<Integer> l = new ArrayList<>() ;
        for( List<Integer> g : groups ) for( int s : g ) if( s != kept( g ) ) l.add( s ) ;
        return l ;
    }

    private void mark() {
        model.bookmark( duplicates(), clear.isSelected() ) ;
        dispose() ;
    }

    private void keep( int stage, List<Integer> group ) {
        chosen.removeAll( group ) ;
        chosen.add( stage ) ;
        rows.repaint() ;
    }

    private final class Tile extends JComponent {
        private final int           stage ;
        private final List<Integer> group ;

        Tile( int stage, List<Integer> group ) {
            this.stage = stage ;
            this.group = group ;
            setPreferredSize( new Dimension( W + 12, H + 32 ) ) ;
            setCursor( Cursor.getPredefinedCursor( Cursor.HAND_CURSOR ) ) ;
            setToolTipText( "Keep this one" ) ;
            addMouseListener( new MouseAdapter() {
                @Override
                public void mousePressed( MouseEvent e ) {
                    if( e.getButton() == MouseEvent.BUTTON1 ) keep( stage, group ) ;
                }
            } ) ;
        }

        @Override
        protected void paintComponent( Graphics g0 ) {
            Graphics2D g = (Graphics2D) g0.create() ;
            g.setRenderingHint( RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON ) ;
            g.setRenderingHint( RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON ) ;
            g.setRenderingHint( RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR ) ;
            boolean keep = kept( group ) == stage ;
            if( keep ) {
                g.setColor( new Color( 0x1F, 0x7A, 0x3D ) ) ;
                g.fillRoundRect( 0, 0, getWidth(), getHeight(), 8, 8 ) ;
            }
            ImageStore.Loaded t = thumbs.get( model.getOpen().file( model.getStages().get( stage ) ), rows::repaint ) ;
            if( t != null && t.image() != null ) {
                BufferedImage i = t.image() ;
                double s = Math.min( W / (double) i.getWidth(), H / (double) i.getHeight() ) ;
                int w = (int) Math.round( i.getWidth() * s ), h = (int) Math.round( i.getHeight() * s ) ;
                g.drawImage( i, ( getWidth() - w ) / 2, 6 + ( H - h ) / 2, w, h, null ) ;
            }
            if( !keep ) Ribbon.paint( g, W + 6, 6, 12 ) ;
            String s = TimeCode.label( model.getStages().get( stage ).time() ) + ( keep ? "  ✓ keep" : "" ) ;
            g.setFont( rows.getFont() ) ;
            FontMetrics f = g.getFontMetrics() ;
            g.setColor( keep ? Color.WHITE : rows.getForeground() ) ;
            g.drawString( s, ( getWidth() - f.stringWidth( s ) ) / 2, H + 9 + f.getAscent() ) ;
            g.dispose() ;
        }
    }
}
