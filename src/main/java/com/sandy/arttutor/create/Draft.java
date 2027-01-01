package com.sandy.arttutor.create;

import com.sandy.arttutor.core.Quad ;
import com.sandy.arttutor.core.TimeCode ;
import com.sandy.arttutor.core.Tutorial.Source ;

import java.io.File ;
import java.util.ArrayList ;
import java.util.Comparator ;
import java.util.List ;
import java.util.TreeMap ;

/**
 * A tutorial being made: the video, the frames picked from it and where the
 * paper is in each. The wizard fills it in step by step and it is saved as
 * {@code draft.json}, so work can stop and carry on. Use it on the event
 * thread only.
 */
public final class Draft {

    public static final double DEFAULT_INTERVAL = 5, DEFAULT_TRIM = 2 ;

    /** One frame offered by the scan. {@link #index} is its place in the scan; {@link #time} may have been nudged since. */
    public static final class Frame {

        public final int index ;
        public double    time ;
        public boolean   keep, reference, finished ;
        public boolean   sketch ;          // the drawing before any paint; always a stage

        public Quad    quad ;              // the paper in this frame, as a stage; null until found
        public boolean anchor ;            // the user set quad by hand, so other frames follow from it
        public boolean unsure ;            // quad was found, but not reliably
        public Quad    referenceQuad ;     // the picture's edges when used as the original
        public Quad    finalQuad ;         // … and as the final painting
        public boolean referenceChecked ;  // the user has said that referenceQuad is right
        public boolean finalChecked ;

        public Frame( int index, double time ) {
            this.index = index ;
            this.time  = time ;
        }

        public boolean isUsed() {
            return isStage() || reference || finished ;
        }

        public boolean isStage() {
            return keep || sketch ;
        }

        /** Moves to another moment nearby; what was found in the old picture no longer holds. */
        public void moveTo( double newTime ) {
            time   = TimeCode.round( newTime ) ;
            quad   = null ;
            anchor = unsure = false ;
            referenceQuad = finalQuad = null ;
            referenceChecked = finalChecked = false ;
        }

        @Override
        public String toString() {
            return "" ;   // no type-to-select in lists: K, R and F are commands
        }
    }

    private final File   folder ;
    private String       title ;
    private Source       source ;
    private double       interval = DEFAULT_INTERVAL ;
    private double       trim     = DEFAULT_TRIM ;
    private int          step ;
    private boolean      keepFullFrames ;
    private File         importFile ;           // a video on this computer still to be brought in; null for none
    private boolean      importMove ;
    private boolean      noReference ;          // the user has said that the video shows no original
    private Quad         area ;                 // where the painting is, in the full-size frame at areaTime; null until the user says
    private double       areaTime ;
    private final TreeMap<Integer, Frame> frames = new TreeMap<>() ;

    public Draft( File folder, String title, Source source ) {
        this.folder = folder ;
        this.title  = title ;
        this.source = source ;
    }

    public File    folder()              { return folder ; }
    public String  title()               { return title ; }
    public Source  source()              { return source ; }
    public void    setSource( Source s ) { source = s ; }
    public double  interval()            { return interval ; }
    public void    setInterval( double s ) { interval = s > 0 ? s : DEFAULT_INTERVAL ; }
    public int     step()                { return step ; }
    public void    setStep( int s )      { step = Math.max( 0, s ) ; }
    public double  trim()                { return trim ; }
    public void    setTrim( double px )  { trim = Math.max( 0, px ) ; }
    public boolean keepFullFrames()      { return keepFullFrames ; }
    public void    setKeepFullFrames( boolean b ) { keepFullFrames = b ; }

    /** True if the user has said that there is no original picture, rather than not having marked it yet. */
    public boolean isNoReference() {
        return noReference ;
    }

    public void setNoReference( boolean b ) {
        noReference = b ;
        if( b ) frames.values().forEach( f -> f.reference = false ) ;
    }

    /** The video file to use instead of downloading one, until it is in the tutorial's folder; or null. */
    public File importFile() {
        return importFile ;
    }

    public boolean isImportMove() {
        return importMove ;
    }

    /** @param move true to move the file into the tutorial's folder, false to copy it */
    public void setImport( File file, boolean move ) {
        importFile = file ;
        importMove = move ;
    }

    /** The painting's corners as set while picking frames, in pixels of the full-size frame at {@link #areaTime()}; or null. */
    public Quad area() {
        return area ;
    }

    public double areaTime() {
        return areaTime ;
    }

    /** Sets where the painting is. Corners found from another setting no longer hold; those set by hand in a stage stay. */
    public void setArea( Quad q, double time ) {
        area     = q ;
        areaTime = TimeCode.round( time ) ;
        for( Frame f : frames.values() ) {
            if( f.anchor ) continue ;
            f.quad   = null ;
            f.unsure = false ;
        }
    }

