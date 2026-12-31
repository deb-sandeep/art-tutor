package com.sandy.arttutor.ui.wizard;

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
import javax.swing.JSpinner ;
import javax.swing.SpinnerNumberModel ;
import javax.swing.SwingUtilities ;
import java.awt.Dimension ;
import java.io.File ;
import java.nio.file.Files ;

/** Step 2: downloads the video, then takes a small picture every few seconds to choose from. */
class DownloadStep implements WizardStep {

    private final Wizard   wizard ;
    private final JPanel   page  = new JPanel() ;
    private final JLabel   video = new JLabel(), scan = new JLabel() ;
    private final JSpinner every = new JSpinner( new SpinnerNumberModel( (int) Draft.DEFAULT_INTERVAL, 1, 60, 1 ) ) ;
    private final JButton  again = new JButton( "Scan again" ), retry = new JButton( "Try again" ) ;
    private final LatestTask<Source> task = new LatestTask<>( false ) ;

    DownloadStep( Wizard wizard ) {
        this.wizard = wizard ;
        page.setLayout( new BoxLayout( page, BoxLayout.Y_AXIS ) ) ;
        page.setBorder( BorderFactory.createEmptyBorder( 24, 46, 24, 46 ) ) ;
        JPanel row = new JPanel() ;
        row.setLayout( new BoxLayout( row, BoxLayout.X_AXIS ) ) ;
        every.setMaximumSize( new Dimension( 64, every.getPreferredSize().height ) ) ;
        row.add( new JLabel( "One frame every " ) ) ;
        row.add( every ) ;
        row.add( new JLabel( " seconds" ) ) ;
        row.add( Box.createHorizontalStrut( 12 ) ) ;
        row.add( again ) ;
        row.setMaximumSize( new Dimension( 600, row.getPreferredSize().height ) ) ;
        for( JComponent c : new JComponent[]{ video, scan, row, retry } ) {
            c.setAlignmentX( 0 ) ;
            page.add( c ) ;
            page.add( Box.createVerticalStrut( 14 ) ) ;
        }
        again.addActionListener( e -> work( true ) ) ;
        retry.addActionListener( e -> work( false ) ) ;
        every.addChangeListener( e -> showState() ) ;
    }

    @Override public String     name()      { return "Download" ; }
    @Override public String     help()      { return "The video is downloaded at its best quality, then scanned for frames to choose from. This can take a few minutes." ; }
    @Override public JComponent component() { return page ; }
    @Override public void       cancel()    { task.cancel() ; }

    @Override
    public void enter() {
        every.setValue( (int) Math.round( wizard.draft().interval() ) ) ;
        showState() ;
        if( !hasVideo() || !hasScan() ) work( false ) ;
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
                                  : "Video:  not downloaded yet" ) ;
        scan.setText( hasScan() ? "Scan:  " + scanned() + " frames to choose from" : "Scan:  not done yet" ) ;
        every.setEnabled( !busy ) ;
        again.setEnabled( !busy && hasVideo() && (Integer) every.getValue() != d.interval() ) ;
        retry.setVisible( !busy && !( hasVideo() && hasScan() ) ) ;
    }

    /** Whatever is still to do: download, then scan. @param rescan true to scan even if there is a scan */
    private void work( boolean rescan ) {
        Draft d = wizard.draft() ;
        int seconds = (Integer) every.getValue() ;
        boolean download = !hasVideo() ;
        String name = Workspace.slug( d.title() ).isEmpty() ? "video" : Workspace.slug( d.title() ) ;
        File dir = new File( d.folder(), "source" ), target = d.thumbDir(), fresh = new File( d.workDir(), "scan-new" ) ;
        Source source = d.source() ;
        wizard.busy( download ? "Downloading the video…" : "Scanning the video…", download ? -1 : 0 ) ;
        task.start( "work", cancelled -> {
            Source s = source ;
            File file = download ? null : new File( d.folder(), s.video() ) ;
            if( download ) {
                Files.createDirectories( dir.toPath() ) ;
                double[] last = { 0 } ;
                boolean[] sound = { false } ;
                file = VideoSite.download( s.url(), dir, name, p -> {
                    if( p < last[0] - 0.5 ) sound[0] = true ;       // the sound track comes after the picture
                    last[0] = p ;
                    report( cancelled, ( sound[0] ? "Downloading the sound… " : "Downloading the video… " ) + Math.round( p * 100 ) + "%", p ) ;
                }, cancelled ) ;
                s = new Source( s.url(), s.channel(), "source/" + file.getName(), Video.duration( file ) ) ;
                Source got = s ;
                SwingUtilities.invokeLater( () -> {                 // kept even if the scan is stopped
                    d.setSource( got ) ;
                    showState() ;
                } ) ;
            }
            if( rescan || !new File( target, "00000.jpg" ).isFile() ) {
                TutorialBuilder.delete( fresh.toPath() ) ;
                Video.scan( file, seconds, s.duration(), fresh,
                            p -> report( cancelled, "Scanning the video… " + Math.round( p * 100 ) + "%", p ), cancelled ) ;
                TutorialBuilder.delete( target.toPath() ) ;
                Files.move( fresh.toPath(), target.toPath() ) ;     // only a complete scan counts
            }
            return s ;
        }, s -> {
            d.setSource( s ) ;
            if( d.interval() != seconds ) d.rescanned( seconds ) ;
            NewTutorialWizard.PREFS.putInt( "interval", seconds ) ;     // for the next tutorial too
            wizard.idle( null ) ;
            showState() ;
        }, e -> {
            wizard.idle( ( hasVideo() ? "The scan failed. " : "The download failed. " ) + e.getMessage() ) ;
            showState() ;
        } ) ;
        showState() ;
    }

    private void report( java.util.function.BooleanSupplier cancelled, String text, double share ) {
        SwingUtilities.invokeLater( () -> { if( !cancelled.getAsBoolean() && task.isRunning() ) wizard.busy( text, share ) ; } ) ;
    }
}
