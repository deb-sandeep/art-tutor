package com.sandy.arttutor.io;

import com.sandy.arttutor.core.Tutorial ;
import com.sandy.arttutor.core.Tutorial.Picture ;

import java.io.File ;
import java.io.IOException ;
import java.util.List ;
import java.util.Set ;
import java.util.function.Predicate ;

/** Taking stages out of a finished tutorial. */
public final class Stages {

    /** @param kept pictures that are out of the tutorial but whose files couldn't be moved to the Trash */
    public record Removed( Tutorial tutorial, List<File> kept ) {}

    private Stages() {}

    /**
     * Takes the stages with these images out of the tutorial's file, then
     * their pictures out of its folder, unless something else there uses them.
     *
     * @param trash takes a file away; false if it couldn't
     */
    public static Removed remove( File folder, Set<String> images, Predicate<File> trash ) throws IOException {
        Tutorial t = TutorialFile.read( folder ) ;
        List<Picture> left = t.stages().stream().filter( p -> !images.contains( p.image() ) ).toList() ;
        if( left.isEmpty() ) throw new IOException( "A tutorial needs at least one stage." ) ;
        Tutorial now = new Tutorial( t.title(), t.source(), t.reference(), t.finished(), left ) ;
        TutorialFile.write( folder, now ) ;
        List<File> kept = t.stages().stream().map( Picture::image ).filter( images::contains ).distinct()
                .filter( i -> !uses( now.reference(), i ) && !uses( now.finished(), i ) )
                .map( i -> new File( folder, i ) ).filter( f -> f.isFile() && !trash.test( f ) ).toList() ;
        return new Removed( now, kept ) ;
    }

    private static boolean uses( Picture p, String image ) {
        return p != null && p.image().equals( image ) ;
    }
}
