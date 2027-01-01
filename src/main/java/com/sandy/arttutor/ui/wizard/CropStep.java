package com.sandy.arttutor.ui.wizard;

import com.formdev.flatlaf.FlatClientProperties ;
import com.sandy.arttutor.core.Quad ;
import com.sandy.arttutor.core.TimeCode ;
import com.sandy.arttutor.create.Draft ;
import com.sandy.arttutor.create.Draft.Frame ;
import com.sandy.arttutor.create.PaperFollower ;
import com.sandy.arttutor.create.PaperFollower.Found ;
import com.sandy.arttutor.image.PaperCrop ;
import com.sandy.arttutor.image.PictureBounds ;
import com.sandy.arttutor.image.Pictures ;
import com.sandy.arttutor.media.Video ;
import com.sandy.arttutor.ui.common.ImageStore ;
import com.sandy.arttutor.ui.common.LatestTask ;
import com.sandy.arttutor.ui.common.PictureView ;
import com.sandy.arttutor.ui.theme.UiKeys ;

import javax.swing.BorderFactory ;
import javax.swing.Box ;
import javax.swing.BoxLayout ;
import javax.swing.DefaultListModel ;
import javax.swing.JButton ;
import javax.swing.JComponent ;
import javax.swing.JLabel ;
import javax.swing.JList ;
import javax.swing.JPanel ;
import javax.swing.JScrollPane ;
import javax.swing.JSpinner ;
import javax.swing.ListCellRenderer ;
import javax.swing.ListSelectionModel ;
import javax.swing.ScrollPaneConstants ;
import javax.swing.SpinnerNumberModel ;
import javax.swing.SwingUtilities ;
import java.awt.BorderLayout ;
import java.awt.Component ;
import java.awt.Dimension ;
import java.awt.image.BufferedImage ;
import java.io.File ;
import java.util.ArrayList ;
import java.util.Comparator ;
import java.util.HashMap ;
import java.util.List ;
import java.util.Map ;
import java.util.concurrent.CancellationException ;
import java.util.concurrent.ExecutionException ;
import java.util.concurrent.ExecutorService ;
import java.util.concurrent.Executors ;
import java.util.concurrent.Future ;
import java.util.concurrent.atomic.AtomicInteger ;

/**
 * Step 4: where the paper is. The user drags the corners in one stage and
 * the app finds the paper in all the others; frames it isn't sure of are
 * marked, and correcting one makes its neighbours follow from it.
 */
class CropStep implements WizardStep {

    private enum Role { ORIGINAL, FINAL, STAGE }

    /** One picture to crop. A frame can be here twice, e.g. as a stage and as the final painting. */
    private record Item( Role role, Frame frame ) {

        Quad quad() {
            return switch( role ) {
                case ORIGINAL -> frame.referenceQuad ;
                case FINAL    -> frame.finalQuad ;
                case STAGE    -> frame.quad ;
            } ;
        }

        /** Whether the user has confirmed the crop; stages needn't be, one by one. */
        boolean checked() {
            return switch( role ) {
                case ORIGINAL -> frame.referenceChecked ;
                case FINAL    -> frame.finalChecked ;
                case STAGE    -> true ;
            } ;
        }

        @Override
        public String toString() {
            return switch( role ) {
                case ORIGINAL -> "Original" ;
                case FINAL    -> "Final painting" ;
                case STAGE    -> ( frame.sketch ? "Sketch, " : "" ) + TimeCode.label( frame.time ) ;
            } ;
        }
    }

    private final Wizard      wizard ;
    private final JPanel      page  = new JPanel( new BorderLayout( 10, 0 ) ) ;
    private final DefaultListModel<Item> items = new DefaultListModel<>() ;
    private final JList<Item> list  = new JList<>( items ) ;
    private final ImageStore  full  = new ImageStore( 0, 6 ), thumbs = new ImageStore( 176, 400 ) ;
    private final CropCanvas  canvas = new CropCanvas( this::cornersMoved ) ;
    private final PictureView result = new PictureView( full ) ;
    private final JLabel      state = new JLabel( " " ) ;
    private final JButton     follow = new JButton( "Find the paper in every stage" ) ;
    private final JButton     whole  = new JButton( "Use the whole frame" ), undo = new JButton( "Undo my correction" ) ;
    private final JButton     confirm = new JButton( "This crop is right" ) ;
    private final JSpinner    trim   = new JSpinner( new SpinnerNumberModel( Draft.DEFAULT_TRIM, 0, 40, 0.5 ) ) ;
    private final LatestTask<Object>        task = new LatestTask<>( false ) ;
    private final LatestTask<BufferedImage> cut  = new LatestTask<>( false ) ;
    private boolean stale, filling ;

