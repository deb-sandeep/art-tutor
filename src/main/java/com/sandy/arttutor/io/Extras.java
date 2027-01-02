package com.sandy.arttutor.io;

import com.sandy.arttutor.core.Tutorial ;
import com.sandy.arttutor.core.Tutorial.Picture ;
import com.sandy.arttutor.core.Tutorial.Source ;

import java.io.File ;
import java.io.IOException ;
import java.nio.file.Files ;
import java.nio.file.Path ;
import java.util.ArrayList ;
import java.util.List ;
import java.util.function.Predicate ;
import java.util.stream.Stream ;

/** The folders in a finished tutorial that it can be viewed without, and removing them to save space. */
public final class Extras {

    public enum Kind {
        ARCHIVE( "archive", "Archive", "Old files put aside when the tutorial was made" ),
        FULL_FRAMES( "frames-original", "Uncropped frames", "Whole video frames, which show the artist's palette" ),
        PANES( "panes", "Glass panes", "Made for the layer stack and to show the paint added; they are made again when needed" ),
        VIDEO( "source", "Video", "Needed only to take other frames later; it would have to be downloaded again" ) ;

        private final String folder, title, about ;

        Kind( String folder, String title, String about ) {
            this.folder = folder ;
            this.title  = title ;
            this.about  = about ;
        }

        public String title() { return title ; }
        public String about() { return about ; }
    }

    /** @param bytes the size of everything in the folder */
    public record Extra( Kind kind, File folder, long bytes ) {}

    private Extras() {}

    /** What there is to remove. A folder holding any of the tutorial's own pictures is never offered. */
    public static List<Extra> of( Workspace.Entry e ) throws IOException {
        List<Extra> l = new ArrayList<>() ;
        if( e.state() != Workspace.State.READY ) return l ;
        for( Kind k : Kind.values() ) {
            File f = new File( e.folder(), k.folder ) ;
            if( f.isDirectory() && !isUsed( e.tutorial(), k.folder ) ) l.add( new Extra( k, f, size( f.toPath() ) ) ) ;
        }
        return l ;
    }

    private static boolean isUsed( Tutorial t, String folder ) {
        List<Picture> all = new ArrayList<>( t.stages() ) ;
        if( t.reference() != null ) all.add( t.reference() ) ;
        if( t.finished() != null )  all.add( t.finished() ) ;
        return all.stream().anyMatch( p -> Path.of( p.image() ).normalize().startsWith( folder ) ) ;
    }

    private static long size( Path dir ) throws IOException {
        try( Stream<Path> s = Files.walk( dir ) ) {
            long n = 0 ;
            for( Path p : s.filter( Files::isRegularFile ).toList() ) n += Files.size( p ) ;
            return n ;
        }
    }

    /**
     * Removes one, and if it was the video notes in the tutorial that it is gone.
     *
     * @param trash takes the folder away; false if it couldn't
     */
    public static void remove( Workspace.Entry e, Extra x, Predicate<File> trash ) throws IOException {
        if( !trash.test( x.folder() ) ) throw new IOException( "Could not move " + x.folder() + " to the Trash" ) ;
        if( x.kind() != Kind.VIDEO ) return ;
        Tutorial t = TutorialFile.read( e.folder() ) ;
        Source s = t.source() ;
        if( s == null || s.video() == null ) return ;
        TutorialFile.write( e.folder(), new Tutorial( t.title(), new Source( s.url(), s.channel(), null, s.duration() ),
                                                      t.reference(), t.finished(), t.stages() ) ) ;
    }
}
