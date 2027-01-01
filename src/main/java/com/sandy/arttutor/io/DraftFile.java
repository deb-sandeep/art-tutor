package com.sandy.arttutor.io;

import com.fasterxml.jackson.annotation.JsonInclude ;
import com.sandy.arttutor.core.Tutorial.Source ;
import com.sandy.arttutor.create.Draft ;
import com.sandy.arttutor.create.Draft.Frame ;

import java.io.File ;
import java.io.IOException ;
import java.nio.file.Files ;
import java.util.List ;

/** Reads and writes {@code draft.json}, a tutorial being made, so that the wizard can carry on later. */
public final class DraftFile {

    public static final int    VERSION = 1 ;
    public static final String NAME    = "draft.json" ;

    @JsonInclude( JsonInclude.Include.NON_NULL )
    record Dto( int version, String title, Source source, double interval, int step, double trim, boolean keepFullFrames, boolean noReference,
                String importFile, boolean importMove, double[][] area, double areaTime,
                List<FrameDto> frames ) {}

    @JsonInclude( JsonInclude.Include.NON_NULL )
    record FrameDto( int index, double time, boolean keep, boolean reference, boolean sketch, boolean finished,
                     double[][] crop, boolean anchor, boolean unsure, double[][] referenceCrop, double[][] finalCrop,
                     boolean referenceChecked, boolean finalChecked ) {

        static FrameDto of( Frame f ) {
            return new FrameDto( f.index, f.time, f.keep, f.reference, f.sketch, f.finished, JsonStore.toJson( f.quad ), f.anchor, f.unsure,
                                 JsonStore.toJson( f.referenceQuad ), JsonStore.toJson( f.finalQuad ),
                                 f.referenceChecked, f.finalChecked ) ;
        }

        Frame toFrame() {
            Frame f = new Frame( index, time ) ;
            f.keep = keep ;
            f.reference = reference ;
            f.sketch = sketch ;
            f.finished = finished ;
            f.quad = JsonStore.toQuad( crop ) ;
            f.anchor = anchor ;
            f.unsure = unsure ;
            f.referenceQuad = JsonStore.toQuad( referenceCrop ) ;
            f.finalQuad = JsonStore.toQuad( finalCrop ) ;
            f.referenceChecked = referenceChecked ;
            f.finalChecked = finalChecked ;
            return f ;
        }
    }

    private DraftFile() {}

    public static File in( File folder ) {
        return new File( folder, NAME ) ;
    }

    public static Draft read( File folder ) throws IOException {
        File file = in( folder ) ;
        try {
            Dto d = JsonStore.JSON.readValue( file, Dto.class ) ;
            if( d.version() < 1 || d.title() == null || d.source() == null ) throw new IOException( "it is not a tutorial draft" ) ;
            if( d.version() > VERSION ) throw new IOException( "it was written by a newer Art Tutor" ) ;
            Draft r = new Draft( folder, d.title(), d.source() ) ;
            r.setInterval( d.interval() ) ;
            r.setStep( d.step() ) ;
            r.setTrim( d.trim() ) ;
            r.setKeepFullFrames( d.keepFullFrames() ) ;
            r.setNoReference( d.noReference() ) ;
            if( d.importFile() != null ) r.setImport( new File( d.importFile() ), d.importMove() ) ;
            r.restoreArea( JsonStore.toQuad( d.area() ), d.areaTime() ) ;
            if( d.frames() != null ) for( FrameDto f : d.frames() ) r.put( f.toFrame() ) ;
            return r ;
        }
        catch( IOException | IllegalArgumentException e ) {
            throw JsonStore.unreadable( file, e ) ;
        }
    }

    /** Only frames the user has done something to are written. */
    public static void write( Draft d ) throws IOException {
        JsonStore.write( in( d.folder() ), new Dto( VERSION, d.title(), d.source(), d.interval(), d.step(), d.trim(), d.keepFullFrames(), d.isNoReference(),
                                                    d.importFile() == null ? null : d.importFile().getPath(), d.isImportMove(),
                                                    JsonStore.toJson( d.area() ), d.areaTime(),
                                                    d.touched().stream().map( FrameDto::of ).toList() ) ) ;
    }

    public static void delete( File folder ) throws IOException {
        Files.deleteIfExists( in( folder ).toPath() ) ;
    }
}