    CropStep( Wizard wizard ) {
        this.wizard = wizard ;
        list.setSelectionMode( ListSelectionModel.SINGLE_SELECTION ) ;
        list.setCellRenderer( new Row() ) ;
        list.addListSelectionListener( e -> { if( !e.getValueIsAdjusting() && !filling ) showSelected() ; } ) ;
        JScrollPane sp = new JScrollPane( list, ScrollPaneConstants.VERTICAL_SCROLLBAR_ALWAYS, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER ) ;
        sp.setPreferredSize( new Dimension( 250, 200 ) ) ;

        result.setPreferredSize( new Dimension( 320, 200 ) ) ;
        JPanel side = new JPanel() ;
        side.setLayout( new BoxLayout( side, BoxLayout.Y_AXIS ) ) ;
        side.setPreferredSize( new Dimension( 320, 300 ) ) ;
        JLabel head = new JLabel( "Result" ) ;
        head.putClientProperty( FlatClientProperties.STYLE_CLASS, "h4" ) ;
        JPanel trimRow = new JPanel() ;
        trimRow.setLayout( new BoxLayout( trimRow, BoxLayout.X_AXIS ) ) ;
        trim.setMaximumSize( new Dimension( 74, trim.getPreferredSize().height ) ) ;
        trim.setToolTipText( "Cuts this much more off every edge, so that no tape shows where the paper isn't quite straight" ) ;
        trimRow.add( new JLabel( "Trim edges by " ) ) ;
        trimRow.add( trim ) ;
        trimRow.add( new JLabel( " pixels" ) ) ;
        result.setMaximumSize( new Dimension( 320, 210 ) ) ;
        for( JComponent c : new JComponent[]{ head, result, confirm, trimRow, follow, undo, whole, state } ) {
            c.setAlignmentX( 0 ) ;
            side.add( c ) ;
            side.add( Box.createVerticalStrut( 10 ) ) ;
        }
        follow.setToolTipText( "Follows the paper from the frames whose corners you set" ) ;
        page.add( sp, BorderLayout.WEST ) ;
        page.add( canvas, BorderLayout.CENTER ) ;
        page.add( side, BorderLayout.EAST ) ;
        page.setBorder( BorderFactory.createEmptyBorder( 0, 14, 0, 14 ) ) ;

        confirm.setToolTipText( "The original and the final painting have edges of their own, so look at each before going on" ) ;
        confirm.addActionListener( e -> confirm() ) ;
        follow.addActionListener( e -> follow() ) ;
        whole.addActionListener( e -> {
            BufferedImage i = shownFrame() ;
            if( i != null ) cornersMoved( Quad.rect( 0, 0, i.getWidth(), i.getHeight() ) ) ;
        } ) ;
        undo.addActionListener( e -> {
            Item i = list.getSelectedValue() ;
            if( i == null || i.role() != Role.STAGE ) return ;
            i.frame().anchor = false ;
            stale = true ;
            follow() ;
        } ) ;
        trim.addChangeListener( e -> {
            if( filling ) return ;
            wizard.draft().setTrim( (Double) trim.getValue() ) ;
            wizard.changed() ;
            showResult() ;
        } ) ;
    }

    @Override public String     name()      { return "Crop" ; }
    @Override public JComponent component() { return page ; }

    @Override
    public String help() {
        return wizard.draft() != null && wizard.draft().area() != null
               ? "The app follows the corners you marked. Correct any stage that is off, then confirm the crops of the final painting and any original."
               : "Drag the corners to the painting's edges in one stage and find it in the others. Then confirm the final painting and any original." ;
    }

    @Override
    public void cancel() {
        task.cancel() ;
        cut.cancel() ;
        if( stale && wizard.draft() != null ) {      // left before finding the paper again: it still has to be
            for( Frame f : wizard.draft().stages() ) if( !f.anchor ) f.quad = null ;
        }
    }

    @Override
    public String blocked() {
        Draft d = wizard.draft() ;
        if( d == null || items.isEmpty() ) return "" ;
        if( anchors() == 0 )               return "Set the corners in one stage first" ;
        if( stale || d.stages().stream().anyMatch( f -> f.quad == null ) ) return "Press “Find the paper in every stage”" ;
        if( ( d.reference() != null && d.reference().referenceQuad == null ) || d.finished().finalQuad == null ) return "The original or final painting has no crop" ;
        return d.missingChecks() ;
    }

