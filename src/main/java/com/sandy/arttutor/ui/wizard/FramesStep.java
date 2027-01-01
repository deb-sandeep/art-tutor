package com.sandy.arttutor.ui.wizard;

import com.formdev.flatlaf.FlatClientProperties ;
import com.sandy.arttutor.core.Quad ;
import com.sandy.arttutor.core.TimeCode ;
import com.sandy.arttutor.create.Draft ;
import com.sandy.arttutor.create.Draft.Frame ;
import com.sandy.arttutor.image.HandFinder ;
import com.sandy.arttutor.image.Pictures ;
import com.sandy.arttutor.media.Video ;
import com.sandy.arttutor.ui.common.Icons ;
import com.sandy.arttutor.ui.common.Icons.Glyph ;
import com.sandy.arttutor.ui.common.ImageStore ;
import com.sandy.arttutor.ui.common.LatestTask ;
import com.sandy.arttutor.ui.common.PictureView ;
import com.sandy.arttutor.ui.common.UserSplit ;
import com.sandy.arttutor.ui.theme.UiKeys ;

import javax.swing.AbstractAction ;
import javax.swing.BorderFactory ;
import javax.swing.Box ;
import javax.swing.BoxLayout ;
import javax.swing.DefaultListModel ;
import javax.swing.JButton ;
import javax.swing.JCheckBox ;
import javax.swing.JComponent ;
import javax.swing.JLabel ;
import javax.swing.JList ;
import javax.swing.JPanel ;
import javax.swing.JScrollPane ;
import javax.swing.JToggleButton ;
import javax.swing.KeyStroke ;
import javax.swing.ListCellRenderer ;
import javax.swing.ListSelectionModel ;
import javax.swing.ScrollPaneConstants ;
import javax.swing.SwingUtilities ;
import javax.swing.Timer ;
import java.awt.BorderLayout ;
import java.awt.CardLayout ;
import java.awt.Color ;
import java.awt.Component ;
import java.awt.FlowLayout ;
import java.awt.FontMetrics ;
import java.awt.Graphics ;
import java.awt.Graphics2D ;
import java.awt.RenderingHints ;
import java.awt.event.ActionEvent ;
import java.awt.event.MouseAdapter ;
import java.awt.event.MouseEvent ;
import java.awt.image.BufferedImage ;
import java.io.File ;
import java.nio.file.Files ;
import java.util.ArrayList ;
import java.util.Arrays ;
import java.util.Collections ;
import java.util.Comparator ;
import java.util.HashMap ;
import java.util.List ;
import java.util.Map ;
import java.util.concurrent.CancellationException ;
import java.util.function.BooleanSupplier ;

/**
 * Step 3: every scanned frame as a thumbnail; the user keeps the stages and
 * marks the original and the final painting. Once the user has shown where
 * the painting is, the app marks the frames with no hand or brush over it
 * and can suggest which to keep.
 */
class FramesStep implements WizardStep {

    private static final int W = 192, H = 108, CELL_W = W + 12, CELL_H = H + 32 ;
    private static final int MOST_SUGGESTED = 60 ;
    private static final double FINE = 0.2 ;                       // seconds between the frames looked at for a clear one nearby
    private static final int[] REACH = { 6, 20 } ;                 // how far to look, in seconds

