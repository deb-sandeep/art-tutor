package com.sandy.arttutor.ui.wizard;

import com.sandy.arttutor.core.TimeCode ;
import com.sandy.arttutor.image.Pictures ;
import com.sandy.arttutor.media.VideoSite ;
import com.sandy.arttutor.media.VideoSite.Shot ;
import com.sandy.arttutor.ui.common.ImageStore ;
import com.sandy.arttutor.ui.common.LatestTask ;
import com.sandy.arttutor.ui.common.PictureView ;

import javax.swing.BorderFactory ;
import javax.swing.JLabel ;
import javax.swing.JPanel ;
import javax.swing.SwingConstants ;
import javax.swing.SwingUtilities ;
import javax.swing.Timer ;
import java.awt.BorderLayout ;
import java.io.File ;
import java.util.ArrayList ;
import java.util.List ;

/**
 * A slide show of the video while it is being fetched: first the small
 * preview frames the video site offers, then the frames of the scan as they
 * are taken. It is only for company; if there is nothing to show, the work
 * goes on all the same.
 */
class VideoPreview extends JPanel {

    private static final int PACE = 700 ;       // milliseconds per picture

    private final PictureView view    = new PictureView( new ImageStore( 0, 2 ) ) ;
    private final JLabel      caption = new JLabel( " ", SwingConstants.CENTER ) ;
    private final Timer       timer   = new Timer( PACE, e -> step() ) ;
    private final LatestTask<Void> fetch = new LatestTask<>( false ) ;
    private final LatestTask<Shot> read  = new LatestTask<>( false ) ;
    private final List<Shot>  shots = new ArrayList<>() ;
    private int     at ;
    private File    scan ;             // the folder of scanned frames; null while previews are shown
    private double  interval ;
    private boolean newest ;           // show the latest scanned frame rather than all in turn

    VideoPreview() {
        super( new BorderLayout( 0, 6 ) ) ;
        caption.setBorder( BorderFactory.createEmptyBorder( 0, 0, 4, 0 ) ) ;
        add( view, BorderLayout.CENTER ) ;
        add( caption, BorderLayout.SOUTH ) ;
        timer.setInitialDelay( 0 ) ;
    }

    /** Plays the site's own preview frames, over and over, from as soon as the first are here. */
    void playSite( String link ) {
        stop() ;
        scan = null ;
        shots.clear() ;
        at = 0 ;
        view.setMessage( "Getting a preview of the video…" ) ;
        fetch.start( "previews", cancelled -> {
            VideoSite.previews( link, l -> SwingUtilities.invokeLater( () -> {
                if( cancelled.getAsBoolean() ) return ;
                shots.addAll( l ) ;
                if( !timer.isRunning() ) timer.start() ;
            } ), cancelled ) ;
            return null ;
        }, r -> {}, e -> { if( shots.isEmpty() ) view.setMessage( "This video has no preview.\nThe download carries on." ) ; } ) ;
    }

    /**
     * Plays scanned frames.
     *
     * @param running true while the scan is adding to the folder: then each newest frame is shown
     */
    void playScan( File folder, double seconds, boolean running ) {
        stop() ;
        scan     = folder ;
        interval = seconds ;
        newest   = running ;
        at       = 0 ;
        shots.clear() ;
        timer.start() ;
    }

    void stop() {
        timer.stop() ;
        fetch.cancel() ;
        read.cancel() ;
    }

    private void step() {
        if( scan == null ) {
            if( !shots.isEmpty() ) show( shots.get( at++ % shots.size() ) ) ;
            return ;
        }
        if( read.isRunning() ) return ;
        File   dir   = scan ;
        int    i     = at++ ;
        double every = interval ;
        boolean last = newest ;
        read.start( "frame", cancelled -> {
            String[] n = dir.list( ( d, s ) -> s.endsWith( ".jpg" ) ) ;
            int count = n == null ? 0 : n.length ;
            int k = last ? count - 2 : count == 0 ? -1 : i % count ;       // the very last may still be being written
            return k < 0 ? null : new Shot( k * every, Pictures.read( new File( dir, String.format( "%05d.jpg", k ) ) ) ) ;
        }, s -> { if( s != null ) show( s ) ; } ) ;
    }

    private void show( Shot s ) {
        view.setImage( s.image() ) ;
        caption.setText( TimeCode.label( Math.floor( s.time() ) ) + " in the video" ) ;
    }
}
