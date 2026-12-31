package com.sandy.arttutor.ui.common;

import com.sandy.arttutor.image.Pictures ;

import javax.swing.SwingUtilities ;
import java.awt.image.BufferedImage ;
import java.io.File ;
import java.io.IOException ;
import java.util.ArrayList ;
import java.util.HashMap ;
import java.util.LinkedHashMap ;
import java.util.List ;
import java.util.Map ;
import java.util.concurrent.ExecutorService ;
import java.util.concurrent.Executors ;

/**
 * Pictures read in the background and kept while there is room, least
 * recently used out first. Event thread only.
 */
public final class ImageStore {

    /** What became of a file: its picture, or why it can't be shown. */
    public record Loaded( BufferedImage image, String problem ) {}

    private record Key( File file, long modified ) {}

    private final int width ;
    private final ExecutorService readers ;
    private final Map<Key, Loaded> kept ;
    private final Map<Key, List<Runnable>> waiting = new HashMap<>() ;

    /**
     * @param width    scale pictures down to this width; 0 for full size
     * @param capacity how many to keep
     */
    public ImageStore( int width, int capacity ) {
        this.width = width ;
        readers = Executors.newFixedThreadPool( 2, r -> {
            Thread t = new Thread( r, "image-reader" ) ;
            t.setDaemon( true ) ;
            return t ;
        } ) ;
        kept = new LinkedHashMap<>( 64, 0.75f, true ) {
            @Override
            protected boolean removeEldestEntry( Map.Entry<Key, Loaded> e ) {
                return size() > capacity ;
            }
        } ;
    }

    /**
     * The file's picture if it is here. If not it is read in the background
     * and null returned; onReady then runs once get() has it.
     */
    public Loaded get( File file, Runnable onReady ) {
        Key k = new Key( file, file.lastModified() ) ;
        Loaded l = kept.get( k ) ;
        if( l != null ) return l ;
        List<Runnable> w = waiting.get( k ) ;
        if( w != null ) {
            w.add( onReady ) ;
            return null ;
        }
        waiting.put( k, new ArrayList<>( List.of( onReady ) ) ) ;
        readers.execute( () -> {
            Loaded r ;
            try {
                r = new Loaded( Pictures.toWidth( Pictures.read( file ), width ), null ) ;
            }
            catch( IOException | RuntimeException e ) {
                r = new Loaded( null, e.getMessage() ) ;
            }
            Loaded result = r ;
            SwingUtilities.invokeLater( () -> {
                kept.put( k, result ) ;
                for( Runnable ready : waiting.remove( k ) ) ready.run() ;
            } ) ;
        } ) ;
        return null ;
    }

    /** Reads a picture ahead of need. */
    public void prepare( File file ) {
        get( file, () -> {} ) ;
    }
}