    private final Wizard  wizard ;
    private final JPanel  page = new JPanel( new BorderLayout() ) ;
    private final DefaultListModel<Frame> frames = new DefaultListModel<>() ;
    private final JList<Frame> list    = new JList<>( frames ) ;
    private final ImageStore   thumbs  = new ImageStore( W * 2, 1500 ), full = new ImageStore( 0, 8 ) ;
    private final PictureView  preview = new PictureView( full ) ;
    private final JLabel       count   = new JLabel(), when = new JLabel( " " ) ;
    private final JCheckBox    onlyKept = new JCheckBox( "Show only chosen frames" ) ;
    private final JCheckBox    noOriginal = new JCheckBox( "There is no original" ) ;
    private final JButton      all  = new JButton( "Select all" ), none = new JButton( "Unselect all" ), undo = new JButton( "Undo" ) ;
    private List<Frame>        before ;                            // what was kept before all or none were; null if there is nothing to undo
    private final JToggleButton keep     = new JToggleButton( "Keep as a stage" ) ;
    private final JToggleButton original = new JToggleButton( "Original" ) ;
    private final JToggleButton sketch   = new JToggleButton( "Sketch" ) ;
    private final JToggleButton finished = new JToggleButton( "Final painting" ) ;
    private final JButton[]    nudges ;
    private final JToggleButton corners   = new JToggleButton( "Mark the painting…" ) ;
    private final JCheckBox    onlyClear  = new JCheckBox( "Show only clear frames" ) ;
    private final JButton      suggest    = new JButton( SUGGEST ) ;
    private final JLabel       found      = new JLabel() ;
    private final JButton      nearest    = new JButton( "Find nearest clear frame" ) ;
    private final JButton      useCorners = new JButton( "Use these corners" ) ;
    private final CropCanvas   canvas     = new CropCanvas( this::cornersMoved ) ;
    private final CardLayout   views      = new CardLayout(), tools = new CardLayout() ;
    private final JPanel       view       = new JPanel( views ), tool = new JPanel( tools ) ;
    private Quad               marked ;                            // the corners being set
    private HandFinder         hands ;                             // null until every frame has been looked at
    private final Map<Double, Boolean> clear = new HashMap<>() ;   // by time: whether nothing lies over the painting
    private List<Frame>        suggested = List.of() ;             // what the last suggestion kept, to undo it
    private final LatestTask<HandFinder> look = new LatestTask<>( false ) ;
    private final LatestTask<Double>     seek = new LatestTask<>( false ) ;
    private final LatestTask<Grabbed>    grab = new LatestTask<>( false ) ;
    private final Timer        settle = new Timer( 220, e -> takeFull() ) ;

    private static final String SUGGEST = "Suggest frames", UNDO = "Undo suggestions" ;

    /** @param isClear null if it isn't known */
    private record Grabbed( File file, Boolean isClear ) {}

