package com.sandy.arttutor.model.event;

import com.sandy.arttutor.io.Workspace.Entry ;
import com.sandy.arttutor.model.Pin ;
import com.sandy.arttutor.model.Shown ;

import java.util.List ;

/** A change to the model. Listeners check the concrete type with instanceof. */
public sealed interface TutorEvent {

    /** The workspace, or the tutorials found in it, changed. */
    record WorkspaceChanged( List<Entry> tutorials ) implements TutorEvent {}

    /** Another tutorial was opened. @param entry null for none */
    record TutorialOpened( Entry entry ) implements TutorEvent {}

    /**
     * Another picture is on display.
     *
     * @param stage the current stage, kept while the original or final painting is shown
     */
    record PictureChanged( Shown shown, int stage ) implements TutorEvent {}

    /** Another picture is pinned over the display, or it was shown or hidden. */
    record PinChanged( Pin pin, boolean showing ) implements TutorEvent {}

    /** Playback started, stopped or changed speed. */
    record PlaybackChanged( boolean playing, double secondsPerPicture ) implements TutorEvent {}
}
