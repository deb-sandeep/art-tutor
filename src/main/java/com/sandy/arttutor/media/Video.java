package com.sandy.arttutor.media;

import java.io.File ;
import java.io.FileInputStream ;
import java.io.FileOutputStream ;
import java.io.IOException ;
import java.io.InputStream ;
import java.io.OutputStream ;
import java.nio.file.Files ;
import java.nio.file.StandardCopyOption ;
import java.util.HashMap ;
import java.util.List ;
import java.util.Locale ;
import java.util.Map ;
import java.util.concurrent.CancellationException ;
import java.util.function.BooleanSupplier ;
import java.util.function.DoubleConsumer ;

/** Takes pictures from a video file, through ffmpeg. */
public final class Video {

    public static final int THUMB_WIDTH = 480 ;

    private Video() {}

    /** What a video file holds. @param duration in seconds @param fps pictures per second; 0 if unknown */
    public record Info( double duration, int width, int height, double fps ) {}

    /** Looks into a file. @throws IOException if it isn't a video that can be read */
    public static Info look( File video ) throws IOException {
        Map<String, String> m = new HashMap<>() ;
        Tools.run( List.of( "ffprobe", "-v", "error", "-select_streams", "v:0", "-show_entries", "stream=width,height,avg_frame_rate:format=duration",
                            "-of", "default=noprint_wrappers=1", video.getPath() ), l -> {
            int i = l.indexOf( '=' ) ;
            if( i > 0 ) m.put( l.substring( 0, i ), l.substring( i + 1 ).trim() ) ;
        }, () -> false ) ;
        try {
            return new Info( Double.parseDouble( m.get( "duration" ) ), Integer.parseInt( m.get( "width" ) ), Integer.parseInt( m.get( "height" ) ),
                             rate( m.get( "avg_frame_rate" ) ) ) ;
        }
        catch( NumberFormatException | NullPointerException e ) {
            throw new IOException( video.getName() + " is not a video that can be read" ) ;
        }
    }

    /** "30000/1001" as a number; 0 if it isn't one. */
    static double rate( String s ) {
        try {
            String[] p = s.split( "/" ) ;
            double r = Double.parseDouble( p[0] ) / ( p.length > 1 ? Double.parseDouble( p[1] ) : 1 ) ;
            return r > 0 && r < 1000 ? r : 0 ;
        }
        catch( RuntimeException e ) {
            return 0 ;
        }
    }

    /**
     * Brings a video file into a tutorial's folder. The target appears only
     * once it is complete, and a moved file is deleted only after that.
     *
     * @param progress takes 0–1
     */
    public static void bring( File from, File to, boolean move, DoubleConsumer progress, BooleanSupplier cancelled ) throws IOException {
        if( to.exists() ) throw new IOException( "There is already a file " + to ) ;
        Files.createDirectories( to.getAbsoluteFile().getParentFile().toPath() ) ;
        if( move && Files.getFileStore( from.toPath() ).equals( Files.getFileStore( to.getAbsoluteFile().getParentFile().toPath() ) ) ) {
            Files.move( from.toPath(), to.toPath() ) ;
            return ;
        }
        File part = new File( to.getPath() + ".part" ) ;
        try {
            long size = from.length(), done = 0 ;
            try( InputStream in = new FileInputStream( from ) ; OutputStream out = new FileOutputStream( part ) ) {
                byte[] b = new byte[1 << 20] ;
                for( int n ; ( n = in.read( b ) ) > 0 ; ) {
                    if( cancelled.getAsBoolean() ) throw new CancellationException() ;
                    out.write( b, 0, n ) ;
                    done += n ;
                    progress.accept( Math.min( 1, done / (double) Math.max( 1, size ) ) ) ;
                }
            }
            if( part.length() != from.length() ) throw new IOException( from.getName() + " changed while it was being copied" ) ;
            Files.move( part.toPath(), to.toPath() ) ;
        }
        finally {
            Files.deleteIfExists( part.toPath() ) ;
        }
        if( move ) Files.delete( from.toPath() ) ;
    }