    FramesStep( Wizard wizard ) {
        this.wizard = wizard ;
        settle.setRepeats( false ) ;
        list.setLayoutOrientation( JList.HORIZONTAL_WRAP ) ;
        list.setVisibleRowCount( -1 ) ;
        list.setFixedCellWidth( CELL_W ) ;
        list.setFixedCellHeight( CELL_H ) ;
        list.setSelectionMode( ListSelectionModel.SINGLE_SELECTION ) ;
        list.setCellRenderer( new Cell() ) ;
        list.addListSelectionListener( e -> { if( !e.getValueIsAdjusting() ) showSelected() ; } ) ;
        list.addMouseListener( new MouseAdapter() {
            @Override
            public void mouseClicked( MouseEvent e ) {
                int i = list.locationToIndex( e.getPoint() ) ;
                if( e.getButton() == MouseEvent.BUTTON1 && i >= 0 && list.getCellBounds( i, i ).contains( e.getPoint() ) && !corners.isSelected() ) mark( Mark.KEEP ) ;
            }
        } ) ;
        JScrollPane sp = new JScrollPane( list, ScrollPaneConstants.VERTICAL_SCROLLBAR_ALWAYS, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER ) ;
        sp.setBorder( BorderFactory.createEmptyBorder() ) ;
        sp.getVerticalScrollBar().setUnitIncrement( 24 ) ;

        JPanel top = new JPanel( new FlowLayout( FlowLayout.LEFT, 14, 6 ) ) ;
        top.add( count ) ;
        top.add( noOriginal ) ;
        noOriginal.setToolTipText( "Tick this if the video never shows the picture the artist worked from" ) ;
        noOriginal.addActionListener( e -> {
            wizard.draft().setNoReference( noOriginal.isSelected() ) ;
            if( onlyKept.isSelected() ) fill() ;
            list.repaint() ;
            showMarks( list.getSelectedValue() ) ;
            wizard.changed() ;
        } ) ;
        onlyKept.addActionListener( e -> fill() ) ;
        JPanel left = new JPanel( new BorderLayout() ) ;
        JPanel bars = new JPanel( new java.awt.GridLayout( 3, 1 ) ), choosing = new JPanel( new FlowLayout( FlowLayout.LEFT, 14, 4 ) ), helper = new JPanel( new FlowLayout( FlowLayout.LEFT, 14, 4 ) ) ;
        helper.add( corners ) ;
        helper.add( suggest ) ;
        helper.add( found ) ;
        bars.add( top ) ;
        bars.add( helper ) ;
        bars.add( choosing ) ;
        for( JComponent c : new JComponent[]{ all, none, undo, onlyKept, onlyClear } ) choosing.add( c ) ;
        all.setToolTipText( "Keeps every frame shown here as a stage, except the original and the final painting" ) ;
        none.setToolTipText( "Keeps no frames as stages. The original, the sketch and the final painting stay marked." ) ;
        undo.setToolTipText( "Brings back the frames that were kept before" ) ;
        for( JButton b : new JButton[]{ all, none, undo } ) b.setFocusable( false ) ;
        all.addActionListener( e -> keepAll( true ) ) ;
        none.addActionListener( e -> keepAll( false ) ) ;
        undo.addActionListener( e -> undoAll() ) ;
        corners.setFocusable( false ) ;
        corners.setToolTipText( "Show the app where the painting is, so that it can tell which frames have a hand or brush over it" ) ;
        corners.addActionListener( e -> showCorners() ) ;
        onlyClear.setToolTipText( "Hides frames with a hand or brush over the painting, except those you have chosen" ) ;
        onlyClear.addActionListener( e -> fill() ) ;
        suggest.setToolTipText( "Keeps clear frames where the painting has visibly changed. Frames you have chosen stay." ) ;
        suggest.addActionListener( e -> suggest() ) ;
        nearest.setFocusable( false ) ;
        nearest.setToolTipText( "Moves this frame to the closest moment with no hand or brush over the painting" ) ;
        nearest.addActionListener( e -> findNearest() ) ;
        left.add( bars, BorderLayout.NORTH ) ;
        left.add( sp, BorderLayout.CENTER ) ;

        button( keep,     Glyph.CHECK,     Mark.KEEP,     'K', "Use this frame as one of the stages" ) ;
        button( original, Glyph.REFERENCE, Mark.ORIGINAL, 'O', "The picture the artist worked from" ) ;
        button( sketch,   Glyph.SKETCH,    Mark.SKETCH,   'S', "The drawing before any paint, if the video shows it; it is one of the stages too" ) ;
        button( finished, Glyph.FINAL,     Mark.FINAL,    'F', "The finished painting" ) ;
        JPanel marks = new JPanel( new FlowLayout( FlowLayout.LEFT, 8, 4 ) ) ;
        JPanel keeping = new JPanel( new FlowLayout( FlowLayout.LEFT, 8, 4 ) ) ;
        keeping.setAlignmentX( 0 ) ;
        keeping.add( keep ) ;
        marks.add( original ) ;
        marks.add( sketch ) ;
        marks.add( finished ) ;
        JPanel nudge = new JPanel( new FlowLayout( FlowLayout.LEFT, 6, 4 ) ) ;
        JPanel nudgeText = new JPanel( new FlowLayout( FlowLayout.LEFT, 8, 4 ) ) ;
        nudgeText.add( new JLabel( "Hand or brush in the way? Move this frame by:" ) ) ;
        nudgeText.setAlignmentX( 0 ) ;
        nudges = new JButton[]{ nudger( "−1 s", -1 ), nudger( "−0.2 s", -0.2 ), nudger( "+0.2 s", 0.2 ), nudger( "+1 s", 1 ) } ;
        for( JButton b : nudges ) nudge.add( b ) ;
        when.setBorder( BorderFactory.createEmptyBorder( 6, 8, 6, 8 ) ) ;
        when.putClientProperty( FlatClientProperties.STYLE_CLASS, "h4" ) ;
        JPanel south = new JPanel() ;
        south.setLayout( new BoxLayout( south, BoxLayout.Y_AXIS ) ) ;
        marks.setAlignmentX( 0 ) ;
        nudge.setAlignmentX( 0 ) ;
        south.add( Box.createVerticalStrut( 4 ) ) ;
        south.add( keeping ) ;
        south.add( marks ) ;
        south.add( nudgeText ) ;
        south.add( nudge ) ;
        JPanel near = new JPanel( new FlowLayout( FlowLayout.LEFT, 6, 4 ) ) ;
        near.setAlignmentX( 0 ) ;
        near.add( nearest ) ;
        south.add( near ) ;
        JPanel setting = new JPanel( new FlowLayout( FlowLayout.LEFT, 8, 4 ) ) ;
        JButton cancel = new JButton( "Cancel" ) ;
        useCorners.addActionListener( e -> useCorners() ) ;
        cancel.addActionListener( e -> { corners.setSelected( false ) ; showCorners() ; } ) ;
        setting.add( new JLabel( "<html>Drag the four corners to the edges of the painting.<br>If its edges are hidden here, click another frame.</html>" ) ) ;
        setting.add( useCorners ) ;
        setting.add( cancel ) ;
        view.add( preview, "picture" ) ;
        view.add( canvas, "corners" ) ;
        tool.add( south, "picture" ) ;
        tool.add( setting, "corners" ) ;
        JPanel right = new JPanel( new BorderLayout() ) ;
        right.add( when, BorderLayout.NORTH ) ;
        right.add( view, BorderLayout.CENTER ) ;
        right.add( tool, BorderLayout.SOUTH ) ;

        UserSplit[] made = { null } ;
        UserSplit split = made[0] = new UserSplit( left, right, () -> NewTutorialWizard.PREFS.putInt( "framesWidth", made[0].getDividerLocation() ) ) ;
        split.setResizeWeight( 0.55 ) ;
        split.setDividerLocation( NewTutorialWizard.PREFS.getInt( "framesWidth", 4 * CELL_W + 20 ) ) ;
        page.add( split, BorderLayout.CENTER ) ;
        page.setBorder( BorderFactory.createEmptyBorder( 0, 12, 0, 12 ) ) ;
    }

