package com.sandy.arttutor.ui.wizard;

import com.formdev.flatlaf.FlatClientProperties ;
import com.sandy.arttutor.core.TimeCode ;
import com.sandy.arttutor.create.Draft ;
import com.sandy.arttutor.create.Draft.Frame ;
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
import javax.swing.Timer ;
import java.awt.BorderLayout ;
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

/** Step 3: every scanned frame as a thumbnail; the user keeps the stages and marks the original and the final painting. */
class FramesStep implements WizardStep {

    private static final int W = 192, H = 108, CELL_W = W + 12, CELL_H = H + 32 ;

    private final Wizard  wizard ;
    private final JPanel  page = new JPanel( new BorderLayout() ) ;
    private final DefaultListModel<Frame> frames = new DefaultListModel<>() ;
    private final JList<Frame> list    = new JList<>( frames ) ;
    private final ImageStore   thumbs  = new ImageStore( W * 2, 1500 ), full = new ImageStore( 0, 8 ) ;
    private final PictureView  preview = new PictureView( full ) ;
    private final JLabel       count   = new JLabel(), when = new JLabel( " " ) ;
    private final JCheckBox    onlyKept = new JCheckBox( "Show only chosen frames" ) ;
    private final JCheckBox    noOriginal = new JCheckBox( "There is no original" ) ;
    private final JToggleButton keep     = new JToggleButton( "Keep as a stage" ) ;
    private final JToggleButton original = new JToggleButton( "Original" ) ;
    private final JToggleButton finished = new JToggleButton( "Final painting" ) ;
    private final JButton[]    nudges ;
    private final LatestTask<File> grab = new LatestTask<>( false ) ;
    private final Timer        settle = new Timer( 220, e -> takeFull() ) ;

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
                if( e.getButton() == MouseEvent.BUTTON1 && i >= 0 && list.getCellBounds( i, i ).contains( e.getPoint() ) ) mark( Mark.KEEP ) ;
            }
        } ) ;
        JScrollPane sp = new JScrollPane( list, ScrollPaneConstants.VERTICAL_SCROLLBAR_ALWAYS, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER ) ;
        sp.setBorder( BorderFactory.createEmptyBorder() ) ;
        sp.getVerticalScrollBar().setUnitIncrement( 24 ) ;

        JPanel top = new JPanel( new FlowLayout( FlowLayout.LEFT, 14, 6 ) ) ;
        top.add( count ) ;
        top.add( onlyKept ) ;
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
        left.add( top, BorderLayout.NORTH ) ;
        left.add( sp, BorderLayout.CENTER ) ;

        button( keep,     Glyph.CHECK,     Mark.KEEP,     'K', "Use this frame as one of the stages" ) ;
        button( original, Glyph.REFERENCE, Mark.ORIGINAL, 'O', "The picture the artist worked from" ) ;
        button( finished, Glyph.FINAL,     Mark.FINAL,    'F', "The finished painting" ) ;
        JPanel marks = new JPanel( new FlowLayout( FlowLayout.LEFT, 8, 4 ) ) ;
        marks.add( keep ) ;
        marks.add( original ) ;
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
        south.add( marks ) ;
        south.add( nudgeText ) ;
        south.add( nudge ) ;
        JPanel right = new JPanel( new BorderLayout() ) ;
        right.add( when, BorderLayout.NORTH ) ;
        right.add( preview, BorderLayout.CENTER ) ;
        right.add( south, BorderLayout.SOUTH ) ;

        UserSplit[] made = { null } ;
        UserSplit split = made[0] = new UserSplit( left, right, () -> NewTutorialWizard.PREFS.putInt( "framesWidth", made[0].getDividerLocation() ) ) ;
        split.setResizeWeight( 0.55 ) ;
        split.setDividerLocation( NewTutorialWizard.PREFS.getInt( "framesWidth", 4 * CELL_W + 20 ) ) ;
        page.add( split, BorderLayout.CENTER ) ;
        page.setBorder( BorderFactory.createEmptyBorder( 0, 12, 0, 12 ) ) ;
    }

    private enum Mark { KEEP, ORIGINAL, FINAL }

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
        return "Click the frames to keep as stages. Then select one frame as the Original (O) and one as the Final painting (F). "
               + "If the video shows no original, tick “There is no original”." ;
    }

    @Override
    public void cancel() {
        settle.stop() ;
        grab.cancel() ;
    }

    @Override
    public void enter() {
        fill() ;
        list.requestFocusInWindow() ;
    }

    private void fill() {
        Draft d = wizard.draft() ;
        Frame was = list.getSelectedValue() ;
        String[] n = d.thumbDir().list( ( dir, s ) -> s.endsWith( ".jpg" ) ) ;
        int total = n == null ? 0 : n.length ;
        frames.clear() ;
        java.util.List<Frame> l = new java.util.ArrayList<>() ;
        for( int i = 0; i < total; i++ ) {
            Frame f = d.frame( i ) ;
            if( !onlyKept.isSelected() || f.isUsed() ) l.add( f ) ;
        }
        frames.addAll( l ) ;
        int at = was == null ? -1 : l.indexOf( was ) ;
        if( !l.isEmpty() ) {
            list.setSelectedIndex( Math.max( 0, at ) ) ;
            list.ensureIndexIsVisible( Math.max( 0, at ) ) ;
        }
        showSelected() ;
    }

    private void mark( Mark m ) {
        Frame f = list.getSelectedValue() ;
        if( f == null ) return ;
        switch( m ) {
            case KEEP     -> f.keep = !f.keep ;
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
        if( big.isFile() ) {
            preview.setFile( big ) ;
            return ;
        }
        if( !isMoved( f ) ) preview.setFile( wizard.draft().thumb( f.index ) ) ;   // the small one until the full size is here
        settle.restart() ;
    }

    private void showMarks( Frame f ) {
        Draft d = wizard.draft() ;
        for( JToggleButton b : new JToggleButton[]{ keep, original, finished } ) b.setEnabled( f != null ) ;
        for( JButton b : nudges ) b.setEnabled( f != null ) ;
        keep.setSelected( f != null && f.keep ) ;
        original.setSelected( f != null && f.reference ) ;
        finished.setSelected( f != null && f.finished ) ;
        noOriginal.setSelected( d.isNoReference() ) ;
        int n = d.stages().size() ;
        count.setText( n + ( n == 1 ? " stage kept" : " stages kept" ) + "  ·  original " + ( d.isNoReference() ? "none" : d.reference() == null ? "not marked" : "at " + TimeCode.label( d.reference().time ) )
                       + "  ·  final " + ( d.finished() == null ? "not marked" : "at " + TimeCode.label( d.finished().time ) ) ) ;
    }

    /** Takes the selected frame at full size, for a proper look. */
    private void takeFull() {
        Frame f = list.getSelectedValue() ;
        Draft d = wizard.draft() ;
        if( f == null || d == null ) return ;
        double t = f.time ;
        File png = d.fullFrame( t ), video = d.videoFile() ;
        grab.start( t, cancelled -> {
            if( !png.isFile() ) Video.grab( video, t, png, cancelled ) ;
            return png ;
        }, file -> {
            if( f == list.getSelectedValue() && f.time == t ) preview.setFile( file ) ;
            list.repaint() ;
        }, e -> preview.setMessage( "This frame could not be taken.\n" + e.getMessage() ) ) ;
    }

    private boolean isMoved( Frame f ) {
        return f.time != TimeCode.round( f.index * wizard.draft().interval() ) ;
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
            String s = TimeCode.label( frame.time )
                       + ( frame.keep ? "  ✓ keep" : "" ) + ( frame.reference ? "  ORIGINAL" : "" ) + ( frame.finished ? "  FINAL" : "" ) ;
            FontMetrics f = g.getFontMetrics() ;
            g.setColor( text ) ;
            g.drawString( s, Math.max( 6, ( CELL_W - f.stringWidth( s ) ) / 2 ), H + 9 + f.getAscent() ) ;
        }
    }
}
