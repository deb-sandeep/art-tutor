package com.sandy.arttutor.media;

import javax.sound.sampled.AudioFormat ;
import javax.sound.sampled.AudioSystem ;
import javax.sound.sampled.LineUnavailableException ;
import javax.sound.sampled.SourceDataLine ;
import java.awt.image.BufferedImage ;
import java.awt.image.DataBufferInt ;
import java.io.DataInputStream ;
import java.io.EOFException ;
import java.io.File ;
import java.io.IOException ;
import java.io.InputStream ;
import java.nio.ByteBuffer ;
import java.nio.ByteOrder ;
import java.util.List ;
import java.util.Locale ;
import java.util.concurrent.CountDownLatch ;

/**
 * Plays a video file with its sound. ffmpeg decodes both, whatever the
 * format, into two pipes; the sound card sets the pace and pictures that
 * would be late are left out. Jumping to another moment starts afresh from
 * there. At another speed ffmpeg stretches both, keeping voices at their
 * pitch, and the clock counts seconds of playing rather than of video. The listener is called on background threads.
 */
public final class VideoPlayer {

    public interface Listener {
        /** @param time in the video, in seconds */
        void frame( BufferedImage image, double time ) ;
        /** The video ran to its end. @param problem why nothing could be played; null if it could */
        void ended( String problem ) ;
    }

    /** Where the sound goes; tests listen in. */
    interface Lines {
        SourceDataLine get( AudioFormat f ) throws LineUnavailableException ;
    }

    private static final int    RATE = 44100, BYTES = 4 ;         // 16 bit stereo
    private static final double MAX_FPS = 30, LATE = 0.08 ;

    private final File       file ;
    private final Video.Info info ;
    private final int        width, height ;
    private final double     fps ;
    private final Listener   listener ;
    private final Lines      lines ;
    private volatile double  volume = 1, speed = 1 ;
    private Run              run ;

    /** @param maxWidth pictures wider than this are made smaller */
    public VideoPlayer( File file, Video.Info info, int maxWidth, Listener listener ) {
        this( file, info, maxWidth, listener, AudioSystem::getSourceDataLine ) ;
    }

    VideoPlayer( File file, Video.Info info, int maxWidth, Listener listener, Lines lines ) {
        this.lines    = lines ;
        this.file     = file ;
        this.info     = info ;
        this.listener = listener ;
        width  = Math.max( 2, Math.min( maxWidth, info.width() ) / 2 * 2 ) ;
        height = Math.max( 2, (int) Math.round( width * (double) info.height() / info.width() / 2 ) * 2 ) ;
        fps    = info.fps() > 0 ? Math.min( MAX_FPS, info.fps() ) : 25 ;
    }

    public double duration() {
        return info.duration() ;
    }

    /** Goes to a moment. @param paused true to show its picture and wait there */
    public synchronized void play( double from, boolean paused ) {
        stop() ;
        run = new Run( Math.max( 0, Math.min( info.duration() - 0.5, from ) ), paused ) ;
        run.start() ;
    }

    public synchronized void setPaused( boolean p ) {
        if( run != null ) run.setPaused( p ) ;
    }

    /** @param v 0–1 */
    public void setVolume( double v ) {
        volume = Math.max( 0, Math.min( 1, v ) ) ;
    }

    /** @param s 0.25–2, 1 for normal; from the next {@link #play} on */
    public void setSpeed( double s ) {
        speed = Math.max( 0.25, Math.min( 2, s ) ) ;
    }

    /** Ends playing; no more calls to the listener are started for it. */
    public synchronized void stop() {
        if( run != null ) run.stop() ;
        run = null ;
    }

    /** One stretch of playing, from a moment on. */
    private final class Run {
        private final double         from, pace = speed, rate = Math.min( MAX_FPS, fps * pace ) ;   // rate: pictures per second of playing
        private final CountDownLatch firstPicture = new CountDownLatch( 1 ) ;
        private volatile boolean     stopped ;
        private Process              pictures, sound ;
        // The clock, guarded by this: the sound card's while there is sound, otherwise the computer's
        private SourceDataLine line ;
        private boolean        bySound, paused, ticking ;
        private double         base ;                    // seconds played when the computer's clock last started
        private long           since ;

