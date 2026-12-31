package com.sandy.arttutor.io;

import com.fasterxml.jackson.annotation.JsonInclude ;
import com.fasterxml.jackson.annotation.JsonProperty ;
import com.sandy.arttutor.core.Tutorial ;
import com.sandy.arttutor.core.Tutorial.Picture ;
import com.sandy.arttutor.core.Tutorial.Source ;

import java.io.File ;
import java.io.IOException ;
import java.nio.file.Path ;
import java.util.List ;

/**
 * Reads and writes a tutorial's {@code tutorial.json}:
 * <pre>
 * { "version": 1, "title": "Lighthouse in a Stormy Sea",
 *   "source":    { "url": "https://…", "channel": "…", "video": "source/lighthouse.mp4", "duration": 2414.4 },
 *   "reference": { "image": "frames/00-00.png", "time": 0.0,  "crop": [ [x,y], [x,y], [x,y], [x,y] ] },
 *   "final":     { "image": "frames/00-10.png", "time": 10.0, "crop": … },
 *   "stages":  [ { "image": "frames/00-30.png", "time": 30.0, "crop": … }, … ] }
 * </pre>
 * Paths are relative to the tutorial's folder. A crop is the picture's
 * corners in the video frame (top left, then clockwise) and may be left out.
 */
public final class TutorialFile {

    public static final int    VERSION = 1 ;
    public static final String NAME    = "tutorial.json" ;

    @JsonInclude( JsonInclude.Include.NON_NULL )
    record Dto( int version, String title, Source source, PictureDto reference,
                @JsonProperty( "final" ) PictureDto finished, List<PictureDto> stages ) {}

    @JsonInclude( JsonInclude.Include.NON_NULL )
    record PictureDto( String image, double time, double[][] crop ) {

        static PictureDto of( Picture p ) {
            return p == null ? null : new PictureDto( p.image(), p.time(), JsonStore.toJson( p.quad() ) ) ;
        }

        static Picture toPicture( PictureDto d ) {
            if( d == null ) return null ;
            if( d.image() == null || d.image().isBlank() ) throw new IllegalArgumentException( "a picture has no image file" ) ;
            Path p = Path.of( d.image() ).normalize() ;
            if( p.isAbsolute() || p.startsWith( ".." ) ) {
                throw new IllegalArgumentException( "the image " + d.image() + " is outside the tutorial's folder" ) ;
            }
            return new Picture( d.image(), d.time(), JsonStore.toQuad( d.crop() ) ) ;
        }
    }

    private TutorialFile() {}

    public static File in( File folder ) {
        return new File( folder, NAME ) ;
    }

    public static Tutorial read( File folder ) throws IOException {
        File file = in( folder ) ;
        try {
            Dto d = JsonStore.JSON.readValue( file, Dto.class ) ;
            if( d.version() < 1 )       throw new IOException( "it is not a tutorial file" ) ;
            if( d.version() > VERSION ) throw new IOException( "it was written by a newer Art Tutor" ) ;
            return new Tutorial( d.title(), d.source(), PictureDto.toPicture( d.reference() ), PictureDto.toPicture( d.finished() ),
                                 d.stages() == null ? null : d.stages().stream().map( PictureDto::toPicture ).toList() ) ;
        }
        catch( IOException | IllegalArgumentException | NullPointerException e ) {
            throw JsonStore.unreadable( file, e ) ;
        }
    }

    public static void write( File folder, Tutorial t ) throws IOException {
        JsonStore.write( in( folder ), new Dto( VERSION, t.title(), t.source(), PictureDto.of( t.reference() ), PictureDto.of( t.finished() ),
                                                t.stages().stream().map( PictureDto::of ).toList() ) ) ;
    }
}
