package com.sandy.arttutor.core;

import java.util.List ;

/**
 * One tutorial: the reference picture, the finished painting and the stages
 * between, each an image file in the tutorial's folder. This is only the
 * description; the pixels are read when they are shown.
 *
 * @param reference the picture the artist worked from; null if the video doesn't show one
 */
public record Tutorial( String title, Source source, Picture reference, Picture finished, List<Picture> stages ) {

    /**
     * Where the tutorial came from.
     *
     * @param video    the video file, relative to the tutorial's folder; null if it wasn't kept
     * @param duration in seconds
     */
    public record Source( String url, String channel, String video, double duration ) {}

    /**
     * @param image relative to the tutorial's folder
     * @param time  its time in the video, in seconds
     * @param quad  where it was cut from the video frame, so that it can be cut again; may be null
     */
    public record Picture( String image, double time, Quad quad ) {}

    public Tutorial {
        if( title == null || title.isBlank() ) throw new IllegalArgumentException( "it has no title" ) ;
        if( stages == null || stages.isEmpty() ) throw new IllegalArgumentException( "it has no stages" ) ;
        stages = List.copyOf( stages ) ;
    }
}