        Run( double from, boolean paused ) {
            this.from   = from ;
            this.paused = paused ;
        }

        void start() {
            thread( "video-pictures", this::showPictures ) ;
            thread( "video-sound", this::playSound ) ;
        }

        private void thread( String name, Runnable r ) {
            Thread t = new Thread( r, name ) ;
            t.setDaemon( true ) ;
            t.start() ;
        }

        void stop() {
            stopped = true ;
            firstPicture.countDown() ;
            synchronized( this ) {
                notifyAll() ;
            }
            thread( "video-stop", () -> {                 // may take a moment
                Process p, s ;
                SourceDataLine l ;
                synchronized( this ) {
                    p = pictures ;
                    s = sound ;
                    l = line ;
                }
                if( l != null ) l.close() ;
                if( p != null ) Tools.end( p ) ;
                if( s != null ) Tools.end( s ) ;
            } ) ;
        }

        synchronized void setPaused( boolean p ) {
            if( p == paused ) return ;
            base   = clock() ;
            since  = System.nanoTime() ;
            paused = p ;
            if( line != null ) {
                if( p ) line.stop() ;
                else    line.start() ;
            }
            notifyAll() ;
        }

        /** Seconds played. */
        private synchronized double clock() {
            if( bySound )             return line.getMicrosecondPosition() / 1e6 ;
            if( paused || !ticking )  return base ;
            return base + ( System.nanoTime() - since ) / 1e9 ;
        }

        /** Starts ffmpeg, unless playing was stopped in the meantime. */
        private synchronized Process open( boolean picture, String... output ) throws IOException {
            if( stopped ) throw new EOFException() ;
            java.util.ArrayList<String> c = new java.util.ArrayList<>( List.of( "ffmpeg", "-nostdin", "-v", "error",
                    "-ss", String.format( Locale.ROOT, "%.3f", from ), "-i", file.getPath() ) ) ;
            c.addAll( List.of( output ) ) ;
            c.add( "pipe:1" ) ;
            Process p = Tools.start( c ) ;
            if( picture ) pictures = p ;
            else          sound    = p ;
            return p ;
        }

        private void showPictures() {
            int n = 0 ;
            try {
                Process p = open( true, "-an", "-sn", "-vf", String.format( Locale.ROOT, "setpts=PTS/%.3f,fps=%.5f,scale=%d:%d", pace, rate, width, height ),
                                  "-f", "rawvideo", "-pix_fmt", "bgr0" ) ;
                DataInputStream in = new DataInputStream( p.getInputStream() ) ;
                byte[] raw = new byte[width * height * 4] ;
                while( !stopped ) {
                    in.readFully( raw ) ;
                    double t = n / rate ;
                    if( n == 0 ) {
                        show( raw, from ) ;
                        synchronized( this ) {
                            ticking = true ;
                            since   = System.nanoTime() ;
                        }
                        firstPicture.countDown() ;
                    }
                    else if( waitFor( t ) && clock() - t < LATE ) show( raw, from + t * pace ) ;
                    n++ ;
                }
            }
            catch( IOException e ) {
                if( stopped ) return ;
                if( n > 0 ) {
                    waitFor( n / rate ) ;                  // the last picture has its time too
                    if( !stopped ) listener.ended( null ) ;
                }
                else listener.ended( e instanceof EOFException ? "This part of the video can't be played" : e.getMessage() ) ;
            }
            finally {
                Process p ;
                synchronized( this ) { p = pictures ; }
                if( p != null ) Tools.end( p ) ;
            }
        }

        private void show( byte[] raw, double time ) {
            BufferedImage i = new BufferedImage( width, height, BufferedImage.TYPE_INT_RGB ) ;
            ByteBuffer.wrap( raw ).order( ByteOrder.LITTLE_ENDIAN ).asIntBuffer().get( ( (DataBufferInt) i.getRaster().getDataBuffer() ).getData() ) ;
            if( !stopped ) listener.frame( i, time ) ;
        }