    /** Its length in seconds. */
    public static double duration( File video ) throws IOException {
        StringBuilder s = new StringBuilder() ;
        Tools.run( List.of( "ffprobe", "-v", "error", "-show_entries", "format=duration", "-of", "csv=p=0", video.getPath() ),
                   s::append, () -> false ) ;
        try {
            return Double.parseDouble( s.toString().trim() ) ;
        }
        catch( NumberFormatException e ) {
            throw new IOException( video.getName() + " is not a video that can be read" ) ;
        }
    }

    /**
     * Writes a small picture of every interval-th second as 00000.jpg,
     * 00001.jpg … into dir. Picture n is the first frame at or after
     * n × interval seconds, the same frame {@link #grab} takes at that time.
     *
     * @param progress takes 0–1, on another thread
     */
    public static void scan( File video, double interval, double duration, File dir, DoubleConsumer progress,
                             BooleanSupplier cancelled ) throws IOException {
        Files.createDirectories( dir.toPath() ) ;
        Tools.run( List.of( "ffmpeg", "-nostdin", "-v", "error", "-i", video.getPath(), "-an", "-vf", every( interval ),
                            "-fps_mode", "passthrough", "-q:v", "4", "-start_number", "0", "-progress", "pipe:1", "-y",
                            new File( dir, "%05d.jpg" ).getPath() ),
                   l -> {
                       if( l.startsWith( "out_time_us=" ) && duration > 0 ) {
                           try {
                               progress.accept( Math.min( 1, Long.parseLong( l.substring( 12 ) ) / 1e6 / duration ) ) ;
                           }
                           catch( NumberFormatException ignored ) {
                               // N/A before the first picture
                           }
                       }
                   }, cancelled ) ;
    }

    /** As {@link #scan}, for one part of the video: picture n is the first frame at or after from + n × interval seconds. */
    public static void scanPart( File video, double from, double length, double interval, File dir, BooleanSupplier cancelled ) throws IOException {
        Files.createDirectories( dir.toPath() ) ;
        Tools.run( List.of( "ffmpeg", "-nostdin", "-v", "error", "-ss", String.format( Locale.ROOT, "%.3f", from ), "-t", String.format( Locale.ROOT, "%.3f", length ),
                            "-i", video.getPath(), "-an", "-vf", every( interval ), "-fps_mode", "passthrough", "-q:v", "4", "-start_number", "0", "-y",
                            new File( dir, "%05d.jpg" ).getPath() ), l -> {}, cancelled ) ;
    }

    private static String every( double interval ) {
        return String.format( Locale.ROOT, "select='isnan(prev_selected_t)+gte(floor(t/%1$s+0.0001),floor(prev_selected_t/%1$s+0.0001)+1)',scale=%2$d:-2",
                              interval, THUMB_WIDTH ) ;
    }

    /** Writes the full-size frame at a time as a PNG, replacing any file there in one step. */
    public static void grab( File video, double time, File png, BooleanSupplier cancelled ) throws IOException {
        Files.createDirectories( png.getAbsoluteFile().getParentFile().toPath() ) ;
        File tmp = File.createTempFile( ".grab-", ".png", png.getAbsoluteFile().getParentFile() ) ;
        try {
            Tools.run( List.of( "ffmpeg", "-nostdin", "-v", "error", "-ss", String.format( Locale.ROOT, "%.3f", time ), "-i", video.getPath(),
                                "-frames:v", "1", "-pix_fmt", "rgb24", "-y", tmp.getPath() ), l -> {}, cancelled ) ;
            if( tmp.length() == 0 ) throw new IOException( "The video has no picture at that time" ) ;
            Files.move( tmp.toPath(), png.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE ) ;
        }
        finally {
            Files.deleteIfExists( tmp.toPath() ) ;
        }
    }
}