    private long anchors() {
        return wizard.draft().stages().stream().filter( f -> f.anchor ).count() + ( wizard.draft().area() != null ? 1 : 0 ) ;
    }

    /** Takes the full-size frames still missing, then shows them. */
    @Override
    public void enter() {
        Draft d = wizard.draft() ;
        filling = true ;
        trim.setValue( d.trim() ) ;
        items.clear() ;
        filling = false ;
        stale = false ;
        canvas.show( null, null ) ;
        result.setImage( null ) ;
        List<Double> times = new ArrayList<>( d.stages().stream().map( f -> f.time ).toList() ) ;
        Frame ref = d.reference(), fin = d.finished() ;
        for( Frame f : new Frame[]{ ref, fin } ) if( f != null && !times.contains( f.time ) ) times.add( f.time ) ;
        if( d.area() != null && !times.contains( d.areaTime() ) ) times.add( d.areaTime() ) ;
        List<File> files = times.stream().map( d::fullFrame ).toList() ;
        File video = d.videoFile() ;
        boolean needRef = ref != null && ref.referenceQuad == null, needFin = fin.finalQuad == null ;
        wizard.busy( "Taking the frames at full size…", 0 ) ;
        task.start( "frames", cancelled -> {
            ExecutorService pool = Executors.newFixedThreadPool( 3 ) ;
            try {
                AtomicInteger done = new AtomicInteger() ;
                List<Future<?>> l = new ArrayList<>() ;
                for( int i = 0; i < files.size(); i++ ) {
                    File f = files.get( i ) ;
                    double t = times.get( i ) ;
                    l.add( pool.submit( () -> {
                        if( cancelled.getAsBoolean() ) throw new CancellationException() ;
                        if( !f.isFile() ) Video.grab( video, t, f, cancelled ) ;
                        report( "Taking the frames at full size…", done.incrementAndGet() / (double) files.size() ) ;
                        return null ;
                    } ) ) ;
                }
                for( Future<?> f : l ) f.get() ;
            }
            catch( ExecutionException e ) {
                throw e.getCause() instanceof Exception x ? x : e ;
            }
            finally {
                pool.shutdownNow() ;
            }
            return new Quad[]{ needRef ? PictureBounds.find( Pictures.read( d.fullFrame( ref.time ) ) ) : null,
                               needFin ? PictureBounds.find( Pictures.read( d.fullFrame( fin.time ) ) ) : null } ;
        }, r -> {
            Quad[] q = (Quad[]) r ;
            if( q[0] != null ) ref.referenceQuad = q[0] ;
            if( q[1] != null ) fin.finalQuad     = q[1] ;
            fill() ;
            wizard.idle( null ) ;
            // The corners set while picking frames are all it needs
            if( d.area() != null && d.stages().stream().anyMatch( f -> f.quad == null ) ) follow() ;
        }, e -> wizard.idle( "The frames could not be taken. " + e.getMessage() ) ) ;
    }

    private void report( String text, double share ) {
        SwingUtilities.invokeLater( () -> { if( task.isRunning() ) wizard.busy( text, share ) ; } ) ;
    }

    private void fill() {
        Draft d = wizard.draft() ;
        if( d.reference() != null ) items.addElement( new Item( Role.ORIGINAL, d.reference() ) ) ;
        items.addElement( new Item( Role.FINAL,    d.finished() ) ) ;
        for( Frame f : d.stages() ) items.addElement( new Item( Role.STAGE, f ) ) ;
        list.setSelectedIndex( items.size() - d.stages().size() ) ;      // the first stage: where the corners are set
        list.requestFocusInWindow() ;
        showState() ;
    }

    private BufferedImage shownFrame() {
        Item i = list.getSelectedValue() ;
        if( i == null ) return null ;
        ImageStore.Loaded l = full.get( wizard.draft().fullFrame( i.frame().time ), this::showSelected ) ;
        return l == null ? null : l.image() ;
    }

