package com.sandy.arttutor.create;

import com.sandy.arttutor.core.Quad ;
import com.sandy.arttutor.core.TimeCode ;
import com.sandy.arttutor.core.Tutorial ;
import com.sandy.arttutor.core.Tutorial.Picture ;
import com.sandy.arttutor.create.Draft.Frame ;
import com.sandy.arttutor.image.PaperCrop ;
import com.sandy.arttutor.image.Pictures ;
import com.sandy.arttutor.io.DraftFile ;
import com.sandy.arttutor.io.PaintingsFile ;
import com.sandy.arttutor.io.TutorialFile ;

import java.awt.image.BufferedImage ;
import java.io.File ;
import java.io.IOException ;
import java.nio.file.Files ;
import java.nio.file.Path ;
import java.nio.file.StandardCopyOption ;
import java.util.ArrayList ;
import java.util.Comparator ;
import java.util.List ;
import java.util.Set ;
import java.util.concurrent.CancellationException ;
import java.util.function.BooleanSupplier ;
import java.util.function.DoubleConsumer ;
import java.util.stream.Stream ;

/** Turns a finished draft into a tutorial: cuts out every picture, writes {@code tutorial.json} and clears the working files. */
public final class TutorialBuilder {

    public static final String FRAMES = "frames", FULL_FRAMES = "frames-original" ;

    /** One picture to make. */
    private record Job( File full, Quad quad, int width, int height, String name, double time ) {}

    private TutorialBuilder() {}

    /**
     * Call off the event thread, with nothing else changing the draft. If it
     * fails or is cancelled the draft is still there to try again.
     */
    public static Tutorial build( Draft d, DoubleConsumer progress, BooleanSupplier cancelled ) throws IOException {
        if( d.missingPicks() != null ) throw new IOException( d.missingPicks() ) ;
        List<Frame> stages = d.stages() ;
        List<Job> jobs = new ArrayList<>() ;
        Frame ref = d.reference(), fin = d.finished() ;
        if( ref != null ) jobs.add( own( d, ref, ref.referenceQuad, "original-" ) ) ;
        jobs.add( own( d, fin, fin.finalQuad, "final-" ) ) ;
        // Every stage at one size, so that they line up when played
        int w = (int) Math.round( median( stages.stream().map( f -> paper( d, f ).width() ).toList() ) ) ;
        int h = (int) Math.round( median( stages.stream().map( f -> paper( d, f ).height() ).toList() ) ) ;
        for( Frame f : stages ) {
            jobs.add( new Job( d.fullFrame( f.time ), paper( d, f ), w, h, TimeCode.fileStem( f.time ) + ".png", f.time ) ) ;
        }

        Path folder = d.folder().toPath(), tmp = d.workDir().toPath().resolve( "made" ) ;
        delete( tmp ) ;
        Files.createDirectories( tmp ) ;
        List<Picture> pics = new ArrayList<>() ;
        for( Job j : jobs ) {
            if( cancelled.getAsBoolean() ) throw new CancellationException() ;
            BufferedImage cut = PaperCrop.cut( Pictures.read( j.full() ), j.quad(), j.width(), j.height() ) ;
            Pictures.writePng( cut, tmp.resolve( j.name() ).toFile() ) ;
            pics.add( new Picture( FRAMES + "/" + j.name(), j.time(), j.quad() ) ) ;
            progress.accept( pics.size() / (double) jobs.size() ) ;
        }

        Path frames = folder.resolve( FRAMES ) ;
        if( Files.exists( frames ) ) throw new IOException( "There is already a " + FRAMES + " folder in " + folder ) ;
        if( d.keepFullFrames() ) {
            Path full = folder.resolve( FULL_FRAMES ) ;
            Files.createDirectories( full ) ;
            for( Job j : jobs ) {
                Files.copy( j.full().toPath(), full.resolve( j.full().getName() ), StandardCopyOption.REPLACE_EXISTING ) ;
            }
        }
        Files.move( tmp, frames ) ;
        int n = ref == null ? 0 : 1 ;             // the final painting's place in the list
        Tutorial t = new Tutorial( d.title(), d.source(), ref == null ? null : pics.get( 0 ), pics.get( n ), pics.subList( n + 1, pics.size() ) ) ;
        if( d.sketch() != null ) {
            double at = d.sketch().time ;
            String image = t.stages().stream().filter( p -> p.time() == at ).findFirst().orElseThrow().image() ;
            PaintingsFile.write( d.folder(), new PaintingsFile.Choice( image, Set.of(), Set.of(), List.of() ) ) ;
        }
        TutorialFile.write( d.folder(), t ) ;
        DraftFile.delete( d.folder() ) ;
        delete( d.workDir().toPath() ) ;
        return t ;
    }

    private static Job own( Draft d, Frame f, Quad q, String prefix ) throws IOException {
        if( q == null || !q.isUsable() ) throw new IOException( "The picture at " + TimeCode.label( f.time ) + " has no usable crop" ) ;
        Quad in = q.inset( d.trim() ) ;
        return new Job( d.fullFrame( f.time ), in, (int) Math.round( in.width() ), (int) Math.round( in.height() ),
                        prefix + TimeCode.fileStem( f.time ) + ".png", f.time ) ;
    }

    private static Quad paper( Draft d, Frame f ) {
        if( f.quad == null || !f.quad.isUsable() ) {
            throw new IllegalStateException( "The paper has not been found in the frame at " + TimeCode.label( f.time ) ) ;
        }
        return f.quad.inset( d.trim() ) ;
    }

    private static double median( List<Double> v ) {
        List<Double> s = v.stream().sorted().toList() ;
        return s.get( s.size() / 2 ) ;
    }

    /** Deletes a working folder and what is in it. */
    public static void delete( Path dir ) throws IOException {
        if( !Files.exists( dir ) ) return ;
        try( Stream<Path> s = Files.walk( dir ) ) {
            for( Path p : s.sorted( Comparator.reverseOrder() ).toList() ) Files.delete( p ) ;
        }
    }
}