    private enum Mark { KEEP, ORIGINAL, SKETCH, FINAL }

    private void button( JToggleButton b, Glyph g, Mark m, char key, String tip ) {
        b.setIcon( Icons.of( g ) ) ;
        b.setToolTipText( tip + " (" + key + ")" ) ;
        b.setFocusable( false ) ;
        b.addActionListener( e -> mark( m ) ) ;
        list.getInputMap().put( KeyStroke.getKeyStroke( key, 0 ), m ) ;
        list.getActionMap().put( m, new AbstractAction() {
            @Override
            public void actionPerformed( ActionEvent e ) {
                mark( m ) ;
            }
        } ) ;
    }

    private JButton nudger( String text, double by ) {
        JButton b = new JButton( text ) ;
        b.setFocusable( false ) ;
        b.addActionListener( e -> nudge( by ) ) ;
        return b ;
    }

    @Override public String     name()      { return "Frames" ; }
    @Override public JComponent component() { return page ; }
    @Override public String     blocked()   { return wizard.draft() == null ? "" : wizard.draft().missingPicks() ; }

    @Override
    public String help() {
        return "Click the frames to keep as stages, or mark the painting and let the app suggest them. Then mark the Original (O), the Sketch (S) if there is one, and the Final painting (F)." ;
    }

    @Override
    public void cancel() {
        settle.stop() ;
        grab.cancel() ;
        seek.cancel() ;
        look.cancel() ;
        hands     = null ;               // large, and quickly made again
        suggested = List.of() ;
        before    = null ;
    }

    @Override
    public void enter() {
        corners.setSelected( false ) ;
        showCorners() ;
        clear.clear() ;
        before = null ;
        fill() ;
        lookForHands() ;
        list.requestFocusInWindow() ;
    }

    // ---------------- Hands ----------------

    /** Turns setting the painting's corners on or off, as the button says. */
    private void showCorners() {
        boolean on = corners.isSelected() ;
        marked = on ? wizard.draft().area() : null ;
        useCorners.setEnabled( marked != null ) ;
        views.show( view, on ? "corners" : "picture" ) ;
        tools.show( tool, on ? "corners" : "picture" ) ;
        if( !on ) canvas.show( null, null ) ;
        showSelected() ;
    }

    private void cornersMoved( Quad q ) {
        marked = q ;
        useCorners.setEnabled( true ) ;
    }

    private void useCorners() {
        Frame f = list.getSelectedValue() ;
        if( f == null || marked == null ) return ;
        wizard.draft().setArea( marked, f.time ) ;
        wizard.changed() ;
        corners.setSelected( false ) ;
        showCorners() ;
        lookForHands() ;
    }

    /** The painting's corners in a picture of this width; the user set them in a full-size frame. */
    private static Quad scaled( Quad q, double by ) {
        return Quad.of( q.corners().stream().map( p -> new com.sandy.arttutor.core.Pt( p.x() * by, p.y() * by ) ).toList() ) ;
    }