    private void showSelected() {
        Item i = list.getSelectedValue() ;
        confirm.setVisible( i != null && i.role() != Role.STAGE ) ;
        confirm.setEnabled( i != null && !i.checked() && i.quad() != null ) ;
        confirm.setText( i != null && i.checked() ? "Crop confirmed" : "This crop is right" ) ;
        undo.setVisible( i != null && i.role() == Role.STAGE && i.frame().anchor && anchors() > 1 ) ;
        BufferedImage img = shownFrame() ;
        if( img == null ) return ;        // comes back here once it is read
        Quad q = i.quad() ;
        if( q == null ) q = Quad.rect( img.getWidth() * 0.2, img.getHeight() * 0.2, img.getWidth() * 0.6, img.getHeight() * 0.6 ) ;
        canvas.show( img, q ) ;
        showResult() ;
    }

    private void showResult() {
        Item i = list.getSelectedValue() ;
        BufferedImage img = shownFrame() ;
        if( i == null || img == null || i.quad() == null || !i.quad().isUsable() ) {
            result.setImage( null ) ;
            return ;
        }
        Quad q = i.quad().inset( wizard.draft().trim() ) ;
        cut.start( q, c -> PaperCrop.cut( img, q ), result::setImage ) ;
    }

    private void cornersMoved( Quad q ) {
        Item i = list.getSelectedValue() ;
        if( i == null ) return ;
        Frame f = i.frame() ;
        switch( i.role() ) {
            case ORIGINAL -> f.referenceQuad = q ;
            case FINAL    -> f.finalQuad = q ;
            case STAGE    -> {
                f.quad   = q ;
                f.anchor = true ;
                f.unsure = false ;
                stale    = wizard.draft().stages().size() > 1 ;
            }
        }
        showSelected() ;
        showState() ;
        list.repaint() ;
        wizard.changed() ;
    }

    /** The user has looked at this crop and it is right; goes on to the other one if that is still to do. */
    private void confirm() {
        Item i = list.getSelectedValue() ;
        if( i == null || i.quad() == null ) return ;
        if( i.role() == Role.ORIGINAL )   i.frame().referenceChecked = true ;
        else if( i.role() == Role.FINAL ) i.frame().finalChecked     = true ;
        wizard.changed() ;
        showSelected() ;
        showState() ;
        list.repaint() ;
        for( int k = 0; k < items.size(); k++ ) {
            if( !items.get( k ).checked() ) {
                list.setSelectedIndex( k ) ;
                list.ensureIndexIsVisible( k ) ;
                return ;
            }
        }
    }

    /** What following found, and which of the original and final painting are views of the painting on the board. */
    private record Followed( Found[] found, boolean moveReference, boolean moveFinal ) {}

    /** True if the crop is still the one the app started with, and that wasn't taken from a title card. */
    private static boolean isOpenToFollowing( File picture, Quad q, boolean checked ) throws java.io.IOException {
        if( checked || q == null ) return false ;
        BufferedImage i = Pictures.read( picture ) ;
        return !PictureBounds.isTitleCard( i ) && q.equals( PictureBounds.find( i ) ) ;
    }

    /** Finds the paper in every stage, and in the original and final painting where they are frames of the painting too. */
    private void follow() {
        Draft d = wizard.draft() ;
        if( anchors() == 0 ) return ;
        List<Frame> frames = new ArrayList<>( d.stages() ) ;
        Map<Frame, Boolean> extra = new HashMap<>() ;
        for( Frame f : new Frame[]{ d.reference(), d.finished() } ) {
            if( f != null && !frames.contains( f ) ) {
                frames.add( f ) ;
                extra.put( f, true ) ;
            }
        }
        if( d.area() != null && frames.stream().noneMatch( f -> f.time == d.areaTime() ) ) {
            Frame f = new Frame( -1, d.areaTime() ) ;       // not a stage: only there to follow from
            frames.add( f ) ;
            extra.put( f, true ) ;
        }
        frames.sort( Comparator.comparingDouble( f -> f.time ) ) ;
        List<PaperFollower.Item> work = frames.stream()
                .map( f -> new PaperFollower.Item( d.fullFrame( f.time ), f.anchor && !extra.containsKey( f ) ? f.quad
                                                                                      : f.time == d.areaTime() ? d.area() : null ) ).toList() ;
        wizard.busy( "Finding the paper…", 0 ) ;
        follow.setEnabled( false ) ;
        Frame ref = d.reference(), fin = d.finished() ;
        File refFile = ref == null ? null : d.fullFrame( ref.time ), finFile = d.fullFrame( fin.time ) ;
        Quad refQuad = ref == null ? null : ref.referenceQuad, finQuad = fin.finalQuad ;
        boolean refChecked = ref != null && ref.referenceChecked, finChecked = fin.finalChecked ;
        task.start( "follow", cancelled -> new Followed( PaperFollower.follow( work, p -> report( "Finding the paper…", p ), cancelled ),
                                                         isOpenToFollowing( refFile, refQuad, refChecked ),
                                                         isOpenToFollowing( finFile, finQuad, finChecked ) ), r -> {
            Followed all = (Followed) r ;
            Found[] found = all.found() ;
            for( int i = 0; i < found.length; i++ ) {
                Frame f = frames.get( i ) ;
                boolean isStage = !extra.containsKey( f ) ;
                if( isStage && !f.anchor ) {
                    f.quad   = found[i].quad() ;
                    f.unsure = found[i].unsure() ;
                }
                // The user may have confirmed or moved a crop in the meantime
                if( found[i].unsure() ) continue ;
                if( all.moveReference() && f == ref && !ref.referenceChecked && refQuad.equals( ref.referenceQuad ) ) ref.referenceQuad = found[i].quad() ;
                if( all.moveFinal()     && f == fin && !fin.finalChecked     && finQuad.equals( fin.finalQuad ) )     fin.finalQuad     = found[i].quad() ;
            }
            stale = false ;
            follow.setEnabled( true ) ;
            wizard.idle( null ) ;
            showState() ;
            showSelected() ;
            list.repaint() ;
        }, e -> {
            follow.setEnabled( true ) ;
            wizard.idle( "The paper could not be followed. " + e.getMessage() ) ;
        } ) ;
    }