    /** For reading a saved draft: puts the corners back without touching the frames. */
    public void restoreArea( Quad q, double time ) {
        area     = q ;
        areaTime = time ;
    }

    // ---------------- Files ----------------

    public File videoFile() {
        return source.video() == null ? null : new File( folder, source.video() ) ;
    }

    /** Working files, deleted when the tutorial is made. */
    public File workDir() {
        return new File( folder, ".work" ) ;
    }

    public File thumbDir() {
        return new File( workDir(), "scan" ) ;
    }

    public File thumb( int index ) {
        return new File( thumbDir(), String.format( "%05d.jpg", index ) ) ;
    }

    /** The full-size picture of a moment in the video, once it has been taken. */
    public File fullFrame( double time ) {
        return new File( workDir(), "full/" + TimeCode.fileStem( time ) + ".png" ) ;
    }

    // ---------------- Frames ----------------

    /** The frame at this place in the scan. */
    public Frame frame( int index ) {
        return frames.computeIfAbsent( index, i -> new Frame( i, TimeCode.round( i * interval ) ) ) ;
    }

    public void put( Frame f ) {
        frames.put( f.index, f ) ;
    }

    /** The scan was made again at another interval: frames in use keep their times and take their new places. */
    public void rescanned( double newInterval ) {
        List<Frame> used = touched() ;
        frames.clear() ;
        setInterval( newInterval ) ;
        for( Frame o : used ) {
            if( !o.isUsed() ) continue ;
            Frame f = new Frame( (int) Math.round( o.time / interval ), o.time ) ;
            Frame there = frames.get( f.index ) ;
            f.keep          = o.keep      || there != null && there.keep ;
            f.reference     = o.reference || there != null && there.reference ;
            f.finished      = o.finished  || there != null && there.finished ;
            f.sketch        = o.sketch    || there != null && there.sketch ;
            f.quad          = o.quad ;
            f.anchor        = o.anchor ;
            f.unsure        = o.unsure ;
            f.referenceQuad = o.referenceQuad ;
            f.finalQuad     = o.finalQuad ;
            f.referenceChecked = o.referenceChecked ;
            f.finalChecked     = o.finalChecked ;
            frames.put( f.index, f ) ;
        }
    }

    public List<Frame> touched() {
        return new ArrayList<>( frames.values().stream()
                .filter( f -> f.isUsed() || f.time != TimeCode.round( f.index * interval ) ).toList() ) ;
    }

    /** Every frame marked to keep, also those moved to the same moment as another. */
    public List<Frame> kept() {
        return frames.values().stream().filter( f -> f.keep ).toList() ;
    }

    /** The frames kept as stages and the sketch, by time, one per moment. */
    public List<Frame> stages() {
        List<Frame> l = new ArrayList<>() ;
        frames.values().stream().filter( Frame::isStage ).sorted( Comparator.comparingDouble( f -> f.time ) ).forEach( f -> {
            if( l.isEmpty() || l.get( l.size() - 1 ).time != f.time ) l.add( f ) ;
        } ) ;
        return l ;
    }

    public Frame reference() {
        return frames.values().stream().filter( f -> f.reference ).findFirst().orElse( null ) ;
    }

    /** The frame marked as the sketch; null for none, which is fine. */
    public Frame sketch() {
        return frames.values().stream().filter( f -> f.sketch ).findFirst().orElse( null ) ;
    }

    /** Makes f the sketch, in place of any other, which stays as a stage; if it already is, it is only a stage again. */
    public void toggleSketch( Frame f ) {
        boolean on = !f.sketch ;
        Frame was = sketch() ;
        if( was != null ) {
            was.sketch = false ;
            was.keep   = true ;
        }
        f.sketch = on ;
        f.keep   = !on ;
    }

    public Frame finished() {
        return frames.values().stream().filter( f -> f.finished ).findFirst().orElse( null ) ;
    }

    /** Makes f the original picture, in place of any other; if it already is, clears it. */
    public void toggleReference( Frame f ) {
        boolean on = !f.reference ;
        frames.values().forEach( o -> o.reference = false ) ;
        f.reference = on ;
        if( on ) noReference = false ;
    }

    public void toggleFinished( Frame f ) {
        boolean on = !f.finished ;
        frames.values().forEach( o -> o.finished = false ) ;
        f.finished = on ;
    }

    /** Which crops the user still has to confirm; null if none. */
    public String missingChecks() {
        boolean r = reference() != null && !reference().referenceChecked, f = !finished().finalChecked ;
        return r && f ? "Check the crops of the original and the final painting"
             : r      ? "Check the crop of the original"
             : f      ? "Check the crop of the final painting" : null ;
    }

    /** What still has to be picked; null if nothing. */
    public String missingPicks() {
        if( stages().isEmpty() )   return "Keep at least one frame" ;
        if( reference() == null && !noReference ) return "Mark the original picture, or tick “There is no original”" ;
        if( finished() == null )   return "Mark the final painting" ;
        return null ;
    }
}