    /** Looks at every scanned frame, if it is known where the painting is. */
    private void lookForHands() {
        Draft d = wizard.draft() ;
        look.cancel() ;
        hands     = null ;
        suggested = List.of() ;
        clear.clear() ;
        showHands( -1 ) ;
        if( d.area() == null ) return ;
        Quad q = d.area() ;
        File whole = d.fullFrame( d.areaTime() ), video = d.videoFile() ;
        double areaTime = d.areaTime(), interval = d.interval() ;
        List<File> files = new ArrayList<>() ;
        for( int i = 0; d.thumb( i ).isFile(); i++ ) files.add( d.thumb( i ) ) ;
        showHands( 0 ) ;
        int[] shown = { 0 } ;
        look.start( "look", cancelled -> {
            if( !whole.isFile() ) Video.grab( video, areaTime, whole, cancelled ) ;
            Quad small = scaled( q, Pictures.read( files.get( 0 ) ).getWidth() / (double) Pictures.read( whole ).getWidth() ) ;
            List<HandFinder.Sample> l = new ArrayList<>() ;
            for( int i = 0; i < files.size(); i++ ) l.add( new HandFinder.Sample( TimeCode.round( i * interval ), files.get( i ), small ) ) ;
            return HandFinder.look( l, p -> SwingUtilities.invokeLater( () -> {
                int percent = (int) ( p * 100 ) ;
                if( look.isRunning() && percent > shown[0] ) showHands( shown[0] = percent ) ;
            } ), cancelled ) ;
        }, h -> {
            hands = h ;
            for( int i = 0; i < h.size(); i++ ) clear.put( h.time( i ), h.isClear( i ) ) ;
            showHands( -1 ) ;
            if( onlyClear.isSelected() ) fill() ;
            else showMarks( list.getSelectedValue() ) ;
            list.repaint() ;
        }, e -> {
            showHands( -1 ) ;
            found.setText( "The frames could not be checked. " + e.getMessage() ) ;
        } ) ;
    }

    /** @param percent how far looking has got; negative if it isn't under way */
    private void showHands( int percent ) {
        long n = clear.values().stream().filter( c -> c ).count() ;
        corners.setText( wizard.draft().area() == null ? "Mark the painting…" : "Change the corners…" ) ;
        onlyClear.setEnabled( hands != null ) ;
        suggest.setEnabled( hands != null ) ;
        suggest.setText( suggested.isEmpty() ? SUGGEST : UNDO ) ;
        found.setText( percent >= 0 ? "Looking for hands… " + percent + "%"
                       : hands != null ? n + " of " + hands.size() + " frames are clear" : "" ) ;
    }

    private void suggest() {
        if( hands == null ) return ;
        before = null ;
        Draft d = wizard.draft() ;
        if( suggested.isEmpty() ) {
            List<Integer> kept = new ArrayList<>() ;
            for( int i = 0; i < hands.size(); i++ ) if( d.frame( i ).isStage() ) kept.add( i ) ;
            List<Frame> l = new ArrayList<>() ;
            for( int i : hands.suggest( kept, MOST_SUGGESTED ) ) {
                Frame f = d.frame( i ) ;
                if( f.isUsed() || isMoved( f ) ) continue ;
                f.keep = true ;
                l.add( f ) ;
            }
            suggested = l ;
            if( l.isEmpty() ) found.setText( "No more frames to suggest" ) ;
        }
        else {
            for( Frame f : suggested ) f.keep = false ;
            suggested = List.of() ;
        }
        suggest.setText( suggested.isEmpty() ? SUGGEST : UNDO ) ;
        if( onlyKept.isSelected() || onlyClear.isSelected() ) fill() ;
        list.repaint() ;
        showMarks( list.getSelectedValue() ) ;
        wizard.changed() ;
    }

    /** Looks through the moments around the selected frame, closest first, for one with nothing over the painting. */
    private void findNearest() {
        Frame f = list.getSelectedValue() ;
        Draft d = wizard.draft() ;
        if( f == null || hands == null ) return ;
        HandFinder h = hands ;
        double at = f.time, end = d.source().duration() - 0.2 ;
        Quad q = d.area() ;
        File whole = d.fullFrame( d.areaTime() ), video = d.videoFile(), dir = new File( d.workDir(), "near" ) ;
        grab.cancel() ;
        wizard.busy( "Looking for a clear frame nearby…", -1 ) ;
        nearest.setEnabled( false ) ;
        seek.start( at, cancelled -> {
            double width = Pictures.read( whole ).getWidth() ;
            for( int reach : REACH ) {
                Double t = nearest( h, video, q, width, at, Math.max( 0, at - reach ), Math.min( end, at + reach ), dir, cancelled ) ;
                if( t != null ) return t ;
            }
            return null ;
        }, t -> {
            if( t != null ) {
                f.moveTo( t ) ;
                clear.put( f.time, true ) ;
            }
            wizard.idle( t == null ? "There is no clear frame within " + REACH[REACH.length - 1] + " seconds of this one." : null ) ;
            showSelected() ;
            list.repaint() ;
        }, e -> {
            wizard.idle( "The video could not be searched. " + e.getMessage() ) ;
            showSelected() ;
        } ) ;
    }

