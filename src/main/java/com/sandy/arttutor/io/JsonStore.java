package com.sandy.arttutor.io;

import com.fasterxml.jackson.core.JsonProcessingException ;
import com.fasterxml.jackson.databind.DeserializationFeature ;
import com.fasterxml.jackson.databind.ObjectMapper ;
import com.fasterxml.jackson.databind.SerializationFeature ;
import com.sandy.arttutor.core.Pt ;
import com.sandy.arttutor.core.Quad ;

import java.io.File ;
import java.io.IOException ;
import java.nio.file.Files ;
import java.nio.file.Path ;
import java.nio.file.StandardCopyOption ;
import java.util.ArrayList ;
import java.util.List ;

/** What the app's JSON files share: lenient reading, replacing a file in one step, and how a quad is written. */
final class JsonStore {

    static final ObjectMapper JSON = new ObjectMapper()
            .enable( SerializationFeature.INDENT_OUTPUT )
            .disable( DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES ) ;

    private JsonStore() {}

    static void write( File file, Object dto ) throws IOException {
        File dir = file.getAbsoluteFile().getParentFile() ;
        Files.createDirectories( dir.toPath() ) ;
        Path tmp = Files.createTempFile( dir.toPath(), ".json-", ".tmp" ) ;
        try {
            JSON.writeValue( tmp.toFile(), dto ) ;
            Files.move( tmp, file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE ) ;
        }
        finally {
            Files.deleteIfExists( tmp ) ;
        }
    }

    static IOException unreadable( File file, Exception e ) {
        String why = e instanceof JsonProcessingException j ? j.getOriginalMessage() : e.getMessage() ;
        return new IOException( "Could not read " + file.getName() + ": " + why, e ) ;
    }

    /** The corners as [x, y] pairs, to a hundredth of a pixel. */
    static double[][] toJson( Quad q ) {
        if( q == null ) return null ;
        double[][] a = new double[4][] ;
        for( int i = 0; i < 4; i++ ) {
            Pt p = q.corners().get( i ) ;
            a[i] = new double[]{ Math.round( p.x() * 100 ) / 100.0, Math.round( p.y() * 100 ) / 100.0 } ;
        }
        return a ;
    }

    static Quad toQuad( double[][] a ) {
        if( a == null ) return null ;
        List<Pt> l = new ArrayList<>() ;
        for( double[] p : a ) {
            if( p == null || p.length != 2 ) throw new IllegalArgumentException( "a crop corner needs an x and a y" ) ;
            l.add( new Pt( p[0], p[1] ) ) ;
        }
        return Quad.of( l ) ;
    }
}
