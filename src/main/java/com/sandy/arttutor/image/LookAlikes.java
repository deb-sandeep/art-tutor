package com.sandy.arttutor.image;

import java.awt.image.BufferedImage ;
import java.io.File ;
import java.io.IOException ;
import java.io.UncheckedIOException ;
import java.util.ArrayList ;
import java.util.List ;
import java.util.Set ;
import java.util.concurrent.CancellationException ;
import java.util.concurrent.atomic.AtomicInteger ;
import java.util.function.BooleanSupplier ;
import java.util.function.DoubleConsumer ;
import java.util.stream.IntStream ;

/**
 * Finds stages next to each other in which hardly any of the painting
 * changed. Every stage of a group is compared with all the others in it, so
 * many small steps don't add up to one group.
 */
public final class LookAlikes {

    /** The loosest limit that can be asked for, as a share of the painting. */
    public static final double MOST = 0.02 ;

    private static final int    W         = 480 ;
    private static final double DIFFERENT = 14 ;       // in Lab, each part 0–255

    private final double[][] changed ;                 // [i][k]: from stage i to i + 1 + k, until more than MOST

    private LookAlikes( double[][] changed ) {
        this.changed = changed ;
    }

    /**
     * @param pictures the stages, in time order
     * @param progress takes 0–1, on other threads
     */
    public static LookAlikes compare( List<File> pictures, DoubleConsumer progress, BooleanSupplier cancelled ) throws IOException {
        int n = pictures.size() ;
        if( n == 0 ) return new LookAlikes( new double[0][] ) ;
        BufferedImage first = Pictures.read( pictures.get( 0 ) ) ;
        int h = Math.max( 1, Math.round( (float) W * first.getHeight() / first.getWidth() ) ) ;
        byte[][] looks = new byte[n][] ;
        AtomicInteger done = new AtomicInteger() ;
        try {
            IntStream.range( 0, n ).parallel().forEach( i -> {
                if( cancelled.getAsBoolean() ) throw new CancellationException() ;
                try {
                    looks[i] = Lab.of( Pictures.toSize( Pictures.read( pictures.get( i ) ), W, h ) ) ;
                }
                catch( IOException e ) {
                    throw new UncheckedIOException( e ) ;
                }
                progress.accept( done.incrementAndGet() / (double) n ) ;
            } ) ;
        }
        catch( UncheckedIOException e ) {
            throw e.getCause() ;
        }
        double[][] changed = new double[n][] ;
        IntStream.range( 0, n ).parallel().forEach( i -> {
            if( cancelled.getAsBoolean() ) throw new CancellationException() ;
            List<Double> l = new ArrayList<>() ;
            for( int j = i + 1; j < n; j++ ) {
                l.add( changed( looks[i], looks[j] ) ) ;
                if( l.get( l.size() - 1 ) > MOST ) break ;
            }
            changed[i] = l.stream().mapToDouble( d -> d ).toArray() ;
        } ) ;
        return new LookAlikes( changed ) ;
    }

    /**
     * The groups of two or more stages with less than limit of the painting changed between any two of them.
     *
     * @param limit  a share of the painting, up to {@link #MOST}
     * @param except stages to leave out, as if they weren't there
     */
    public List<List<Integer>> groups( double limit, Set<Integer> except ) {
        List<List<Integer>> all = new ArrayList<>() ;
        List<Integer> group = new ArrayList<>() ;
        for( int i = 0; i < changed.length; i++ ) {
            if( except.contains( i ) ) continue ;
            int now = i ;
            if( !group.stream().allMatch( g -> changed( g, now ) < limit ) ) {
                if( group.size() > 1 ) all.add( group ) ;
                group = new ArrayList<>() ;
            }
            group.add( i ) ;
        }
        if( group.size() > 1 ) all.add( group ) ;
        return all ;
    }

    private double changed( int i, int j ) {
        return j - i - 1 < changed[i].length ? changed[i][j - i - 1] : 1 ;
    }

    /** The share of the painting that differs, once any change in the light is taken off. */
    private static double changed( byte[] a, byte[] b ) {
        int n = a.length / 3 ;
        int[] shift = new int[3] ;
        for( int c = 0; c < 3; c++ ) {
            int[] count = new int[511] ;
            for( int p = c; p < a.length; p += 3 ) count[( a[p] & 255 ) - ( b[p] & 255 ) + 255]++ ;
            int k = 0 ;
            for( int seen = count[0]; seen * 2 < n; ) seen += count[++k] ;
            shift[c] = k - 255 ;
        }
        boolean[] m = new boolean[n] ;
        for( int p = 0; p < n; p++ ) {
            double d = 0 ;
            for( int c = 0; c < 3; c++ ) {
                int x = ( a[p * 3 + c] & 255 ) - ( b[p * 3 + c] & 255 ) - shift[c] ;
                d += x * x ;
            }
            m[p] = d > DIFFERENT * DIFFERENT ;
        }
        // Only what covers two pixels each way counts: grain doesn't
        boolean[] solid = new boolean[n] ;
        for( int p = 0; p + W + 1 < n; p++ ) {
            if( p % W < W - 1 && m[p] && m[p + 1] && m[p + W] && m[p + W + 1] ) solid[p] = solid[p + 1] = solid[p + W] = solid[p + W + 1] = true ;
        }
        int c = 0 ;
        for( boolean s : solid ) if( s ) c++ ;
        return c / (double) n ;
    }
}
