package com.sandy.arttutor.media;

import com.fasterxml.jackson.databind.JsonNode ;
import com.fasterxml.jackson.databind.ObjectMapper ;

import java.io.File ;
import java.io.IOException ;
import java.net.URI ;
import java.util.List ;
import java.util.function.BooleanSupplier ;
import java.util.function.DoubleConsumer ;
import java.util.regex.Matcher ;
import java.util.regex.Pattern ;

/** Looks up and downloads a YouTube video, through yt-dlp. */
public final class VideoSite {

    /** Best resolution first; among equals, H.264 in a plain download, which every player opens. */
    private static final String PREFER = "res,fps,vcodec:h264,acodec:m4a,proto:https" ;

    private static final Pattern PERCENT = Pattern.compile( "AT\\s+([0-9.]+)%" ) ;

    /** @param duration in seconds */
    public record Info( String url, String title, String channel, double duration, int width, int height ) {}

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
        return parse( json.toString() ) ;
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
