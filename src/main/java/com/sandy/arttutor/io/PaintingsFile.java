package com.sandy.arttutor.io;

import com.fasterxml.jackson.annotation.JsonInclude ;

import java.io.File ;
import java.io.IOException ;
import java.nio.file.Files ;
import java.nio.file.StandardCopyOption ;
import java.util.Collection ;
import java.util.LinkedHashSet ;
import java.util.List ;
import java.util.Objects ;
import java.util.Set ;

/**
 * What the Paintings panel shows besides the original and the final painting,
 * in {@code paintings.json} beside the tutorial's own file:
 * <pre>
 * { "version": 1, "sketch": "frames/01-20.png", "added": [ "frames/12-55.png", … ], "hidden": [ "original", "frames/12-55.png" ],
 *   "order": [ "final", "original", … ] }
 * </pre>
 * Stages are named by their image, so they hold if others are added or removed.
 */
public final class PaintingsFile {

    public static final String NAME = "paintings.json", ORIGINAL = "original", FINAL = "final" ;

    /**
     * @param sketch the image of the stage that is the sketch; null for none
     * @param added  the images of the stages the user added
     * @param hidden those not to be seen: images, or ORIGINAL or FINAL
     * @param order  the same names as the user arranged them; those left out come last, in the usual order
     */
    public record Choice( String sketch, Set<String> added, Set<String> hidden, List<String> order ) {

        public static final Choice NONE = new Choice( null, Set.of(), Set.of(), List.of() ) ;

        public Choice {
            added  = Set.copyOf( added ) ;
            hidden = Set.copyOf( hidden ) ;
            order  = List.copyOf( order ) ;
        }
    }

    @JsonInclude( JsonInclude.Include.NON_NULL )
    record Dto( int version, String sketch, List<String> added, List<String> hidden, List<String> order ) {}

    private PaintingsFile() {}

    /** @return NONE if there is no file */
    public static Choice read( File folder ) throws IOException {
        File f = new File( folder, NAME ) ;
        if( !f.isFile() ) return Choice.NONE ;
        try {
            Dto d = JsonStore.JSON.readValue( f, Dto.class ) ;
            return new Choice( d.sketch(), set( d.added() ), set( d.hidden() ), List.copyOf( set( d.order() ) ) ) ;
        }
        catch( IOException | NullPointerException e ) {
            throw JsonStore.unreadable( f, e ) ;
        }
    }

    private static Set<String> set( Collection<String> c ) {
        Set<String> s = new LinkedHashSet<>() ;
        if( c != null ) c.stream().filter( Objects::nonNull ).forEach( s::add ) ;
        return s ;
    }

    /** Replaces the choice. A file that can't be read is kept beside it as {@code paintings.json.bak}. */
    public static void write( File folder, Choice c ) throws IOException {
        File f = new File( folder, NAME ) ;
        if( c.equals( Choice.NONE ) && !f.exists() ) return ;
        try {
            read( folder ) ;
        }
        catch( IOException e ) {
            Files.move( f.toPath(), new File( folder, NAME + ".bak" ).toPath(), StandardCopyOption.REPLACE_EXISTING ) ;
        }
        JsonStore.write( f, new Dto( 1, c.sketch(), c.added().stream().sorted().toList(), c.hidden().stream().sorted().toList(),
                                      c.order().isEmpty() ? null : c.order() ) ) ;
    }
}
