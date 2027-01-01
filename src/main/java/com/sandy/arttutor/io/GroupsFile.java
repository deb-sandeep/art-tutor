package com.sandy.arttutor.io;

import com.fasterxml.jackson.annotation.JsonInclude ;

import java.io.File ;
import java.io.IOException ;
import java.nio.file.Files ;
import java.nio.file.StandardCopyOption ;
import java.util.ArrayList ;
import java.util.List ;
import java.util.Objects ;

/**
 * The groups the user has sorted the stages into, in {@code groups.json}
 * beside the tutorial's own file:
 * <pre>
 * { "version": 1, "shown": "Sky", "collapsed": [ "Sea" ], "groups": [ { "name": "Sky", "stages": [ "frames/01-20.png", … ] }, … ] }
 * </pre>
 * Stages are named by their image, so they hold if others are added or removed.
 */
public final class GroupsFile {

    public static final String NAME = "groups.json" ;

    public record Group( String name, List<String> stages ) {}

    /** @param shown the only group listed; empty for the stages in no group, null for all stages
     *  @param collapsed the groups whose stages aren't seen when all are listed; empty for the stages in no group */
    public record Groups( String shown, List<String> collapsed, List<Group> groups ) {
        public static final Groups NONE = new Groups( null, List.of(), List.of() ) ;
    }

    @JsonInclude( JsonInclude.Include.NON_NULL )
    record Dto( int version, String shown, List<String> collapsed, List<Group> groups ) {}

    private GroupsFile() {}

    /** @return NONE if there is no file */
    public static Groups read( File folder ) throws IOException {
        File f = new File( folder, NAME ) ;
        if( !f.isFile() ) return Groups.NONE ;
        try {
            Dto d = JsonStore.JSON.readValue( f, Dto.class ) ;
            List<Group> l = new ArrayList<>() ;
            if( d.groups() != null ) for( Group g : d.groups() ) {
                if( g == null || g.name() == null || g.name().isBlank() ) continue ;
                l.add( new Group( g.name(), g.stages() == null ? List.of() : g.stages().stream().filter( Objects::nonNull ).toList() ) ) ;
            }
            return new Groups( d.shown(), d.collapsed() == null ? List.of() : d.collapsed().stream().filter( Objects::nonNull ).toList(), l ) ;
        }
        catch( IOException | NullPointerException e ) {
            throw JsonStore.unreadable( f, e ) ;
        }
    }

    /** Replaces the groups. A file that can't be read is kept beside it as {@code groups.json.bak}. */
    public static void write( File folder, Groups g ) throws IOException {
        File f = new File( folder, NAME ) ;
        if( g.groups().isEmpty() && !f.exists() ) return ;
        try {
            read( folder ) ;
        }
        catch( IOException e ) {
            Files.move( f.toPath(), new File( folder, NAME + ".bak" ).toPath(), StandardCopyOption.REPLACE_EXISTING ) ;
        }
        JsonStore.write( f, new Dto( 1, g.shown(), g.collapsed().isEmpty() ? null : g.collapsed(), g.groups() ) ) ;
    }
}
