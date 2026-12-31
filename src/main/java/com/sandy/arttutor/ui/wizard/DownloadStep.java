package com.sandy.arttutor.ui.wizard;

import com.formdev.flatlaf.FlatClientProperties ;
import com.sandy.arttutor.core.TimeCode ;
import com.sandy.arttutor.core.Tutorial.Source ;
import com.sandy.arttutor.create.Draft ;
import com.sandy.arttutor.create.TutorialBuilder ;
import com.sandy.arttutor.io.Workspace ;
import com.sandy.arttutor.media.Video ;
import com.sandy.arttutor.media.VideoSite ;
import com.sandy.arttutor.ui.common.LatestTask ;

import javax.swing.BorderFactory ;
import javax.swing.Box ;
import javax.swing.BoxLayout ;
import javax.swing.JButton ;
import javax.swing.JComponent ;
import javax.swing.JLabel ;
import javax.swing.JPanel ;
import javax.swing.JProgressBar ;
import javax.swing.JSpinner ;
import javax.swing.SpinnerNumberModel ;
import javax.swing.SwingUtilities ;
import java.awt.BorderLayout ;
import java.awt.Dimension ;
import java.io.File ;
import java.io.IOException ;
import java.nio.file.Files ;

/** Step 2: downloads the video, then takes a small picture every few seconds to choose from. */
class DownloadStep implements WizardStep {

    private final Wizard   wizard ;
    private final JPanel   page  = new JPanel( new BorderLayout( 0, 12 ) ) ;
    private final VideoPreview preview = new VideoPreview() ;
    private final JLabel   status = new JLabel( " " ) ;
    private final JProgressBar bar = new JProgressBar( 0, 1000 ) ;
    private final JLabel   video = new JLabel(), scan = new JLabel() ;
    private final JSpinner every = new JSpinner( new SpinnerNumberModel( (int) Draft.DEFAULT_INTERVAL, 1, 60, 1 ) ) ;
    private final JButton  again = new JButton( "Scan again" ), retry = new JButton( "Try again" ) ;
    private final LatestTask<Source> task = new LatestTask<>( false ) ;

    DownloadStep( Wizard wizard ) {
        this.wizard = wizard ;
        page.setBorder( BorderFactory.createEmptyBorder( 0, 18, 8, 18 ) ) ;
        status.putClientProperty( FlatClientProperties.STYLE_CLASS, "h3" ) ;
        bar.setPreferredSize( new Dimension( 400, 16 ) ) ;
        bar.setMaximumSize( new Dimension( Integer.MAX_VALUE, 16 ) ) ;
        JPanel south = new JPanel() ;
        south.setLayout( new BoxLayout( south, BoxLayout.Y_AXIS ) ) ;
        page.add( preview, BorderLayout.CENTER ) ;
        page.add( south, BorderLayout.SOUTH ) ;
        JPanel row = new JPanel() ;
        row.setLayout( new BoxLayout( row, BoxLayout.X_AXIS ) ) ;
        every.setMaximumSize( new Dimension( 64, every.getPreferredSize().height ) ) ;
        row.add( new JLabel( "One frame every " ) ) ;
        row.add( every ) ;
        row.add( new JLabel( " seconds" ) ) ;
        row.add( Box.createHorizontalStrut( 12 ) ) ;
        row.add( again ) ;
        row.add( Box.createHorizontalStrut( 28 ) ) ;
        row.add( video ) ;
        row.add( Box.createHorizontalStrut( 28 ) ) ;
        row.add( scan ) ;
        row.add( Box.createHorizontalGlue() ) ;
        row.add( retry ) ;
        for( JComponent c : new JComponent[]{ status, bar, row } ) {
            c.setAlignmentX( 0 ) ;
            south.add( c ) ;
            south.add( Box.createVerticalStrut( 10 ) ) ;
        }
        again.addActionListener( e -> work( true ) ) ;
        retry.addActionListener( e -> work( false ) ) ;
        every.addChangeListener( e -> showState() ) ;
    }

    @Override public String     name()      { return "Download" ; }
    
    @Override
    public String help() {
        boolean own = wizard.draft() != null && wizard.draft().importFile() != null ;
        return own ? "Your video is brought into the tutorial's folder, then scanned for frames to choose from."
                   : "The video is downloaded at its best quality, then scanned for frames to choose from. This can take a few minutes." ;
    }

    @Override public JComponent component() { return page ; }
    @Override public boolean    showsProgress() { return true ; }

    @Override
    public void cancel() {
        task.cancel() ;
        preview.stop() ;
    }

    @Override
    public void enter() {
        every.setValue( (int) Math.round( wizard.draft().interval() ) ) ;
        showState() ;
        if( !hasVideo() || !hasScan() ) work( false ) ;
        else preview.playScan( wizard.draft().thumbDir(), wizard.draft().interval(), false ) ;
    }

    @Override
    public String blocked() {
        return hasVideo() && hasScan() ? null : "The video isn't ready yet" ;
    }

    private boolean hasVideo() {
        File f = wizard.draft().videoFile() ;
        return f != null && f.isFile() ;
    }

    private boolean hasScan() {
        return wizard.draft().thumb( 0 ).isFile() ;
    }

    private int scanned() {
        String[] n = wizard.draft().thumbDir().list( ( d, s ) -> s.endsWith( ".jpg" ) ) ;
        return n == null ? 0 : n.length ;
    }