    private static Double nearest( HandFinder h, File video, Quad q, double width, double at, double from, double to, File dir,
                                   BooleanSupplier cancelled ) throws java.io.IOException {
        empty( dir ) ;
        try {
            Video.scanPart( video, from, to - from, FINE, dir, cancelled ) ;
            File[] files = dir.listFiles( ( x, n ) -> n.endsWith( ".jpg" ) ) ;
            if( files == null ) return null ;
            Arrays.sort( files ) ;
            List<Integer> order = new ArrayList<>() ;
            for( int i = 0; i < files.length; i++ ) order.add( i ) ;
            order.sort( Comparator.comparingDouble( i -> Math.abs( from + i * FINE - at ) ) ) ;
            for( int i : order ) {
                if( cancelled.getAsBoolean() ) throw new CancellationException() ;
                double t = TimeCode.round( from + i * FINE ) ;
                BufferedImage p = Pictures.read( files[i] ) ;
                if( t != at && t <= to && h.isClear( p, scaled( q, p.getWidth() / width ), t ) ) return t ;
            }
            return null ;
        }
        finally {
            empty( dir ) ;
        }
    }

    private static void empty( File dir ) throws java.io.IOException {
        File[] old = dir.listFiles() ;
        if( old != null ) for( File f : old ) Files.deleteIfExists( f.toPath() ) ;
        Files.deleteIfExists( dir.toPath() ) ;
    }

    // ---------------- Frames ----------------

    private void fill() {
        Draft d = wizard.draft() ;
        Frame was = list.getSelectedValue() ;
        String[] n = d.thumbDir().list( ( dir, s ) -> s.endsWith( ".jpg" ) ) ;
        int total = n == null ? 0 : n.length ;
        frames.clear() ;
        java.util.List<Frame> l = new java.util.ArrayList<>() ;
        for( int i = 0; i < total; i++ ) {
            Frame f = d.frame( i ) ;
            boolean hidden = onlyKept.isSelected() && !f.isUsed()
                             || onlyClear.isSelected() && hands != null && !f.isUsed() && !Boolean.TRUE.equals( clear.get( f.time ) ) ;
            if( !hidden ) l.add( f ) ;
        }
        frames.addAll( l ) ;
        int at = was == null ? -1 : l.indexOf( was ) ;
        if( !l.isEmpty() ) {
            list.setSelectedIndex( Math.max( 0, at ) ) ;
            list.ensureIndexIsVisible( Math.max( 0, at ) ) ;
        }
        showSelected() ;
    }

    /** Keeps every frame shown, or none at all. */
    private void keepAll( boolean b ) {
        before = wizard.draft().kept() ;
        for( Frame f : b ? Collections.list( frames.elements() ) : before ) f.keep = b && ( f.keep || !f.isUsed() ) ;
        keptChanged() ;
    }

    private void undoAll() {
        for( Frame f : wizard.draft().kept() ) f.keep = false ;
        for( Frame f : before ) f.keep = true ;
        before = null ;
        keptChanged() ;
    }

    private void keptChanged() {
        suggested = List.of() ;                    // no longer what undoing them would take away
        suggest.setText( SUGGEST ) ;
        if( onlyKept.isSelected() || onlyClear.isSelected() ) fill() ;
        list.repaint() ;
        showMarks( list.getSelectedValue() ) ;
        wizard.changed() ;
    }