    private void showState() {
        Draft d = wizard.draft() ;
        long unsure = d.stages().stream().filter( f -> f.unsure ).count() ;
        long found  = d.stages().stream().filter( f -> f.quad != null ).count() ;
        follow.setEnabled( anchors() > 0 ) ;
        state.setForeground( unsure > 0 ? UiKeys.color( UiKeys.WARNING ) : null ) ;
        String s = anchors() == 0 ? "Start with any stage where the painting's edges are easy to see."
                 : stale          ? "Corners changed. Find the paper again to bring the other stages in line."
                 : unsure > 0     ? unsure + ( unsure == 1 ? " stage needs" : " stages need" ) + " checking: look for “check” in the list and drag the corners there."
                 : "Found in " + found + " of " + d.stages().size() + " stages. Look through a few, and correct any that are off."
                   + ( d.missingChecks() == null ? "" : " " + d.missingChecks() + ", at the top of the list, then press “This crop is right”." ) ;
        state.setText( "<html><body style='width:225px'>" + s + "</body></html>" ) ;
    }

    private final class Row extends JPanel implements ListCellRenderer<Item> {
        private final PictureView pic = new PictureView( thumbs ) ;
        private final JLabel name = new JLabel(), note = new JLabel() ;

        Row() {
            super( new BorderLayout( 10, 0 ) ) ;
            setBorder( BorderFactory.createEmptyBorder( 4, 8, 4, 8 ) ) ;
            pic.setPreferredSize( new Dimension( 88, 50 ) ) ;
            note.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
            JPanel text = new JPanel( new BorderLayout() ) ;
            text.setOpaque( false ) ;
            text.add( name, BorderLayout.CENTER ) ;
            text.add( note, BorderLayout.SOUTH ) ;
            add( pic, BorderLayout.WEST ) ;
            add( text, BorderLayout.CENTER ) ;
        }

        @Override
        public Component getListCellRendererComponent( JList<? extends Item> l, Item i, int index, boolean sel, boolean focus ) {
            setBackground( sel ? l.getSelectionBackground() : l.getBackground() ) ;
            name.setForeground( sel ? l.getSelectionForeground() : l.getForeground() ) ;
            name.setText( i.toString() ) ;
            boolean check = i.role() == Role.STAGE ? i.frame().unsure : !i.checked() ;
            note.setText( i.quad() == null ? "not found yet" : check ? ( i.role() == Role.STAGE ? "check" : "confirm its crop" ) : i.role() == Role.STAGE && i.frame().anchor ? "set by you"
                          : i.role() == Role.STAGE ? "found" : "confirmed" ) ;
            note.setForeground( sel ? l.getSelectionForeground() : check ? UiKeys.color( UiKeys.WARNING ) : l.getForeground() ) ;
            ImageStore.Loaded t = wizard.draft() == null ? null : thumbs.get( wizard.draft().fullFrame( i.frame().time ), list::repaint ) ;
            pic.setImage( t == null ? null : t.image() ) ;
            return this ;
        }
    }
}