        /** Waits until this much has been played. @return false if playing was stopped */
        private synchronized boolean waitFor( double t ) {
            try {
                while( !stopped ) {
                    double left = t - clock() ;
                    if( !paused && left <= 0.002 ) return true ;
                    if( paused ) wait() ;
                    else         wait( Math.max( 1, Math.min( 15, (long) ( left * 1000 ) ) ) ) ;
                }
            }
            catch( InterruptedException e ) {
                Thread.currentThread().interrupt() ;
            }
            return false ;
        }

        private synchronized boolean isPaused() {
            return paused ;
        }

        /** @return false if playing was stopped */
        private synchronized boolean waitWhilePaused() throws InterruptedException {
            while( paused && !stopped ) wait() ;
            return !stopped ;
        }

        /**
         * Hands all of it to the sound card. A line that is paused doesn't
         * wait for room but returns at once, having taken only part: the rest
         * must be kept until playing goes on, or it is lost.
         * @return false if playing was stopped
         */
        private boolean write( SourceDataLine l, byte[] b, int length ) throws InterruptedException {
            for( int done = 0; done < length; ) {
                if( !waitWhilePaused() ) return false ;
                int n = l.write( b, done, length - done ) ;
                done += n ;
                if( n == 0 ) Thread.sleep( 5 ) ;
            }
            return true ;
        }

        private void playSound() {
            SourceDataLine l = null ;
            try {
                Process p = open( false, "-vn", "-sn", "-map", "0:a:0", "-af", "aresample=async=1:first_pts=0" + tempo( pace ),
                                  "-ac", "2", "-ar", String.valueOf( RATE ), "-f", "s16le" ) ;
                InputStream in = p.getInputStream() ;
                byte[] b = new byte[RATE * BYTES / 25] ;
                int n = in.readNBytes( b, 0, b.length ) ;
                if( n < BYTES ) return ;                   // a silent video: the computer's clock keeps time
                AudioFormat f = new AudioFormat( RATE, 16, 2, true, false ) ;
                l = lines.get( f ) ;
                l.open( f, b.length * 5 ) ;
                firstPicture.await() ;
                synchronized( this ) {
                    if( stopped ) return ;
                    line    = l ;
                    bySound = true ;
                    if( !paused ) l.start() ;
                }
                for( ; n >= BYTES && !stopped; n = in.readNBytes( b, 0, b.length ) ) {
                    louder( b, n, volume ) ;
                    if( !write( l, b, n / BYTES * BYTES ) ) return ;
                }
                while( waitWhilePaused() ) {
                    l.drain() ;                            // a pause cuts this short
                    if( !isPaused() ) break ;
                }
            }
            catch( IOException | LineUnavailableException | IllegalArgumentException e ) {
                // no sound to be had: the pictures go on without
            }
            catch( InterruptedException e ) {
                Thread.currentThread().interrupt() ;
            }
            finally {
                synchronized( this ) {                     // the sound may end before the pictures do
                    if( bySound && !stopped ) {
                        base    = clock() ;
                        since   = System.nanoTime() ;
                        bySound = false ;
                    }
                    line = null ;
                }
                if( l != null ) l.close() ;
                Process p ;
                synchronized( this ) { p = sound ; }
                if( p != null ) Tools.end( p ) ;
            }
        }
    }

    /** The filters that change the sound's speed; one of them halves it at most. */
    static String tempo( double pace ) {
        if( pace == 1 ) return "" ;
        return pace < 0.5 ? ",atempo=0.5" + tempo( pace / 0.5 ) : String.format( Locale.ROOT, ",atempo=%.3f", pace ) ;
    }

    /** Scales 16 bit samples in place; the ear hears loudness by ratio, so the setting is squared. */
    static void louder( byte[] b, int n, double volume ) {
        if( volume >= 1 ) return ;
        double v = volume * volume ;
        for( int i = 0; i + 1 < n; i += 2 ) {
            int s = (int) ( (short) ( b[i] & 255 | b[i + 1] << 8 ) * v ) ;
            b[i]     = (byte) s ;
            b[i + 1] = (byte) ( s >> 8 ) ;
        }
    }
}