    private void mark( Mark m ) {
        Frame f = list.getSelectedValue() ;
        if( f == null || corners.isSelected() ) return ;
        before = null ;                            // undoing would lose this
        switch( m ) {
            case KEEP     -> { if( !f.sketch ) f.keep = !f.keep ; }        // the sketch always is one
            case SKETCH   -> wizard.draft().toggleSketch( f ) ;
            // The click that selected it also kept it; usually it isn't a stage too. K keeps it as well.
            case ORIGINAL -> { wizard.draft().toggleReference( f ) ; f.keep = false ; }
            case FINAL    -> { wizard.draft().toggleFinished( f ) ;  f.keep = false ; }
        }
        list.repaint() ;
        showMarks( f ) ;
        wizard.changed() ;
    }

    private void nudge( double by ) {
        Frame f = list.getSelectedValue() ;
        if( f == null ) return ;
        double t = TimeCode.round( f.time + by ) ;
        if( t == f.time || t > wizard.draft().source().duration() - 0.2 ) return ;
        f.moveTo( t ) ;
        wizard.changed() ;
        showSelected() ;
        settle.stop() ;
        takeFull() ;
    }

    private void showSelected() {
        Frame f = list.getSelectedValue() ;
        grab.cancel() ;
        settle.stop() ;
        showMarks( f ) ;
        if( f == null ) {
            preview.setMessage( "No frame selected" ) ;
            when.setText( " " ) ;
            return ;
        }
        when.setText( "At " + TimeCode.label( f.time ) ) ;
        File big = wizard.draft().fullFrame( f.time ) ;
        if( corners.isSelected() ) {
            ImageStore.Loaded l = big.isFile() ? full.get( big, this::showSelected ) : null ;
            BufferedImage i = l == null ? null : l.image() ;
            canvas.show( i, i == null ? null : marked != null ? marked
                            : Quad.rect( i.getWidth() * 0.2, i.getHeight() * 0.2, i.getWidth() * 0.6, i.getHeight() * 0.6 ) ) ;
            if( !big.isFile() ) settle.restart() ;
            return ;
        }
        if( big.isFile() && ( hands == null || clear.containsKey( f.time ) ) ) {
            preview.setFile( big ) ;
            return ;
        }
        if( !isMoved( f ) ) preview.setFile( wizard.draft().thumb( f.index ) ) ;   // the small one until the full size is here
        settle.restart() ;
    }

    private void showMarks( Frame f ) {
        Draft d = wizard.draft() ;
        for( JToggleButton b : new JToggleButton[]{ keep, original, sketch, finished } ) b.setEnabled( f != null ) ;
        for( JButton b : nudges ) b.setEnabled( f != null ) ;
        nearest.setEnabled( f != null && hands != null && !seek.isRunning() && !Boolean.TRUE.equals( clear.get( f.time ) ) ) ;
        keep.setSelected( f != null && f.isStage() ) ;
        if( f != null && f.sketch ) keep.setEnabled( false ) ;
        sketch.setSelected( f != null && f.sketch ) ;
        original.setSelected( f != null && f.reference ) ;
        finished.setSelected( f != null && f.finished ) ;
        noOriginal.setSelected( d.isNoReference() ) ;
        int n = d.stages().size() ;
        boolean setting = corners.isSelected() ;
        all.setEnabled( !setting && Collections.list( frames.elements() ).stream().anyMatch( x -> !x.isUsed() ) ) ;
        none.setEnabled( !setting && !d.kept().isEmpty() ) ;
        undo.setEnabled( !setting && before != null ) ;
        count.setText( n + ( n == 1 ? " stage kept" : " stages kept" ) + "  ·  original " + ( d.isNoReference() ? "none" : d.reference() == null ? "not marked" : "at " + TimeCode.label( d.reference().time ) )
                       + "  ·  sketch " + ( d.sketch() == null ? "not marked" : "at " + TimeCode.label( d.sketch().time ) )
                       + "  ·  final " + ( d.finished() == null ? "not marked" : "at " + TimeCode.label( d.finished().time ) ) ) ;
    }

