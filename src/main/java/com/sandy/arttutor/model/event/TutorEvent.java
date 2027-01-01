package com.sandy.arttutor.model.event;

import com.sandy.arttutor.io.Workspace.Entry ;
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

    /** A small window was opened, closed or given another picture, or they were all shown or hidden. */
    record PinsChanged( boolean showing ) implements TutorEvent {}

    /** Other stages are listed. @param edited true if the bookmarks or stages changed, false if only the choice of which to list */
    record BookmarksChanged( boolean edited ) implements TutorEvent {}

    /** A picture was put in the Paintings panel, taken out, shown or hidden there, or the stages were renumbered. */
    record PaintingsChanged() implements TutorEvent {}

    /** Stages were put in other groups, a group was renamed, deleted, collapsed or expanded, or another one is listed. */
    record GroupsChanged() implements TutorEvent {}

    /** Playback started, stopped or changed speed. */
    record PlaybackChanged( boolean playing, double secondsPerPicture ) implements TutorEvent {}
}
