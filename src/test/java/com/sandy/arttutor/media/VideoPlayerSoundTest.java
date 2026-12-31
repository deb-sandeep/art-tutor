package com.sandy.arttutor.media;

import org.junit.Rule ;
import org.junit.Test ;
import org.junit.rules.TemporaryFolder ;

import javax.sound.sampled.SourceDataLine ;
import java.awt.image.BufferedImage ;
import java.io.File ;
import java.lang.reflect.Proxy ;
import java.util.List ;

import static org.junit.Assert.assertEquals ;
import static org.junit.Assert.assertTrue ;

/** Listens to the player through a silent line that behaves like the Mac's: while stopped, it takes only part of what is written. */
public class VideoPlayerSoundTest {

    private static final int RATE = 44100, ROOM = RATE / 5, LENGTH = 40 ;

    @Rule public TemporaryFolder folder = new TemporaryFolder() ;

    private final double[] moments = new double[RATE * LENGTH] ;      // of the video, for each sample taken
    private int     taken ;
    private boolean running ;
    private double  before ;                                          // samples played up to the last start
    private long    since ;
    private volatile double picture ;

    private synchronized double played() {
        return Math.min( taken, running ? before + ( System.nanoTime() - since ) / 1e9 * RATE : before ) ;
    }

    private synchronized void run( boolean b ) {
        before  = played() ;
        since   = System.nanoTime() ;
        running = b ;
    }

    private synchronized int take( byte[] b, int off, int length ) {
        int n = Math.min( length / 4, Math.max( 0, ROOM - ( taken - (int) played() ) ) ) ;
        for( int i = 0; i < n; i++, taken++ ) {
            int at = off + i * 4 ;
            if( taken < moments.length ) moments[taken] = (short) ( b[at] & 255 | b[at + 1] << 8 ) / 32767.0 * LENGTH ;
        }
        return n * 4 ;
    }

    private int write( byte[] b, int off, int length ) throws InterruptedException {
        int n = 0 ;
        while( true ) {
            n += take( b, off + n, length - n ) ;
            synchronized( this ) {
                if( n == length || !running ) return n ;
            }
            Thread.sleep( 2 ) ;
        }
    }

    private synchronized double heard() {
        int i = (int) played() - 1 ;
        return i < 0 ? -1 : moments[i] ;
    }

    private synchronized void reset() {
        taken   = 0 ;
        before  = 0 ;
        running = false ;
    }

    private SourceDataLine line() {
        reset() ;
        return (SourceDataLine) Proxy.newProxyInstance( getClass().getClassLoader(), new Class<?>[]{ SourceDataLine.class }, ( o, m, a ) -> {
            switch( m.getName() ) {
                case "start"                  -> run( true ) ;
                case "stop", "close"          -> run( false ) ;
                case "write"                  -> { return write( (byte[]) a[0], (int) a[1], (int) a[2] ) ; }
                case "getMicrosecondPosition" -> { return (long) ( played() / RATE * 1e6 ) ; }
                default                       -> { }
            }
            return null ;
        } ) ;
    }

    /** A video whose sound tells, by its level, which moment it is from. */
    private File video() throws Exception {
        File f = new File( folder.getRoot(), "v.mkv" ) ;
        Process p = Tools.start( List.of( "ffmpeg", "-nostdin", "-v", "error", "-f", "lavfi", "-i", "testsrc=s=64x36:r=25:d=" + LENGTH,
                "-f", "lavfi", "-i", "aevalsrc=t/" + LENGTH + "|t/" + LENGTH + ":s=" + RATE + ":d=" + LENGTH, "-c:v", "mpeg4", "-c:a", "pcm_s16le", f.getPath() ) ) ;
        assertEquals( 0, p.waitFor() ) ;
        return f ;
    }

    private void inStep( String when, double from ) {
        assertTrue( when + ": sound goes on, was at " + heard(), heard() > from + 0.2 ) ;
        assertEquals( when, picture, heard(), 0.2 ) ;
    }

    @Test
    public void soundGoesOnAfterPausesAndJumps() throws Exception {
        File f = video() ;
        VideoPlayer p = new VideoPlayer( f, Video.look( f ), 64, new VideoPlayer.Listener() {
            @Override public void frame( BufferedImage i, double t ) { picture = t ; }
            @Override public void ended( String problem ) { }
        }, format -> line() ) ;
        try {
            p.play( 5, false ) ;
            Thread.sleep( 1200 ) ;
            inStep( "playing", 5 ) ;
            for( int i = 0; i < 2; i++ ) {
                p.setPaused( true ) ;
                double at = heard() ;
                Thread.sleep( 500 ) ;
                assertEquals( "silent while paused", at, heard(), 0.05 ) ;
                p.setPaused( false ) ;
                Thread.sleep( 700 ) ;
                inStep( "after a pause", at ) ;
            }
            p.play( 20, true ) ;
            Thread.sleep( 900 ) ;
            p.setPaused( false ) ;
            Thread.sleep( 900 ) ;
            inStep( "after a jump while paused", 20 ) ;
            p.play( 10, false ) ;
            p.setPaused( true ) ;
            Thread.sleep( 700 ) ;
            p.setPaused( false ) ;
            Thread.sleep( 900 ) ;
            inStep( "after a pause straight after a jump", 10 ) ;
        }
        finally {
            p.stop() ;
        }
    }
}
