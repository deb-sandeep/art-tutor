package com.sandy.arttutor.media;

import com.fasterxml.jackson.databind.JsonNode ;
import com.fasterxml.jackson.databind.ObjectMapper ;

import javax.imageio.ImageIO ;
import java.awt.image.BufferedImage ;
import java.io.ByteArrayInputStream ;
import java.io.File ;
import java.io.IOException ;
import java.io.InputStream ;
import java.net.URI ;
import java.net.URLConnection ;
import java.nio.file.Files ;
import java.nio.file.Path ;
import java.util.ArrayList ;
import java.util.List ;
import java.util.concurrent.CancellationException ;
import java.util.function.BooleanSupplier ;
import java.util.function.Consumer ;
import java.util.function.DoubleConsumer ;
import java.util.regex.Matcher ;
import java.util.regex.Pattern ;

/** Looks up and downloads a YouTube video, through yt-dlp. */
public final class VideoSite {

    /** Best resolution first; among equals, H.264 in a plain download, which every player opens. */
    private static final String PREFER = "res,fps,vcodec:h264,acodec:m4a,proto:https" ;

    private static final Pattern PERCENT = Pattern.compile( "AT\\s+([0-9.]+)%" ) ;

    private static final Pattern ID = Pattern.compile( "\\s*\\[([A-Za-z0-9_-]{11})]\\.[^.]+$" ) ;

    /** @param duration in seconds */
    public record Info( String url, String title, String channel, double duration, int width, int height ) {}

    /** One moment of the video, as a small picture. @param time in seconds */
    public record Shot( double time, BufferedImage image ) {}

    /**
     * A sheet of small pictures, left to right and top to bottom.
     *
     * @param start the first one's time, in seconds
     * @param every seconds from one to the next
     */
    record Sheet( String url, int rows, int columns, double start, double every ) {}

    private static final int MAX_SHEETS = 40 ;            // enough to look at, and little to download

    /** The sheets of the video last looked up, so that it needn't be looked up again for them. */
    private record Known( String url, double duration, List<Sheet> sheets ) {}
    private static volatile Known known ;

    private VideoSite() {}

    /** The link without surrounding blanks; an exception saying what is wrong if it isn't a web link. */
    public static String checkLink( String link ) {
        String s = link == null ? "" : link.trim() ;
        try {
            URI u = URI.create( s ) ;
            if( ( "https".equals( u.getScheme() ) || "http".equals( u.getScheme() ) ) && u.getHost() != null ) return s ;
        }
        catch( IllegalArgumentException ignored ) {
            // reported below
        }
        throw new IllegalArgumentException( "Paste the video's full link, starting with https://" ) ;
    }

    public static Info lookUp( String link, BooleanSupplier cancelled ) throws IOException {
        StringBuilder json = new StringBuilder() ;
        Tools.run( List.of( "yt-dlp", "--ignore-config", "--no-playlist", "--no-warnings", "-S", PREFER, "-J", "--", checkLink( link ) ),
                   json::append, cancelled ) ;
        Info i = parse( json.toString() ) ;
        known = new Known( i.url(), i.duration(), sheets( json.toString() ) ) ;
        return i ;
    }

    /**
     * Fetches the small preview pictures the site shows along its timeline.
     *
     * @param onShots takes them a sheet at a time, on this thread
     * @throws IOException if there are none
     */
    public static void previews( String link, Consumer<List<Shot>> onShots, BooleanSupplier cancelled ) throws IOException {
        Known k = known ;
        if( k == null || !k.url().equals( link ) ) {
            lookUp( link, cancelled ) ;
            k = known ;
        }
        if( k.sheets().isEmpty() ) throw new IOException( "The video has no previews" ) ;
        for( Sheet s : k.sheets() ) {
            if( cancelled.getAsBoolean() ) throw new CancellationException() ;
            URLConnection c = URI.create( s.url() ).toURL().openConnection() ;
            c.setConnectTimeout( 10_000 ) ;
            c.setReadTimeout( 10_000 ) ;
            byte[] file ;
            try( InputStream in = c.getInputStream() ) {
                file = in.readAllBytes() ;
            }
            onShots.accept( cut( read( file, cancelled ), s, k.duration() ) ) ;
        }
    }

    /** Reads a picture; through ffmpeg if Java can't, as with WebP, which is what YouTube mostly sends. */
    private static BufferedImage read( byte[] file, BooleanSupplier cancelled ) throws IOException {
        BufferedImage i = ImageIO.read( new ByteArrayInputStream( file ) ) ;
        if( i != null ) return i ;
        Path in = Files.createTempFile( "art-tutor-", ".webp" ), out = Files.createTempFile( "art-tutor-", ".png" ) ;
        try {
            Files.write( in, file ) ;
            Tools.run( List.of( "ffmpeg", "-nostdin", "-v", "error", "-i", in.toString(), "-frames:v", "1", "-y", out.toString() ), l -> {}, cancelled ) ;
            i = ImageIO.read( out.toFile() ) ;
        }
        finally {
            Files.deleteIfExists( in ) ;
            Files.deleteIfExists( out ) ;
        }
        if( i == null ) throw new IOException( "The previews can't be read" ) ;
        return i ;
    }

