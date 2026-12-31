package com.sandy.arttutor.core;

import java.util.Locale ;

/** Times in a video, kept in seconds and shown as 3:15 (or 3:15.4 between whole seconds). */
public final class TimeCode {

    private TimeCode() {}

    /** Rounded to a tenth of a second, the finest step the app uses. */
    public static double round( double seconds ) {
        return Math.round( Math.max( 0, seconds ) * 10 ) / 10.0 ;
    }

    public static String label( double seconds ) {
        long t = Math.round( seconds * 10 ) ;
        String s = String.format( Locale.ROOT, "%d:%02d", t / 600, t / 10 % 60 ) ;
        return t % 10 == 0 ? s : s + "." + t % 10 ;
    }

    /** The name, without extension, of the image file for a frame: 03-15, or 03-15-4. Sorts by time up to 99 minutes. */
    public static String fileStem( double seconds ) {
        long t = Math.round( seconds * 10 ) ;
        String s = String.format( Locale.ROOT, "%02d-%02d", t / 600, t / 10 % 60 ) ;
        return t % 10 == 0 ? s : s + "-" + t % 10 ;
    }
}