    private void showState() {
        Draft d = wizard.draft() ;
        if( d == null ) return ;
        boolean busy = task.isRunning() ;
        video.setText( hasVideo() ? "Video:  " + d.videoFile().getName() + "  (" + d.videoFile().length() / 1_000_000 + " MB, " + TimeCode.label( Math.floor( d.source().duration() ) ) + ")"
                                  : "Video:  not here yet" ) ;
        scan.setText( hasScan() ? "Scan:  " + scanned() + " frames to choose from" : "Scan:  not done yet" ) ;
        every.setEnabled( !busy ) ;
        again.setEnabled( !busy && hasVideo() && (Integer) every.getValue() != d.interval() ) ;
        if( !busy ) {
            boolean ready = hasVideo() && hasScan() ;
            status.setText( ready ? "Ready: " + scanned() + " frames to choose from. Press Next to pick them." : "Not finished yet" ) ;
            bar.setIndeterminate( false ) ;
            bar.setValue( ready ? 1000 : 0 ) ;
        }
        retry.setVisible( !busy && !( hasVideo() && hasScan() ) ) ;
    }

    /** Whatever is still to do: download, then scan. @param rescan true to scan even if there is a scan */
    private void work( boolean rescan ) {
        Draft d = wizard.draft() ;
        int seconds = (Integer) every.getValue() ;
        File own = hasVideo() ? null : d.importFile() ;
        boolean move = d.isImportMove(), download = !hasVideo() && own == null ;
        String name = Workspace.slug( d.title() ).isEmpty() ? "video" : Workspace.slug( d.title() ) ;
        File dir = new File( d.folder(), "source" ), target = d.thumbDir(), fresh = new File( d.workDir(), "scan-new" ) ;
        Source source = d.source() ;
        showProgress( download ? "Starting the download…" : own != null ? "Bringing in the video…" : "Scanning the video…", download ? -1 : 0 ) ;
        if( download ) preview.playSite( source.url() ) ;
        else           preview.playScan( fresh, seconds, true ) ;
        task.start( "work", cancelled -> {
            Source s = source ;
            File file = download || own != null ? null : new File( d.folder(), s.video() ) ;
            if( own != null ) {
                file = new File( dir, name + own.getName().substring( Math.max( 0, own.getName().lastIndexOf( '.' ) ) ).toLowerCase() ) ;
                // Already here if the wizard was closed just after the file came in
                if( !file.isFile() ) {
                    if( !own.isFile() ) throw new IOException( own + " is no longer there" ) ;
                    Video.bring( own, file, move, p -> report( cancelled, ( move ? "Moving the video… " : "Copying the video… " ) + Math.round( p * 100 ) + "%", p ), cancelled ) ;
                }
            }
            if( download ) {
                if( s.url() == null ) throw new IOException( "The video file is missing from " + dir ) ;
                Files.createDirectories( dir.toPath() ) ;
                double[] last = { 0 } ;
                boolean[] sound = { false } ;
                file = VideoSite.download( s.url(), dir, name, p -> {
                    if( p < last[0] - 0.5 ) sound[0] = true ;       // the sound track comes after the picture
                    last[0] = p ;
                    report( cancelled, ( sound[0] ? "Downloading the sound… " : "Downloading the video… " ) + Math.round( p * 100 ) + "%", p ) ;
                }, cancelled ) ;
            }
            if( download || own != null ) {
                s = new Source( s.url(), s.channel(), "source/" + file.getName(), Video.duration( file ) ) ;
                Source got = s ;
                SwingUtilities.invokeLater( () -> {                 // kept even if the scan is stopped
                    d.setSource( got ) ;
                    d.setImport( null, false ) ;
                    showState() ;
                } ) ;
            }
            if( rescan || !new File( target, "00000.jpg" ).isFile() ) {
                TutorialBuilder.delete( fresh.toPath() ) ;
                if( download ) SwingUtilities.invokeLater( () -> { if( !cancelled.getAsBoolean() ) preview.playScan( fresh, seconds, true ) ; } ) ;
                Video.scan( file, seconds, s.duration(), fresh,
                            p -> report( cancelled, "Scanning the video… " + Math.round( p * 100 ) + "%", p ), cancelled ) ;
                TutorialBuilder.delete( target.toPath() ) ;
                Files.move( fresh.toPath(), target.toPath() ) ;     // only a complete scan counts
            }
            return s ;
        }, s -> {
            d.setSource( s ) ;
            d.setImport( null, false ) ;
            if( d.interval() != seconds ) d.rescanned( seconds ) ;
            NewTutorialWizard.PREFS.putInt( "interval", seconds ) ;     // for the next tutorial too
            wizard.idle( null ) ;
            preview.playScan( d.thumbDir(), seconds, false ) ;
            showState() ;
        }, e -> {
            preview.stop() ;
            wizard.idle( ( hasVideo() ? "The scan failed. " : own != null ? "The video could not be brought in. " : "The download failed. " ) + e.getMessage() ) ;
            showState() ;
        } ) ;
        showState() ;
    }

    private void report( java.util.function.BooleanSupplier cancelled, String text, double share ) {
        SwingUtilities.invokeLater( () -> { if( !cancelled.getAsBoolean() && task.isRunning() ) showProgress( text, share ) ; } ) ;
    }

    private void showProgress( String text, double share ) {
        wizard.busy( text, share ) ;
        status.setText( text ) ;
        bar.setIndeterminate( share < 0 ) ;
        if( share >= 0 ) bar.setValue( (int) ( share * 1000 ) ) ;
    }
}
