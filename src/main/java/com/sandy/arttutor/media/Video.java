package com.sandy.arttutor.media;

import java.io.File ;
import java.io.IOException ;
import java.nio.file.Files ;
import java.nio.file.StandardCopyOption ;
import java.util.List ;
import java.util.Locale ;
import java.util.function.BooleanSupplier ;
import java.util.function.DoubleConsumer ;

/** Takes pictures from a video file, through ffmpeg. */
public final class Video {

    public static final int THUMB_WIDTH = 480 ;

    private Video() {}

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
        String every = String.format( Locale.ROOT, "select='isnan(prev_selected_t)+gte(floor(t/%1$s+0.0001),floor(prev_selected_t/%1$s+0.0001)+1)',scale=%2$d:-2",
                                      interval, THUMB_WIDTH ) ;
        Tools.run( List.of( "ffmpeg", "-nostdin", "-v", "error", "-i", video.getPath(), "-an", "-vf", every,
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