    /** Takes the selected frame at full size, for a proper look. */
    private void takeFull() {
        Frame f = list.getSelectedValue() ;
        Draft d = wizard.draft() ;
        if( f == null || d == null ) return ;
        double t = f.time ;
        File png = d.fullFrame( t ), video = d.videoFile() ;
        HandFinder h = clear.containsKey( t ) ? null : hands ;
        Quad q = d.area() ;
        File whole = d.fullFrame( d.areaTime() ) ;
        grab.start( t, cancelled -> {
            if( !png.isFile() ) Video.grab( video, t, png, cancelled ) ;
            if( h == null ) return new Grabbed( png, null ) ;
            BufferedImage p = Pictures.toWidth( Pictures.read( png ), Video.THUMB_WIDTH ) ;     // as the others were
            return new Grabbed( png, h.isClear( p, scaled( q, p.getWidth() / (double) Pictures.read( whole ).getWidth() ), t ) ) ;
        }, g -> {
            if( g.isClear() != null && h == hands ) clear.put( t, g.isClear() ) ;
            if( f == list.getSelectedValue() && f.time == t ) {
                if( corners.isSelected() ) showSelected() ;
                else {
                    preview.setFile( g.file() ) ;
                    showMarks( f ) ;
                }
            }
            list.repaint() ;
        }, e -> preview.setMessage( "This frame could not be taken.\n" + e.getMessage() ) ) ;
    }

    private boolean isMoved( Frame f ) {
        return f.time != TimeCode.round( f.index * wizard.draft().interval() ) ;
    }

    /** A small label in the corner of a thumbnail. */
    private static void badge( Graphics2D g, String s, boolean good ) {
        FontMetrics f = g.getFontMetrics() ;
        int w = f.stringWidth( s ) + 10, x = CELL_W - 10 - w ;
        g.setColor( good ? new Color( 0x1F, 0x7A, 0x3D, 225 ) : new Color( 0, 0, 0, 150 ) ) ;
        g.fillRoundRect( x, 10, w, f.getHeight() + 2, 8, 8 ) ;
        g.setColor( Color.WHITE ) ;
        g.drawString( s, x + 5, 11 + f.getAscent() ) ;
    }

    private final class Cell extends JComponent implements ListCellRenderer<Frame> {
        private Frame   frame ;
        private boolean selected ;

        @Override
        public Component getListCellRendererComponent( JList<? extends Frame> l, Frame f, int index, boolean sel, boolean focus ) {
            frame    = f ;
            selected = sel ;
            setFont( l.getFont() ) ;
            return this ;
        }

        @Override
        protected void paintComponent( Graphics g0 ) {
            Graphics2D g = (Graphics2D) g0 ;
            g.setRenderingHint( RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON ) ;
            g.setRenderingHint( RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON ) ;
            g.setRenderingHint( RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR ) ;
            Color chosen = UiKeys.color( UiKeys.CHOSEN ), text = list.getForeground() ;
            if( frame.isUsed() ) {
                g.setColor( chosen ) ;
                g.fillRoundRect( 2, 2, CELL_W - 4, CELL_H - 4, 8, 8 ) ;
                text = UiKeys.color( UiKeys.CHOSEN_TEXT ) ;
            }
            if( selected ) {
                g.setColor( list.getSelectionBackground() ) ;
                g.setStroke( new java.awt.BasicStroke( 2f ) ) ;
                g.drawRoundRect( 1, 1, CELL_W - 3, CELL_H - 3, 9, 9 ) ;
            }
            File big = wizard.draft().fullFrame( frame.time ) ;
            ImageStore.Loaded t = !isMoved( frame ) ? thumbs.get( wizard.draft().thumb( frame.index ), list::repaint )
                                  : big.isFile() ? thumbs.get( big, list::repaint ) : null ;
            if( t != null && t.image() != null ) {
                BufferedImage i = t.image() ;
                double s = Math.min( W / (double) i.getWidth(), H / (double) i.getHeight() ) ;
                int w = (int) Math.round( i.getWidth() * s ), h = (int) Math.round( i.getHeight() * s ) ;
                g.drawImage( i, ( CELL_W - w ) / 2, 6 + ( H - h ) / 2, w, h, null ) ;
            }
            Boolean c = clear.get( frame.time ) ;
            if( c != null && !frame.reference && !frame.finished ) badge( g, c ? "clear" : "not clear", c ) ;
            String s = TimeCode.label( frame.time )
                       + ( frame.keep ? "  ✓ keep" : "" ) + ( frame.reference ? "  ORIGINAL" : "" ) + ( frame.sketch ? "  SKETCH" : "" ) + ( frame.finished ? "  FINAL" : "" ) ;
            FontMetrics f = g.getFontMetrics() ;
            g.setColor( text ) ;
            g.drawString( s, Math.max( 6, ( CELL_W - f.stringWidth( s ) ) / 2 ), H + 9 + f.getAscent() ) ;
        }
    }
}
