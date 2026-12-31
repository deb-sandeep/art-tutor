package com.sandy.arttutor.model;

import com.sandy.arttutor.core.Tutorial ;
import com.sandy.arttutor.core.Tutorial.Picture ;
import com.sandy.arttutor.io.Workspace ;
import com.sandy.arttutor.io.Workspace.Entry ;
import com.sandy.arttutor.io.Workspace.State ;
import com.sandy.arttutor.model.event.TutorEvent ;
import com.sandy.arttutor.model.event.TutorListener ;

import java.io.File ;
import java.util.List ;
import java.util.Optional ;
import java.util.concurrent.CopyOnWriteArrayList ;

/**
 * The workspace, the open tutorial, which of its pictures is on display and
 * how it is being played.
 */
public final class TutorModel {

    /** Seconds per picture, slowest first. */
    public static final List<Double> SPEEDS = List.of( 5.0, 3.0, 2.0, 1.5, 1.0, 0.5, 0.25 ) ;
    private static final int DEFAULT_SPEED = 3 ;

    private final List<TutorListener> listeners = new CopyOnWriteArrayList<>() ;

    private Workspace   workspace ;
    private List<Entry> tutorials = List.of() ;
    private Entry       open ;
    private Shown       shown = Shown.STAGE ;
    private int         stage ;
    private Pin         pin = Pin.FINAL ;
    private boolean     pinShowing ;
    private boolean     playing ;
    private int         speed = DEFAULT_SPEED ;

    public void addListener( TutorListener l ) {
        listeners.add( l ) ;
    }

    // ---------------- Workspace ----------------

    public Workspace getWorkspace() {
        return workspace ;
    }

    public List<Entry> getTutorials() {
        return tutorials ;
    }

    /** Opens a workspace and lists its tutorials; the open tutorial stays open. */
    public void setWorkspace( Workspace w ) {
        workspace = w ;
        refresh() ;
    }

    /** Looks at the workspace's folders again. */
    public void refresh() {
        tutorials = workspace == null ? List.of() : List.copyOf( workspace.list() ) ;
        fire( new TutorEvent.WorkspaceChanged( tutorials ) ) ;
    }

    /** The listed tutorial in this folder, if any. */
    public Optional<Entry> find( File folder ) {
        return tutorials.stream().filter( e -> e.folder().equals( folder ) ).findFirst() ;
    }

    // ---------------- The open tutorial ----------------

    /** @param e a READY entry, from the workspace or not; or null for none */
    public void open( Entry e ) {
        open( e, 0, null ) ;
    }

    /**
     * Opens a tutorial as the user left it.
     *
     * @param atStage the nearest there is
     * @param pinned  the picture for the picture-in-picture window; null for the final painting
     */
    public void open( Entry e, int atStage, Pin pinned ) {
        if( e != null && e.state() != State.READY ) throw new IllegalArgumentException( e.title() + " can't be opened" ) ;
        open    = e ;
        stage   = Math.max( 0, Math.min( lastStage(), atStage ) ) ;
        shown   = Shown.STAGE ;
        pin     = has( pinned ) ? pinned : has( Pin.FINAL ) ? Pin.FINAL : new Pin( Shown.STAGE, lastStage() ) ;
        setPlaying( false ) ;
        fire( new TutorEvent.TutorialOpened( e ) ) ;
        firePicture() ;
        firePin() ;
    }

    public Entry getOpen() {
        return open ;
    }

    public List<Picture> getStages() {
        return open == null ? List.of() : open.tutorial().stages() ;
    }

    public int getStage() {
        return stage ;
    }

    public Shown getShown() {
        return shown ;
    }

    /** The picture for a choice; empty if the tutorial doesn't have it. */
    public Optional<Picture> picture( Shown s ) {
        if( open == null ) return Optional.empty() ;
        Tutorial t = open.tutorial() ;
        return switch( s ) {
            case STAGE     -> Optional.of( t.stages().get( stage ) ) ;
            case REFERENCE -> Optional.ofNullable( t.reference() ) ;
            case FINAL     -> Optional.ofNullable( t.finished() ) ;
        } ;
    }

    /** The tutorial's video; empty if it wasn't kept. */
    public Optional<File> videoFile() {
        if( open == null || open.tutorial().source() == null || open.tutorial().source().video() == null ) return Optional.empty() ;
        return Optional.of( new File( open.folder(), open.tutorial().source().video() ) ).filter( File::isFile ) ;
    }

    /** Stops playing the stages. */
    public void pause() {
        setPlaying( false ) ;
    }

    /** The image file on display; empty with no tutorial open. */
    public Optional<File> displayedFile() {
        return picture( shown ).map( p -> open.file( p ) ) ;
    }

