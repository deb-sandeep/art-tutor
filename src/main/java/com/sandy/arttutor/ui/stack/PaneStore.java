package com.sandy.arttutor.ui.stack;

import com.sandy.arttutor.image.GlassPane ;
import com.sandy.arttutor.image.PaneFile ;
import com.sandy.arttutor.image.Pictures ;

import javax.swing.SwingUtilities ;
import java.awt.image.BufferedImage ;
import java.io.File ;
import java.io.IOException ;
import java.lang.ref.SoftReference ;
import java.util.HashMap ;
import java.util.HashSet ;
import java.util.LinkedHashSet ;
import java.util.List ;
import java.util.Map ;
import java.util.Set ;
import java.util.concurrent.ConcurrentHashMap ;
import java.util.concurrent.ExecutorService ;
import java.util.concurrent.Executors ;

/** Makes the panes in the background, and keeps them: in memory while they are in use, and in the tutorial's folder. For the event thread only. */
final class PaneStore {

    /** In the tutorial's folder. */
    static final String FOLDER = "panes" ;
    private static final int WIDTH = 1000, THREADS = 4, SPARE = 24 ;

    /** @param from null for the picture {@code to} itself, as paper */
    record Key( File from, File to ) {}

    private final Runnable             onReady ;
    private final ExecutorService      workers = Executors.newFixedThreadPool( THREADS, r -> {
        Thread t = new Thread( r, "glass-panes" ) ;
        t.setDaemon( true ) ;
        t.setPriority( Thread.NORM_PRIORITY - 1 ) ;
        return t ;
    } ) ;
    private final Map<Key, Sheet>      ready = new HashMap<>() ;
    private final Set<Key>             asked = new HashSet<>(), failed = new HashSet<>() ;
    private volatile Set<Key>          wanted = Set.of() ;
    private Job                        job ;

    /** One tutorial's pictures; another is made for another tutorial, so that late results don't mix. */
    private static final class Job {
        final File folder ;
        final Map<File, SoftReference<int[]>> read = new ConcurrentHashMap<>() ;
        int w, h ;

        Job( File folder ) {
            this.folder = folder ;
        }

        /** All at the size of the first one read: they fit over each other. */
        synchronized void size( BufferedImage i ) {
            if( w > 0 ) return ;
            w = Math.min( WIDTH, i.getWidth() ) ;
            h = Math.max( 1, Math.round( (float) w * i.getHeight() / i.getWidth() ) ) ;
        }

        int[] dots( File f ) throws IOException {
            SoftReference<int[]> r = read.get( f ) ;
            int[] d = r == null ? null : r.get() ;
            if( d != null ) return d ;
            BufferedImage i = Pictures.read( f ) ;
            size( i ) ;
            d = Pictures.rgb( Pictures.toSize( i, w, h ) ).getRGB( 0, 0, w, h, null, 0, w ) ;
            for( int k = 0; k < d.length; k++ ) d[k] &= 0xFFFFFF ;
            read.put( f, new SoftReference<>( d ) ) ;
            return d ;
        }

        Sheet make( Key k ) throws IOException {
            if( k.from() == null ) {
                int[] d = dots( k.to() ) ;
                return Sheet.paper( d, w, h ) ;
            }
            if( w == 0 ) dots( k.to() ) ;
            File f = new File( new File( folder, FOLDER ), base( k.from() ) + "_" + base( k.to() ) + ".pane" ) ;
            String stamp = PaneFile.stamp( k.from(), k.to(), w, h ) ;
            GlassPane p = PaneFile.read( f, stamp ) ;
            if( p == null ) {
                p = GlassPane.between( dots( k.from() ), dots( k.to() ), w, h ) ;
                try {
                    PaneFile.write( f, stamp, p ) ;
                }
                catch( IOException e ) {
                    // a full or read-only disk: it is made again next time
                }
            }
            return Sheet.glass( p ) ;
        }

        private static String base( File f ) {
            return f.getName().replaceFirst( "\\.[^.]*$", "" ) ;
        }
    }

    /** @param onReady called when another one has been made */
    PaneStore( Runnable onReady ) {
        this.onReady = onReady ;
    }

    /** @param folder null for none */
    void setTutorial( File folder ) {
        if( job != null && job.folder.equals( folder ) ) return ;
        job = folder == null ? null : new Job( folder ) ;
        wanted = Set.of() ;
        ready.clear() ;
        asked.clear() ;
        failed.clear() ;
    }

    /** Has these made, in this order, and lets go of others that haven't been used for the longest. */
    void want( List<Key> keys ) {
        if( job == null ) return ;
        wanted = new LinkedHashSet<>( keys ) ;
        if( ready.size() > keys.size() + SPARE ) ready.keySet().retainAll( wanted ) ;
        for( Key k : keys ) {
            if( ready.containsKey( k ) || failed.contains( k ) || !asked.add( k ) ) continue ;
            Job j = job ;
            workers.execute( () -> {
                Sheet s = null ;
                boolean still = wanted.contains( k ), bad = false ;
                try {
                    if( still ) s = j.make( k ) ;
                }
                catch( IOException | RuntimeException e ) {
                    bad = true ;
                }
                Sheet made = s ;
                boolean broken = bad ;
                SwingUtilities.invokeLater( () -> {
                    if( j != job ) return ;
                    asked.remove( k ) ;
                    if( broken ) failed.add( k ) ;
                    else if( made != null ) ready.put( k, made ) ;
                    else if( wanted.contains( k ) ) want( List.copyOf( wanted ) ) ;      // wanted again meanwhile
                    onReady.run() ;
                } ) ;
            } ) ;
        }
    }

    /** @return null while it is being made, or if it can't be */
    Sheet get( Key k ) {
        return ready.get( k ) ;
    }

    int getWanted() {
        return wanted.size() ;
    }

    /** How many of those wanted are still being made. */
    int getMissing() {
        return (int) wanted.stream().filter( k -> !ready.containsKey( k ) && !failed.contains( k ) ).count() ;
    }

    int getFailed() {
        return (int) wanted.stream().filter( failed::contains ).count() ;
    }
}
