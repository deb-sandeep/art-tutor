package com.sandy.arttutor.io;

import java.io.File ;
import java.io.IOException ;
import java.nio.file.Files ;
import java.nio.file.StandardCopyOption ;
import java.util.LinkedHashSet ;
import java.util.List ;
import java.util.Objects ;
import java.util.Set ;

/**
 * The stages the user has bookmarked, in {@code bookmarks.json} beside the
 * tutorial's own file:
 * <pre>
 * { "version": 1, "stages": [ "frames/12-55.png", … ] }
 * </pre>
 * They are named by their image, so they hold if stages are added or removed.
 */
public final class BookmarkFile {

    public static final String NAME = "bookmarks.json" ;

    record Dto( int version, List<String> stages ) {}

    private BookmarkFile() {}

    /** The bookmarked images; none if there is no file. */
    public static Set<String> read( File folder ) throws IOException {
        File f = new File( folder, NAME ) ;
        Set<String> s = new LinkedHashSet<>() ;
        if( !f.isFile() ) return s ;
        try {
            Dto d = JsonStore.JSON.readValue( f, Dto.class ) ;
            if( d.stages() != null ) d.stages().stream().filter( Objects::nonNull ).forEach( s::add ) ;
            return s ;
        }
        catch( IOException | NullPointerException e ) {
            throw JsonStore.unreadable( f, e ) ;
        }
    }

    /** Replaces the bookmarks. A file that can't be read is kept beside it as {@code bookmarks.json.bak}. */
    public static void write( File folder, Set<String> images ) throws IOException {
        File f = new File( folder, NAME ) ;
        try {
            read( folder ) ;
        }
        catch( IOException e ) {
            Files.move( f.toPath(), new File( folder, NAME + ".bak" ).toPath(), StandardCopyOption.REPLACE_EXISTING ) ;
        }
        JsonStore.write( f, new Dto( 1, List.copyOf( images ) ) ) ;
    }
}