    /** The link of a video whose file yt-dlp named, as "Title [id].mp4"; null for any other name. */
    public static String linkFromName( String fileName ) {
        Matcher m = ID.matcher( fileName ) ;
        return m.find() ? "https://www.youtube.com/watch?v=" + m.group( 1 ) : null ;
    }

    /** A title from a video file's name, without its extension and any id. */
    public static String titleFromName( String fileName ) {
        String s = ID.matcher( fileName ).find() ? ID.matcher( fileName ).replaceFirst( "" ) : fileName.replaceFirst( "\\.[^.]*$", "" ) ;
        return s.replace( '_', ' ' ).trim() ;
    }

    /** The largest preview sheets on offer, thinned out evenly if there are very many. */
    static List<Sheet> sheets( String json ) throws IOException {
        JsonNode best = null ;
        for( JsonNode f : new ObjectMapper().readTree( json ).path( "formats" ) ) {
            boolean usable = f.path( "format_id" ).asText().startsWith( "sb" ) && f.path( "rows" ).asInt() > 0 && f.path( "columns" ).asInt() > 0
                             && f.path( "fps" ).asDouble() > 0 && f.path( "fragments" ).size() > 0 ;
            if( usable && ( best == null || f.path( "width" ).asInt() > best.path( "width" ).asInt() ) ) best = f ;
        }
        List<Sheet> all = new ArrayList<>() ;
        if( best == null ) return all ;
        int rows = best.get( "rows" ).asInt(), columns = best.get( "columns" ).asInt() ;
        double every = 1 / best.get( "fps" ).asDouble() ;
        for( JsonNode f : best.get( "fragments" ) ) {
            String url = f.path( "url" ).asText() ;
            if( url.startsWith( "https://" ) ) all.add( new Sheet( url, rows, columns, all.size() * rows * columns * every, every ) ) ;
        }
        if( all.size() <= MAX_SHEETS ) return all ;
        List<Sheet> some = new ArrayList<>() ;
        for( int i = 0; i < MAX_SHEETS; i++ ) some.add( all.get( i * all.size() / MAX_SHEETS ) ) ;
        return some ;
    }

    /** The pictures on a sheet, up to the end of the video; the last sheet is often not full, or has fewer rows. */
    static List<Shot> cut( BufferedImage sheet, Sheet s, double duration ) {
        int w = sheet.getWidth() / s.columns() ;
        int h = s.start() + s.rows() * s.columns() * s.every() <= duration ? sheet.getHeight() / s.rows() : 0 ;
        if( h == 0 ) {            // how many rows there should be
            int left = (int) Math.max( 1, Math.ceil( ( duration - s.start() ) / s.every() - 1e-6 ) ) ;
            int rows = Math.min( s.rows(), ( left + s.columns() - 1 ) / s.columns() ) ;
            boolean full = Math.abs( sheet.getHeight() / (double) s.rows() / w - 9 / 16.0 ) < Math.abs( sheet.getHeight() / (double) rows / w - 9 / 16.0 ) ;
            h = sheet.getHeight() / ( full ? s.rows() : rows ) ;
        }
        List<Shot> l = new ArrayList<>() ;
        for( int i = 0; i < s.rows() * s.columns(); i++ ) {
            double t = s.start() + i * s.every() ;
            int x = i % s.columns() * w, y = i / s.columns() * h ;
            if( t < duration && y + h <= sheet.getHeight() ) l.add( new Shot( t, sheet.getSubimage( x, y, w, h ) ) ) ;
        }
        return l ;
    }

    static Info parse( String json ) throws IOException {
        JsonNode n = new ObjectMapper().readTree( json ) ;
        if( n == null || !n.hasNonNull( "title" ) || n.path( "duration" ).asDouble() <= 0 ) {
            throw new IOException( "That link is not a single video" ) ;
        }
        String channel = n.hasNonNull( "channel" ) ? n.get( "channel" ).asText() : n.path( "uploader" ).asText( "" ) ;
        return new Info( n.path( "webpage_url" ).asText(), n.get( "title" ).asText(), channel, n.get( "duration" ).asDouble(),
                         n.path( "width" ).asInt(), n.path( "height" ).asInt() ) ;
    }

    /**
     * Downloads the video at its best resolution as {@code <name>.mp4}. An
     * interrupted download carries on from where it stopped.
     *
     * @param progress takes 0–1 for the picture and again for the sound, on another thread
     */
    public static File download( String link, File dir, String name, DoubleConsumer progress, BooleanSupplier cancelled ) throws IOException {
        File target = new File( dir, name + ".mp4" ) ;
        Tools.run( List.of( "yt-dlp", "--ignore-config", "--no-playlist", "--no-warnings", "-S", PREFER,
                            "--merge-output-format", "mp4", "--remux-video", "mp4",
                            "--newline", "--progress-template", "download:AT %(progress._percent_str)s",
                            "-o", new File( dir, name ).getPath().replace( "%", "%%" ) + ".%(ext)s",
                            "--", checkLink( link ) ),
                   l -> {
                       Matcher m = PERCENT.matcher( l ) ;
                       if( m.find() ) progress.accept( Double.parseDouble( m.group( 1 ) ) / 100 ) ;
                   }, cancelled ) ;
        if( !target.isFile() ) throw new IOException( "The download finished but " + target.getName() + " is not there" ) ;
        return target ;
    }
}