    // ---------------- Moving about ----------------

    /** Shows a stage (the nearest there is). Playing stops at the last one. */
    public void showStage( int i ) {
        if( open == null ) return ;
        stage = Math.max( 0, Math.min( lastStage(), i ) ) ;
        shown = Shown.STAGE ;
        if( stage == lastStage() ) setPlaying( false ) ;
        firePicture() ;
    }

    /**
     * Shows the original or the final painting, pausing play. Asking for the
     * one already showing goes back to the stage, so that a second click
     * flips between the two.
     */
    public void show( Shown s ) {
        if( s == Shown.STAGE || s == shown ) {
            showStage( stage ) ;
            return ;
        }
        if( picture( s ).isEmpty() ) return ;
        setPlaying( false ) ;
        shown = s ;
        firePicture() ;
    }

    /** From the original or final painting, Next and Previous go back to the current stage. */
    public void next()     { showStage( shown == Shown.STAGE ? stage + 1 : stage ) ; }
    public void previous() { showStage( shown == Shown.STAGE ? stage - 1 : stage ) ; }
    public void first()    { showStage( 0 ) ; }
    public void last()     { showStage( lastStage() ) ; }

    public boolean canGoBack()    { return open != null && ( shown != Shown.STAGE || stage > 0 ) ; }
    public boolean canGoForward() { return open != null && ( shown != Shown.STAGE || stage < lastStage() ) ; }

    // ---------------- Picture in picture ----------------

    public Pin getPin() {
        return pin ;
    }

    public boolean isPinShowing() {
        return pinShowing ;
    }

    /** Shows this picture in the picture-in-picture window. */
    public void pin( Pin p ) {
        if( !has( p ) ) return ;
        pin        = p ;
        pinShowing = true ;
        firePin() ;
    }

    public void setPinShowing( boolean b ) {
        if( b == pinShowing ) return ;
        pinShowing = b ;
        firePin() ;
    }

    /** The pinned picture's file; empty with no tutorial open. */
    public Optional<File> pinnedFile() {
        if( !has( pin ) ) return Optional.empty() ;
        return Optional.of( open.file( pin.what() == Shown.STAGE ? getStages().get( pin.stage() ) : picture( pin.what() ).get() ) ) ;
    }

    private boolean has( Pin p ) {
        return p != null && open != null && ( p.what() == Shown.STAGE ? p.stage() < getStages().size() : picture( p.what() ).isPresent() ) ;
    }

    private void firePin() {
        fire( new TutorEvent.PinChanged( pin, pinShowing ) ) ;
    }

    // ---------------- Playing ----------------

    public boolean isPlaying() {
        return playing ;
    }

    /** Plays on from the current stage, or from the start if it is the last; or pauses. */
    public void togglePlay() {
        if( open == null || lastStage() == 0 ) return ;
        if( playing ) {
            setPlaying( false ) ;
            return ;
        }
        if( stage == lastStage() )          showStage( 0 ) ;
        else if( shown != Shown.STAGE )     showStage( stage ) ;
        setPlaying( true ) ;
    }

    public double getSecondsPerPicture() {
        return SPEEDS.get( speed ) ;
    }

    /** Sets the speed nearest to this. */
    public void setSecondsPerPicture( double s ) {
        int best = 0 ;
        for( int i = 1; i < SPEEDS.size(); i++ ) {
            if( Math.abs( SPEEDS.get( i ) - s ) < Math.abs( SPEEDS.get( best ) - s ) ) best = i ;
        }
        setSpeed( best ) ;
    }

    public void slower() { setSpeed( speed - 1 ) ; }
    public void faster() { setSpeed( speed + 1 ) ; }

    public boolean canSlow()  { return speed > 0 ; }
    public boolean canSpeed() { return speed < SPEEDS.size() - 1 ; }

    private void setSpeed( int s ) {
        s = Math.max( 0, Math.min( SPEEDS.size() - 1, s ) ) ;
        if( s == speed ) return ;
        speed = s ;
        firePlayback() ;
    }

    private void setPlaying( boolean p ) {
        if( p == playing ) return ;
        playing = p ;
        firePlayback() ;
    }

    private int lastStage() {
        return Math.max( 0, getStages().size() - 1 ) ;
    }

    private void firePicture() {
        fire( new TutorEvent.PictureChanged( shown, stage ) ) ;
    }

    private void firePlayback() {
        fire( new TutorEvent.PlaybackChanged( playing, getSecondsPerPicture() ) ) ;
    }

    private void fire( TutorEvent e ) {
        for( TutorListener l : listeners ) l.modelChanged( e ) ;
    }
}
